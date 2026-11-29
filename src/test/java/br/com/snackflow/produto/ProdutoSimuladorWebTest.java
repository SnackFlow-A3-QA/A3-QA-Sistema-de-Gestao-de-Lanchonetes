package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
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
 * Tela do simulador de preco com o MySQL real: perfis, CSRF, validacao, resultado da simulacao, aplicacao
 * explicita do preco e mensagens de erro. Cada teste cria os proprios dados com nomes unicos e e desfeito
 * ao final (@Transactional); nao usa a procedure nem os dados de exemplo.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProdutoSimuladorWebTest {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ProdutoService produtoServico;

    @Autowired
    private ProdutoFichaService fichaServico;

    private MockMvc mvc;
    private String sufixo;
    private Integer categoria;
    private Integer ingrediente;
    private final UsuarioLogado admin = new UsuarioLogado(1, "Carlos Silva", "admin", "hash", Perfil.ADMIN, true);

    @BeforeEach
    void configurar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        sufixo = "-" + System.nanoTime();
        jdbc.update("INSERT INTO categorias (nome) VALUES (?)", "cat-simweb" + sufixo);
        categoria = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, saldo_atual, custo_atual) "
                + "VALUES (?, 'G', 0, 1000, 2.0000)", "ing-simweb" + sufixo);
        ingrediente = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    private Integer criarProduto(String preco, String quantidadeNaReceita) {
        ProdutoForm form = new ProdutoForm();
        form.setNome("prod-simweb" + sufixo);
        form.setIdCategoria(categoria);
        form.setPreco(preco);
        Integer id = produtoServico.cadastrar(form);
        if (quantidadeNaReceita != null) {
            FichaForm ficha = new FichaForm();
            ficha.setIdIngrediente(ingrediente);
            ficha.setQuantidade(quantidadeNaReceita);
            fichaServico.salvarItem(id, ficha);
        }
        return id;
    }

    private String html(ResultActions resultado) throws Exception {
        return resultado.andReturn().getResponse().getContentAsString();
    }

    private ResultActions simular(Integer id, String margem) throws Exception {
        return mvc.perform(post("/produtos/" + id + "/simulador").with(user(admin)).with(csrf())
                .param("margem", margem));
    }

    // ---------- acesso ----------

    @ParameterizedTest
    @ValueSource(strings = {"CAIXA", "COZINHA", "ESTOQUE"})
    void deveNegarAcessoAosPerfisSemPermissao(String perfil) throws Exception {
        mvc.perform(get("/produtos/1/simulador").with(user("u").roles(perfil))).andExpect(status().isForbidden());
        mvc.perform(post("/produtos/1/simulador").with(user("u").roles(perfil)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/produtos/1/simulador/aplicar").with(user("u").roles(perfil)).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void deveRedirecionarAnonimoParaLoginEExigirCsrfNaAplicacao() throws Exception {
        Integer id = criarProduto("8,00", "3");

        mvc.perform(get("/produtos/" + id + "/simulador")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/produtos/" + id + "/simulador/aplicar").with(user(admin)).param("margem", "50"))
                .andExpect(status().isForbidden());
        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("8.00");
    }

    // ---------- tela ----------

    @Test
    void deveExibirOFormularioSemResultado() throws Exception {
        Integer id = criarProduto("8,00", "3");

        String pagina = html(mvc.perform(get("/produtos/" + id + "/simulador").with(user(admin)))
                .andExpect(status().isOk()));

        assertThat(pagina).contains("Simulador de preço", "name=\"margem\"", "Calcular", "R$ 6,00", "Simulador")
                .doesNotContain("Resultado da simulação", "Aplicar este preço");
    }

    @Test
    void deveAvisarEEsconderOFormularioQuandoOProdutoNaoTemReceita() throws Exception {
        Integer id = criarProduto("8,00", null);

        String pagina = html(mvc.perform(get("/produtos/" + id + "/simulador").with(user(admin)))
                .andExpect(status().isOk()));

        assertThat(pagina).contains("Este produto não tem receita. Monte a ficha técnica antes de simular o preço.")
                .doesNotContain("name=\"margem\"");
    }

    // ---------- simular ----------

    @Test
    void deveMostrarOResultadoSemAlterarOPreco() throws Exception {
        Integer id = criarProduto("8,00", "3");

        String pagina = html(simular(id, "40").andExpect(status().isOk()));

        assertThat(pagina).contains("Resultado da simulação", "Preço sugerido", "R$ 10,00", "40,00%", "R$ 2,00",
                "Aplicar este preço", "name=\"margem\"", "value=\"40\"");
        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("8.00");
    }

    @Test
    void deveAceitarMargemComVirgulaNaTela() throws Exception {
        Integer id = criarProduto("8,00", "3");

        String pagina = html(simular(id, "35,5").andExpect(status().isOk()));

        assertThat(pagina).contains("Resultado da simulação", "R$ 9,30", "35,50%");
    }

    @Test
    void deveMostrarErrosDeFormatoEDeFaixaSemResultado() throws Exception {
        Integer id = criarProduto("8,00", "3");

        String vazia = html(simular(id, " ").andExpect(status().isOk()));
        assertThat(vazia).contains("Informe a margem desejada.").doesNotContain("Resultado da simulação");

        String invalida = html(simular(id, "abc").andExpect(status().isOk()));
        assertThat(invalida).contains("Informe uma margem válida, por exemplo 40 ou 35,5.")
                .doesNotContain("Resultado da simulação");

        String foraDaFaixa = html(simular(id, "100").andExpect(status().isOk()));
        assertThat(foraDaFaixa).contains(ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA)
                .doesNotContain("Resultado da simulação");

        String negativa = html(simular(id, "-1").andExpect(status().isOk()));
        assertThat(negativa).contains(ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA);
        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("8.00");
    }

    @Test
    void deveMostrarAvisoDeSemReceitaAoSimularProdutoSemReceita() throws Exception {
        Integer id = criarProduto("8,00", null);

        String pagina = html(simular(id, "40").andExpect(status().isOk()));

        assertThat(pagina).contains(ProdutoSimuladorService.MENSAGEM_SEM_RECEITA)
                .doesNotContain("Resultado da simulação");
    }

    @Test
    void deveVoltarParaARaizQuandoOProdutoNaoExiste() throws Exception {
        mvc.perform(get("/produtos/" + Integer.MAX_VALUE + "/simulador").with(user(admin)))
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("erro", ProdutoService.MENSAGEM_NAO_ENCONTRADO));
        simular(Integer.MAX_VALUE, "40")
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("erro", ProdutoService.MENSAGEM_NAO_ENCONTRADO));
    }

    // ---------- aplicar ----------

    @Test
    void deveAplicarOPrecoSoNaAcaoExplicita() throws Exception {
        Integer id = criarProduto("8,00", "3");

        mvc.perform(post("/produtos/" + id + "/simulador/aplicar").with(user(admin)).with(csrf())
                        .param("margem", "50"))
                .andExpect(redirectedUrl("/produtos/" + id + "/simulador"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_PRECO_APLICADO + "12,00."));

        ProdutoLinha linha = produtoServico.detalhe(id);
        assertThat(linha.preco()).isEqualByComparingTo("12.00");
        assertThat(linha.margemPercentual()).isEqualByComparingTo("50.0");
    }

    @Test
    void deveAvisarSemMudarOPrecoQuandoNaoPodeAplicar() throws Exception {
        Integer comReceita = criarProduto("8,00", "3");

        mvc.perform(post("/produtos/" + comReceita + "/simulador/aplicar").with(user(admin)).with(csrf())
                        .param("margem", "100"))
                .andExpect(redirectedUrl("/produtos/" + comReceita + "/simulador"))
                .andExpect(flash().attribute("erro", ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA));
        mvc.perform(post("/produtos/" + comReceita + "/simulador/aplicar").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos/" + comReceita + "/simulador"))
                .andExpect(flash().attribute("erro", ProdutoSimuladorService.MENSAGEM_MARGEM_OBRIGATORIA));
        assertThat(produtoServico.detalhe(comReceita).preco()).isEqualByComparingTo("8.00");
    }
}
