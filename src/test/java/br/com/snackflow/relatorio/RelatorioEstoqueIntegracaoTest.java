package br.com.snackflow.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Relatorio de estoque com o MySQL real (view e triggers). Cria os proprios dados por JdbcTemplate (este
 * modulo nao importa classes do estoque), com nomes unicos e datas em 2020, e e desfeito ao final
 * (@Transactional). Filtra os resultados pelo que o proprio teste criou; nao conta registros globais.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RelatorioEstoqueIntegracaoTest {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private RelatorioEstoqueService servico;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;
    private String sufixo;
    private int idFuncionario;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        sufixo = String.valueOf(System.nanoTime());
        String login = "it-rel-" + sufixo;
        jdbc.update("INSERT INTO funcionarios (nome, cargo, perfil, login, senha_hash, ativo) "
                + "VALUES (?, 'Estoquista', 'ESTOQUE', ?, 'hash', 1)", "Responsavel " + sufixo, login);
        idFuncionario = jdbc.queryForObject("SELECT id_funcionario FROM funcionarios WHERE login = ?",
                Integer.class, login);
    }

    // ------------------------------------------------------------------ apoio

    private String nome(String parte) {
        return "rel-" + parte + "-" + sufixo;
    }

    private int criarIngrediente(String nome, String minimo, boolean ativo) {
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, ativo) VALUES (?, 'G', ?, ?)",
                nome, new BigDecimal(minimo), ativo);
        return jdbc.queryForObject("SELECT id_ingrediente FROM ingredientes WHERE nome = ?", Integer.class, nome);
    }

    private void mover(int idIngrediente, String tipo, String motivo, String quantidade, String observacao,
                       String dataHora) {
        jdbc.update("INSERT INTO movimentacoes_estoque (id_ingrediente, id_funcionario, tipo, motivo, quantidade, "
                        + "observacao, data_hora) VALUES (?, ?, ?, ?, ?, ?, COALESCE(?, CURRENT_TIMESTAMP))",
                idIngrediente, idFuncionario, tipo, motivo, new BigDecimal(quantidade), observacao, dataHora);
    }

    private void darSaldo(int idIngrediente, String quantidade) {
        mover(idIngrediente, "ENTRADA", "AJUSTE", quantidade, "saldo-inicial-" + sufixo, "2020-03-01 08:00:00");
    }

    private List<String> observacoesDoPeriodo(List<PerdaAjuste> lista) {
        return lista.stream().map(PerdaAjuste::justificativa)
                .filter(j -> j != null && j.endsWith(sufixo)).toList();
    }

    // -------------------------------------------------------------- reposicao

    @Test
    void deveSugerirReposicaoSomenteParaAtivosAbaixoDoMinimo() {
        int quatro = criarIngrediente(nome("quatro"), "10", true);
        criarIngrediente(nome("zero"), "10", true);
        int dez = criarIngrediente(nome("dez"), "10", true);
        int inativo = criarIngrediente(nome("inativo"), "10", false);
        darSaldo(quatro, "4");
        darSaldo(dez, "10");
        darSaldo(inativo, "1");

        List<ReposicaoSugerida> propria = servico.sugerirReposicao().stream()
                .filter(r -> r.nome().endsWith(sufixo)).toList();

        assertThat(propria).extracting(ReposicaoSugerida::nome)
                .containsExactlyInAnyOrder(nome("quatro"), nome("zero"));
        assertThat(propria).filteredOn(r -> r.nome().equals(nome("quatro"))).singleElement()
                .satisfies(r -> {
                    assertThat(r.saldo()).isEqualByComparingTo("4");
                    assertThat(r.estoqueMinimo()).isEqualByComparingTo("10");
                    assertThat(r.sugestao()).isEqualByComparingTo("16");
                    assertThat(r.unidade()).isEqualTo("G");
                });
        assertThat(propria).filteredOn(r -> r.nome().equals(nome("zero"))).singleElement()
                .satisfies(r -> assertThat(r.sugestao()).isEqualByComparingTo("20"));
    }

    // ----------------------------------------------------------------- periodo

    @Test
    void deveIncluirOFimDoDiaFinalEExcluirOInicioDoDiaSeguinte() {
        int ingrediente = criarIngrediente(nome("periodo"), "1", true);
        darSaldo(ingrediente, "20");
        mover(ingrediente, "SAIDA", "PERDA", "1", "antes-" + sufixo, "2020-03-14 23:59:59");
        mover(ingrediente, "SAIDA", "PERDA", "1", "meio-dia-" + sufixo, "2020-03-15 12:00:00");
        mover(ingrediente, "SAIDA", "PERDA", "1", "fim-do-dia-" + sufixo, "2020-03-15 23:59:59");
        mover(ingrediente, "SAIDA", "PERDA", "1", "depois-" + sufixo, "2020-03-16 00:00:00");

        RelatorioPerdasAjustes dia = servico.perdasEAjustes(LocalDate.of(2020, 3, 15), LocalDate.of(2020, 3, 15));

        assertThat(observacoesDoPeriodo(dia.perdas()))
                .containsExactly("fim-do-dia-" + sufixo, "meio-dia-" + sufixo);
        assertThat(observacoesDoPeriodo(dia.ajustes())).isEmpty();

        RelatorioPerdasAjustes dois = servico.perdasEAjustes(LocalDate.of(2020, 3, 15), LocalDate.of(2020, 3, 16));
        assertThat(observacoesDoPeriodo(dois.perdas())).containsExactly("depois-" + sufixo,
                "fim-do-dia-" + sufixo, "meio-dia-" + sufixo);
    }

    @Test
    void deveListarPerdasEAjustesComJustificativaEResponsavel() {
        int ingrediente = criarIngrediente(nome("lista"), "1", true);
        darSaldo(ingrediente, "20");
        mover(ingrediente, "SAIDA", "PERDA", "3", "perda-" + sufixo, "2020-05-10 09:00:00");
        mover(ingrediente, "ENTRADA", "AJUSTE", "2", "ajuste-" + sufixo, "2020-05-10 10:00:00");

        RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(LocalDate.of(2020, 5, 10),
                LocalDate.of(2020, 5, 10));

        assertThat(relatorio.perdas()).filteredOn(m -> ("perda-" + sufixo).equals(m.justificativa()))
                .singleElement().satisfies(m -> {
                    assertThat(m.tipo()).isEqualTo("SAIDA");
                    assertThat(m.motivo()).isEqualTo("PERDA");
                    assertThat(m.ingrediente()).isEqualTo(nome("lista"));
                    assertThat(m.quantidade()).isEqualByComparingTo("3");
                    assertThat(m.responsavel()).isEqualTo("Responsavel " + sufixo);
                    assertThat(m.dataHora()).isEqualTo(java.time.LocalDateTime.of(2020, 5, 10, 9, 0));
                });
        assertThat(relatorio.ajustes()).filteredOn(m -> ("ajuste-" + sufixo).equals(m.justificativa()))
                .singleElement().satisfies(m -> assertThat(m.tipo()).isEqualTo("ENTRADA"));
    }

    // -------------------------------------------------------------------- web

    @ParameterizedTest
    @EnumSource(value = Perfil.class, names = {"CAIXA", "COZINHA", "ESTOQUE"})
    void deveNegarORelatorioAosPerfisQueNaoSaoAdmin(Perfil perfil) throws Exception {
        UsuarioLogado intruso = new UsuarioLogado(999, "Intruso", "intruso", "hash", perfil, true);

        mvc.perform(get("/relatorios/estoque").with(user(intruso))).andExpect(status().isForbidden());
    }

    @Test
    void deveRedirecionarAnonimoParaOLogin() throws Exception {
        mvc.perform(get("/relatorios/estoque")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void deveAceitarSomenteGet() throws Exception {
        UsuarioLogado admin = new UsuarioLogado(1, "Admin", "admin", "hash", Perfil.ADMIN, true);

        mvc.perform(post("/relatorios/estoque").with(user(admin)).with(csrf())).andExpect(status().is4xxClientError());
    }

    @Test
    void deveRenderizarORelatorioParaOAdminComDadosProprios() throws Exception {
        UsuarioLogado admin = new UsuarioLogado(1, "Admin", "admin", "hash", Perfil.ADMIN, true);
        int ingrediente = criarIngrediente(nome("tela"), "10", true);
        darSaldo(ingrediente, "4");
        mover(ingrediente, "SAIDA", "PERDA", "1", "perda-tela-" + sufixo, "2020-07-01 09:00:00");

        mvc.perform(get("/relatorios/estoque").param("inicio", "2020-07-01").param("fim", "2020-07-01")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("relatorio/estoque"))
                .andExpect(content().string(containsString(nome("tela"))))
                .andExpect(content().string(containsString("perda-tela-" + sufixo)))
                .andExpect(content().string(containsString("Responsavel " + sufixo)))
                .andExpect(content().string(containsString("/relatorios\"")));
    }

    @Test
    void deveMostrarOEstadoVazioQuandoNaoHaMovimentosNoPeriodo() throws Exception {
        UsuarioLogado admin = new UsuarioLogado(1, "Admin", "admin", "hash", Perfil.ADMIN, true);

        mvc.perform(get("/relatorios/estoque").param("inicio", "1999-01-01").param("fim", "1999-01-02")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nenhuma perda no per")))
                .andExpect(content().string(containsString("Nenhum ajuste no per")));
    }

    @Test
    void deveMostrarOErroDePeriodoInvertidoSemQuebrarATela() throws Exception {
        UsuarioLogado admin = new UsuarioLogado(1, "Admin", "admin", "hash", Perfil.ADMIN, true);

        mvc.perform(get("/relatorios/estoque").param("inicio", "2026-02-10").param("fim", "2026-02-01")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("relatorio/estoque"))
                .andExpect(model().attribute("erro", RelatorioEstoqueService.MENSAGEM_PERIODO_INVERTIDO))
                .andExpect(model().attributeExists("reposicao"))
                .andExpect(model().attributeDoesNotExist("relatorio"));
    }
}
