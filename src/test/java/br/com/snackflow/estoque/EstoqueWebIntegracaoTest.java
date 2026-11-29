package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.funcionario.Funcionario;
import br.com.snackflow.funcionario.FuncionarioRepository;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Telas de estoque com o MySQL real: rotas, perfis (403), CSRF, validacao, regras do Service e
 * renderizacao. Cada teste cria o proprio funcionario e os proprios ingredientes (nomes unicos) e e
 * desfeito ao final (@Transactional). Nao chama a procedure.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class EstoqueWebIntegracaoTest {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private EstoqueService servico;

    @Autowired
    private EstoqueRepository estoque;

    @Autowired
    private IngredienteRepository ingredientes;

    @Autowired
    private FuncionarioRepository funcionarios;

    private MockMvc mvc;
    private UsuarioLogado estoquista;
    private String sufixo;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        sufixo = String.valueOf(System.nanoTime());
        Funcionario funcionario = funcionarios.saveAndFlush(
                new Funcionario("Estoquista " + sufixo, "Estoquista", Perfil.ESTOQUE, "it-web-" + sufixo, "hash"));
        estoquista = UsuarioLogado.de(funcionario);
    }

    // ------------------------------------------------------------------ apoio

    private Integer criarIngrediente(String nome, Unidade unidade) {
        IngredienteForm form = new IngredienteForm();
        form.setNome(nome);
        form.setUnidade(unidade);
        form.setEstoqueMinimo("10");
        servico.cadastrarIngrediente(form);
        return ingredientes.findByNome(nome).orElseThrow().getId();
    }

    private void comprar(Integer id, String quantidade) {
        CompraForm form = new CompraForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidade);
        form.setCustoUnitario("2");
        servico.registrarCompra(form, estoquista);
    }

    // -------------------------------------------------------- acesso e perfis

    @Test
    void deveRedirecionarAnonimoParaOLogin() throws Exception {
        mvc.perform(get("/estoque")).andExpect(redirectedUrl("/login"));
    }

    @ParameterizedTest
    @EnumSource(value = Perfil.class, names = {"CAIXA", "COZINHA"})
    void deveNegarOEstoqueAosPerfisSemAcesso(Perfil perfil) throws Exception {
        UsuarioLogado intruso = new UsuarioLogado(999, "Intruso", "intruso", "hash", perfil, true);

        mvc.perform(get("/estoque").with(user(intruso))).andExpect(status().isForbidden());
        mvc.perform(get("/estoque/compra").with(user(intruso))).andExpect(status().isForbidden());
        mvc.perform(get("/estoque/ingredientes/novo").with(user(intruso))).andExpect(status().isForbidden());
        mvc.perform(post("/estoque/perda").with(user(intruso)).with(csrf())).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(value = Perfil.class, names = {"ESTOQUE", "ADMIN"})
    void devePermitirOEstoqueAosPerfisComAcesso(Perfil perfil) throws Exception {
        UsuarioLogado usuario = new UsuarioLogado(estoquista.getId(), "Teste", "teste", "hash", perfil, true);

        mvc.perform(get("/estoque").with(user(usuario)))
                .andExpect(status().isOk()).andExpect(view().name("estoque/lista"));
        mvc.perform(get("/estoque/compra").with(user(usuario)))
                .andExpect(status().isOk()).andExpect(view().name("estoque/movimentacao-form"));
        mvc.perform(get("/estoque/perda").with(user(usuario))).andExpect(status().isOk());
        mvc.perform(get("/estoque/ajuste").with(user(usuario))).andExpect(status().isOk());
        mvc.perform(get("/estoque/ingredientes/novo").with(user(usuario)))
                .andExpect(status().isOk()).andExpect(view().name("estoque/ingrediente-form"));
    }

    @Test
    void deveExigirCsrfNosPosts() throws Exception {
        mvc.perform(post("/estoque/compra").with(user(estoquista))).andExpect(status().isForbidden());
    }

    // ----------------------------------------------------------------- lista

    @Test
    void deveMostrarOIngredienteEOEstadoVazioDoExtrato() throws Exception {
        String nome = "item-web-" + sufixo;
        Integer id = criarIngrediente(nome, Unidade.G);

        mvc.perform(get("/estoque").param("ingrediente", String.valueOf(id)).with(user(estoquista)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(nome)))
                .andExpect(content().string(containsString("Nenhuma movimenta")));
    }

    @Test
    void deveMostrarOExtratoComAsMovimentacoesDoIngrediente() throws Exception {
        String nome = "item-extrato-" + sufixo;
        Integer id = criarIngrediente(nome, Unidade.UN);
        comprar(id, "5");

        mvc.perform(get("/estoque").param("ingrediente", String.valueOf(id)).with(user(estoquista)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Estoquista " + sufixo)))
                .andExpect(content().string(containsString("Compra")));
    }

    // ---------------------------------------------------------- movimentacoes

    @Test
    void deveRegistrarCompraEmQuilogramasPelaTela() throws Exception {
        Integer id = criarIngrediente("item-compra-" + sufixo, Unidade.G);

        mvc.perform(post("/estoque/compra").with(user(estoquista)).with(csrf())
                        .param("idIngrediente", String.valueOf(id)).param("quantidade", "2")
                        .param("unidadeCompra", "KG").param("custoUnitario", "25,90"))
                .andExpect(redirectedUrl("/estoque"))
                .andExpect(flash().attribute("ok", "Compra registrada."));

        assertThat(estoque.buscarIngrediente(id).orElseThrow().saldo()).isEqualByComparingTo("2000");
    }

    @Test
    void deveMostrarOErroDeFormatoQuandoACompraNaoTemCusto() throws Exception {
        Integer id = criarIngrediente("item-semcusto-" + sufixo, Unidade.G);

        mvc.perform(post("/estoque/compra").with(user(estoquista)).with(csrf())
                        .param("idIngrediente", String.valueOf(id)).param("quantidade", "2")
                        .param("unidadeCompra", "BASE").param("custoUnitario", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("estoque/movimentacao-form"))
                .andExpect(model().attributeHasFieldErrors("form", "custoUnitario"))
                .andExpect(content().string(containsString("Informe o custo.")));
    }

    @Test
    void deveMostrarOErroDeRegraQuandoAPerdaExcedeOSaldo() throws Exception {
        Integer id = criarIngrediente("item-perda-" + sufixo, Unidade.UN);
        comprar(id, "2");

        mvc.perform(post("/estoque/perda").with(user(estoquista)).with(csrf())
                        .param("idIngrediente", String.valueOf(id)).param("quantidade", "3")
                        .param("justificativa", "Queda"))
                .andExpect(status().isOk())
                .andExpect(view().name("estoque/movimentacao-form"))
                .andExpect(model().attribute("erro", containsString("Saldo insuficiente")));

        assertThat(estoque.buscarIngrediente(id).orElseThrow().saldo()).isEqualByComparingTo("2");
    }

    @Test
    void deveRegistrarPerdaEAjustePelaTela() throws Exception {
        Integer id = criarIngrediente("item-pa-" + sufixo, Unidade.UN);
        comprar(id, "10");

        mvc.perform(post("/estoque/perda").with(user(estoquista)).with(csrf())
                        .param("idIngrediente", String.valueOf(id)).param("quantidade", "3")
                        .param("justificativa", "Validade vencida"))
                .andExpect(redirectedUrl("/estoque"))
                .andExpect(flash().attribute("ok", "Perda registrada."));

        mvc.perform(post("/estoque/ajuste").with(user(estoquista)).with(csrf())
                        .param("idIngrediente", String.valueOf(id)).param("quantidade", "1")
                        .param("tipo", "ENTRADA").param("justificativa", "Contagem do inventario"))
                .andExpect(redirectedUrl("/estoque"))
                .andExpect(flash().attribute("ok", "Ajuste registrado."));

        assertThat(estoque.buscarIngrediente(id).orElseThrow().saldo()).isEqualByComparingTo("8");
    }

    @Test
    void deveExigirOSentidoDoAjustePelaTela() throws Exception {
        Integer id = criarIngrediente("item-sentido-" + sufixo, Unidade.UN);

        mvc.perform(post("/estoque/ajuste").with(user(estoquista)).with(csrf())
                        .param("idIngrediente", String.valueOf(id)).param("quantidade", "1")
                        .param("justificativa", "Correcao"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "tipo"));
    }

    // ------------------------------------------------------------ ingredientes

    @Test
    void deveCadastrarEditarEInativarIngredientePelaTela() throws Exception {
        String nome = "item-crud-" + sufixo;

        mvc.perform(post("/estoque/ingredientes/novo").with(user(estoquista)).with(csrf())
                        .param("nome", nome).param("unidade", "ML").param("estoqueMinimo", "12,5"))
                .andExpect(redirectedUrl("/estoque"))
                .andExpect(flash().attribute("ok", "Ingrediente cadastrado."));
        Integer id = ingredientes.findByNome(nome).orElseThrow().getId();

        mvc.perform(get("/estoque/ingredientes/" + id + "/editar").with(user(estoquista)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(nome)));

        mvc.perform(post("/estoque/ingredientes/" + id + "/editar").with(user(estoquista)).with(csrf())
                        .param("nome", nome + "-b").param("unidade", "ML").param("estoqueMinimo", "20"))
                .andExpect(redirectedUrl("/estoque"))
                .andExpect(flash().attribute("ok", "Ingrediente atualizado."));

        mvc.perform(post("/estoque/ingredientes/" + id + "/inativar").with(user(estoquista)).with(csrf()))
                .andExpect(redirectedUrl("/estoque"))
                .andExpect(flash().attribute("ok", "Ingrediente inativado."));
        assertThat(servico.opcoesDeIngredientes()).doesNotContainKey(id);

        mvc.perform(post("/estoque/ingredientes/" + id + "/ativar").with(user(estoquista)).with(csrf()))
                .andExpect(redirectedUrl("/estoque"));
        assertThat(servico.opcoesDeIngredientes()).containsKey(id);
    }

    @Test
    void deveRecusarNomeDuplicadoPelaTela() throws Exception {
        String nome = "item-dup-" + sufixo;
        criarIngrediente(nome, Unidade.G);

        mvc.perform(post("/estoque/ingredientes/novo").with(user(estoquista)).with(csrf())
                        .param("nome", nome).param("unidade", "G").param("estoqueMinimo", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("estoque/ingrediente-form"))
                .andExpect(model().attribute("erro", "Já existe um ingrediente com este nome."));
    }

    @Test
    void deveMostrarOErroDeFormatoNoCadastroSemCampos() throws Exception {
        mvc.perform(post("/estoque/ingredientes/novo").with(user(estoquista)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "nome", "unidade", "estoqueMinimo"));
    }
}
