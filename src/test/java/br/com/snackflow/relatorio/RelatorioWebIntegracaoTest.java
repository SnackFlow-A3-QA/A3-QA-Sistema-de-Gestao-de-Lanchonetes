package br.com.snackflow.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Tela do relatorio de vendas com o MySQL real: rota, perfis, filtro de periodo, estados vazio, sucesso e
 * erro. Cada teste usa um periodo proprio num ano passado e cria os proprios pedidos; tudo e desfeito ao
 * final (@Transactional) e so o que o teste criou e conferido. Os status sao alterados por UPDATE direto
 * (mesmos triggers da procedure, que nao pode rodar dentro de @Transactional).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RelatorioWebIntegracaoTest {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;
    private String sufixo;
    private LocalDate dia1;
    private LocalDate dia2;
    private Integer funcionario;
    private Integer produto;
    private final UsuarioLogado admin = new UsuarioLogado(1, "Carlos Silva", "admin", "hash", Perfil.ADMIN, true);

    @BeforeEach
    void configurar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        long unico = System.nanoTime();
        sufixo = "-" + unico;
        dia1 = LocalDate.of(2001, 1, 1).plusDays(unico % 3000);
        dia2 = dia1.plusDays(1);
        jdbc.update("INSERT INTO funcionarios (nome, cargo, perfil, login, senha_hash) VALUES (?, 'teste', 'ADMIN', ?, 'hash')",
                "func-relweb" + sufixo, "func-relweb" + sufixo);
        funcionario = ultimoId();
    }

    // ---------- apoio ----------

    private Integer ultimoId() {
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    /** Um produto de R$ 10,00 cuja receita custa R$ 6,00 por unidade (3 x ingrediente a 2,00). */
    private void criarProdutoDeTeste() {
        jdbc.update("INSERT INTO categorias (nome) VALUES (?)", "cat-relweb" + sufixo);
        Integer categoria = ultimoId();
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, saldo_atual, custo_atual) "
                + "VALUES (?, 'G', 0, 100000, 2.0000)", "ing-relweb" + sufixo);
        Integer ingrediente = ultimoId();
        jdbc.update("INSERT INTO produtos (nome, id_categoria, preco) VALUES (?, ?, 10.00)",
                "prod-relweb" + sufixo, categoria);
        produto = ultimoId();
        jdbc.update("INSERT INTO produto_ingredientes (id_produto, id_ingrediente, quantidade) VALUES (?, ?, 3)",
                produto, ingrediente);
    }

    private void pedidoEm(LocalDateTime dataHora, int quantidade, String forma, String... status) {
        jdbc.update("INSERT INTO pedidos (id_funcionario, data_hora) VALUES (?, ?)", funcionario, dataHora);
        Integer pedido = ultimoId();
        jdbc.update("INSERT INTO itens_pedido (id_pedido, id_produto, quantidade) VALUES (?, ?, ?)", pedido, produto,
                quantidade);
        for (int i = 0; i < status.length; i++) {
            jdbc.update("UPDATE pedidos SET status = ?, forma_pagamento = COALESCE(?, forma_pagamento) "
                    + "WHERE id_pedido = ?", status[i], i == 0 ? forma : null, pedido);
        }
    }

    private ResultActions abrir(String url) throws Exception {
        return mvc.perform(get(url).with(user(admin)));
    }

    private String html(ResultActions resultado) throws Exception {
        return resultado.andReturn().getResponse().getContentAsString();
    }

    private String periodo(LocalDate inicio, LocalDate fim) {
        return "/relatorios?inicio=" + inicio + "&fim=" + fim;
    }

    private String br(LocalDate data) {
        return String.format("%02d/%02d/%d", data.getDayOfMonth(), data.getMonthValue(), data.getYear());
    }

    // ---------- acesso ----------

    @ParameterizedTest
    @ValueSource(strings = {"CAIXA", "COZINHA", "ESTOQUE"})
    void deveNegarAcessoAosPerfisSemPermissao(String perfil) throws Exception {
        mvc.perform(get("/relatorios").with(user("u").roles(perfil))).andExpect(status().isForbidden());
        mvc.perform(get(periodo(dia1, dia2)).with(user("u").roles(perfil))).andExpect(status().isForbidden());
    }

    @Test
    void deveRedirecionarAnonimoParaLogin() throws Exception {
        mvc.perform(get("/relatorios")).andExpect(redirectedUrl("/login"));
    }

    // ---------- sucesso ----------

    @Test
    void deveMostrarOsIndicadoresDoPeriodoComVendasECancelados() throws Exception {
        criarProdutoDeTeste();
        pedidoEm(dia1.atTime(10, 0), 2, "PIX", "EM_PREPARO", "PRONTO", "ENTREGUE");
        pedidoEm(dia2.atTime(11, 0), 1, "DINHEIRO", "EM_PREPARO", "CANCELADO");

        String pagina = html(abrir(periodo(dia1, dia2)).andExpect(status().isOk()));

        assertThat(pagina).contains("Vendas e lucro por período", "Faturamento", "Custo dos ingredientes", "Lucro",
                "Ticket médio", br(dia1), br(dia2), "1 pedido(s) que contam como venda",
                "Cancelados no período: 1 pedido(s), R$ 10,00")
                .contains("R$ 20,00", "R$ 12,00", "R$ 8,00")
                .contains("Faturamento por dia", "Faturamento por forma de pagamento", "Produtos mais vendidos")
                .contains("prod-relweb" + sufixo)
                .doesNotContain("Nenhuma venda no período");
        assertThat(pagina).contains("value=\"" + dia1 + "\"", "value=\"" + dia2 + "\"");
    }

    @Test
    void deveMostrarAsTabelasPorDiaFormaEProduto() throws Exception {
        criarProdutoDeTeste();
        pedidoEm(dia1.atTime(10, 0), 2, "PIX", "EM_PREPARO");
        pedidoEm(dia2.atTime(11, 0), 1, "DINHEIRO", "EM_PREPARO");
        pedidoEm(dia2.atTime(12, 0), 1, "CREDITO", "EM_PREPARO", "CANCELADO");

        String pagina = html(abrir(periodo(dia1, dia2)).andExpect(status().isOk()));

        String tabelaPorDia = pagina.substring(pagina.indexOf("Faturamento por dia"));
        assertThat(linha(tabelaPorDia, br(dia1))).contains("R$ 20,00");
        assertThat(linha(tabelaPorDia, br(dia2))).contains("R$ 10,00");
        assertThat(linha(pagina, "Dinheiro")).contains("R$ 10,00");
        assertThat(linha(pagina, "PIX")).contains("R$ 20,00");
        assertThat(pagina).doesNotContain("Crédito");
        assertThat(linha(pagina, "prod-relweb" + sufixo)).contains("R$ 30,00");
    }

    @Test
    void deveMostrarPrejuizoQuandoOCustoPassaDoFaturamento() throws Exception {
        criarProdutoDeTeste();
        pedidoEm(dia1.atTime(10, 0), 1, "PIX", "EM_PREPARO");
        jdbc.update("UPDATE produtos SET preco = 4.00 WHERE id_produto = ?", produto);
        pedidoEm(dia1.atTime(11, 0), 1, "PIX", "EM_PREPARO");

        String pagina = html(abrir(periodo(dia1, dia1)).andExpect(status().isOk()));

        assertThat(pagina).contains("R$ 14,00", "R$ 12,00", "R$ 2,00").doesNotContain("Prejuízo no período");
        jdbc.update("UPDATE produtos SET preco = 1.00 WHERE id_produto = ?", produto);
        pedidoEm(dia2.atTime(10, 0), 1, "PIX", "EM_PREPARO");
        String comPrejuizo = html(abrir(periodo(dia2, dia2)).andExpect(status().isOk()));
        assertThat(comPrejuizo).contains("Prejuízo no período", "R$ -5,00");
    }

    @Test
    void deveTerUmLinkParaORelatorioDeEstoque() throws Exception {
        String pagina = html(abrir(periodo(dia1, dia2)).andExpect(status().isOk()));

        assertThat(pagina).contains("href=\"/relatorios/estoque\"", "Relatório de estoque");
    }

    // ---------- vazio ----------

    @Test
    void deveMostrarEstadoVazioQuandoNaoHaPedidosNoPeriodo() throws Exception {
        String pagina = html(abrir(periodo(dia1, dia2)).andExpect(status().isOk()));

        assertThat(pagina).contains("Nenhuma venda no período", br(dia1), br(dia2))
                .doesNotContain("Custo dos ingredientes", "Faturamento por dia", "Produtos mais vendidos");
    }

    @Test
    void deveUsarOPeriodoPadraoQuandoNaoHaDatasOuElasEstaoEmBranco() throws Exception {
        String hoje = LocalDate.now().toString();

        String semParametros = html(abrir("/relatorios").andExpect(status().isOk()));
        assertThat(semParametros).contains("value=\"" + hoje + "\"", "Período de");

        String emBranco = html(abrir("/relatorios?inicio=&fim=").andExpect(status().isOk()));
        assertThat(emBranco).contains("value=\"" + hoje + "\"", "Período de")
                .doesNotContain("Informe uma data válida.");
    }

    @Test
    void deveAceitarSoOInicioOuSoOFim() throws Exception {
        String soInicio = html(abrir("/relatorios?inicio=" + dia1).andExpect(status().isOk()));
        assertThat(soInicio).contains(br(dia1)).doesNotContain(RelatorioVendasService.MENSAGEM_PERIODO_INVERTIDO);

        String soFim = html(abrir("/relatorios?fim=" + dia2).andExpect(status().isOk()));
        assertThat(soFim).contains(br(dia2)).contains(br(dia2.minusDays(29)));
    }

    // ---------- erro ----------

    @Test
    void deveMostrarErroDePeriodoInvertidoSemResultadoEMantendoAsDatas() throws Exception {
        String pagina = html(abrir(periodo(dia2, dia1)).andExpect(status().isOk()));

        assertThat(pagina).contains(RelatorioVendasService.MENSAGEM_PERIODO_INVERTIDO,
                "value=\"" + dia2 + "\"", "value=\"" + dia1 + "\"")
                .doesNotContain("Período de", "Nenhuma venda no período", "Faturamento por dia");
    }

    @Test
    void deveMostrarErroDeDataInvalidaSemQuebrarATela() throws Exception {
        String pagina = html(abrir("/relatorios?inicio=abc&fim=" + dia2).andExpect(status().isOk()));
        assertThat(pagina).contains(RelatorioController.MENSAGEM_DATA_INVALIDA, "value=\"abc\"")
                .doesNotContain("Período de");

        String dataImpossivel = html(abrir("/relatorios?inicio=2026-02-30&fim=2026-03-01").andExpect(status().isOk()));
        assertThat(dataImpossivel).contains(RelatorioController.MENSAGEM_DATA_INVALIDA);
    }

    /** A linha da tabela (de "<tr" a "</tr>") que contem o texto dado. */
    private String linha(String pagina, String texto) {
        int posicao = pagina.indexOf(texto);
        assertThat(posicao).as("a pagina deve conter " + texto).isNotNegative();
        return pagina.substring(pagina.lastIndexOf("<tr", posicao), pagina.indexOf("</tr>", posicao));
    }
}
