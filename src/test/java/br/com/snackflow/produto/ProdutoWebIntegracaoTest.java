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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Telas de produtos com o MySQL real: rotas, perfis, CSRF, validacao, mensagens de erro, redirecionamentos
 * e o que aparece na lista, na ficha tecnica e nas opcoes. Cada teste cria os proprios dados com nomes
 * unicos e e desfeito ao final (@Transactional); nao usa a procedure nem os dados de exemplo e so
 * confere o que o proprio teste criou (por exemplo, a linha da tabela com o nome do produto).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProdutoWebIntegracaoTest {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ProdutoService servico;

    @Autowired
    private ProdutoFichaService fichaServico;

    private MockMvc mvc;
    private String sufixo;
    private final UsuarioLogado admin = new UsuarioLogado(1, "Carlos Silva", "admin", "hash", Perfil.ADMIN, true);

    @BeforeEach
    void configurar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        sufixo = "-" + System.nanoTime();
    }

    // ---------- apoio ----------

    private Integer criarCategoria() {
        jdbc.update("INSERT INTO categorias (nome) VALUES (?)", "cat-web" + sufixo);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    private Integer criarIngrediente(String nome, boolean ativo) {
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, saldo_atual, custo_atual, ativo) "
                + "VALUES (?, 'G', 0, 1000, 2.0000, ?)", nome, ativo);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    private Integer criarProduto(String nome, Integer categoria, String preco) {
        ProdutoForm form = new ProdutoForm();
        form.setNome(nome);
        form.setIdCategoria(categoria);
        form.setPreco(preco);
        return servico.cadastrar(form);
    }

    private void colocarNaReceita(Integer produto, Integer ingrediente, String quantidade) {
        FichaForm form = new FichaForm();
        form.setIdIngrediente(ingrediente);
        form.setQuantidade(quantidade);
        fichaServico.salvarItem(produto, form);
    }

    private Integer criarOpcao(Integer produto, String tipo, String nome, Integer ingrediente, String quantidade,
                               String preco) {
        OpcaoForm form = new OpcaoForm();
        form.setTipo(tipo);
        form.setNome(nome);
        form.setIdIngrediente(ingrediente);
        form.setQuantidade(quantidade);
        form.setPrecoAdicional(preco);
        fichaServico.adicionarOpcao(produto, form);
        return fichaServico.opcoes(produto).stream().filter(o -> o.nome().equals(nome)).findFirst().orElseThrow().id();
    }

    private MockHttpServletRequestBuilder postProduto(String url, String nome, Integer categoria, String preco) {
        MockHttpServletRequestBuilder requisicao = post(url).with(user(admin)).with(csrf())
                .param("nome", nome).param("descricao", "descricao de teste").param("preco", preco);
        return categoria == null ? requisicao : requisicao.param("idCategoria", String.valueOf(categoria));
    }

    private String html(ResultActions resultado) throws Exception {
        return resultado.andReturn().getResponse().getContentAsString();
    }

    /** A linha inteira da tabela (de "<tr" a "</tr>") que contem o texto dado. */
    private String linhaDaTabela(String pagina, String texto) {
        int posicao = pagina.indexOf(texto);
        assertThat(posicao).as("a pagina deve conter " + texto).isNotNegative();
        return pagina.substring(pagina.lastIndexOf("<tr", posicao), pagina.indexOf("</tr>", posicao));
    }

    // ---------- acesso ----------

    @ParameterizedTest
    @ValueSource(strings = {"CAIXA", "COZINHA", "ESTOQUE"})
    void deveNegarAcessoAosPerfisSemPermissao(String perfil) throws Exception {
        for (String rota : new String[] {"/produtos", "/produtos/novo", "/produtos/1/editar", "/produtos/1/ficha",
                "/produtos/1/opcoes"}) {
            mvc.perform(get(rota).with(user("u").roles(perfil))).andExpect(status().isForbidden());
        }
        for (String rota : new String[] {"/produtos/novo", "/produtos/1/editar", "/produtos/1/inativar",
                "/produtos/1/ativar", "/produtos/1/ficha/itens", "/produtos/1/ficha/itens/1/remover",
                "/produtos/1/opcoes", "/produtos/1/opcoes/1/inativar", "/produtos/1/opcoes/1/ativar"}) {
            mvc.perform(post(rota).with(user("u").roles(perfil)).with(csrf())).andExpect(status().isForbidden());
        }
    }

    @Test
    void deveRedirecionarAnonimoParaLoginEExigirCsrf() throws Exception {
        mvc.perform(get("/produtos")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/produtos/novo").with(user(admin)).param("nome", "prod-web" + sufixo)
                        .param("idCategoria", "1").param("preco", "10"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM produtos WHERE nome = ?", Integer.class,
                "prod-web" + sufixo)).isZero();
    }

    // ---------- lista ----------

    @Test
    void deveListarComCustoMargemEAlertas() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer lucrativo = criarProduto("prod-web-a" + sufixo, categoria, "10,00");
        colocarNaReceita(lucrativo, ingrediente, "3");
        criarProduto("prod-web-b" + sufixo, categoria, "10,00");
        Integer prejuizo = criarProduto("prod-web-c" + sufixo, categoria, "5,00");
        colocarNaReceita(prejuizo, ingrediente, "3");

        String pagina = html(mvc.perform(get("/produtos").with(user(admin))).andExpect(status().isOk()));

        assertThat(pagina).contains("Novo produto", "Cardápio e produtos");
        String lucrativoHtml = linhaDaTabela(pagina, "prod-web-a" + sufixo);
        assertThat(lucrativoHtml).contains("cat-web" + sufixo, "R$ 10,00", "R$ 6,00", "R$ 4,00", "40,0%",
                "Ficha técnica", "Opções", "Editar", "Inativar").doesNotContain("Abaixo do custo", "Sem receita");
        String semReceitaHtml = linhaDaTabela(pagina, "prod-web-b" + sufixo);
        assertThat(semReceitaHtml).contains("Sem receita: não vendável", "—").doesNotContain("Abaixo do custo");
        String prejuizoHtml = linhaDaTabela(pagina, "prod-web-c" + sufixo);
        assertThat(prejuizoHtml).contains("Abaixo do custo", "R$ 6,00", "-20,0%");
    }

    @Test
    void deveMostrarReativarParaProdutoInativo() throws Exception {
        Integer categoria = criarCategoria();
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");
        servico.alterarSituacao(id, false);

        String pagina = html(mvc.perform(get("/produtos").with(user(admin))).andExpect(status().isOk()));

        assertThat(linhaDaTabela(pagina, "prod-web" + sufixo)).contains("Inativo", "Reativar")
                .doesNotContain("Inativar");
    }

    // ---------- cadastro ----------

    @Test
    void deveExibirFormularioDeCadastroComAsCategorias() throws Exception {
        criarCategoria();

        String pagina = html(mvc.perform(get("/produtos/novo").with(user(admin))).andExpect(status().isOk()));

        assertThat(pagina).contains("Novo produto", "name=\"nome\"", "name=\"descricao\"", "name=\"idCategoria\"",
                "name=\"preco\"", "cat-web" + sufixo);
    }

    @Test
    void deveCadastrarERedirecionarParaAFichaTecnica() throws Exception {
        Integer categoria = criarCategoria();
        String nome = "prod-web" + sufixo;

        mvc.perform(postProduto("/produtos/novo", "  " + nome + "  ", categoria, "25,90"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("ok", ProdutoController.OK_CADASTRADO));

        Integer id = jdbc.queryForObject("SELECT id_produto FROM produtos WHERE nome = ?", Integer.class, nome);
        ProdutoLinha linha = servico.detalhe(id);
        assertThat(linha.preco()).isEqualByComparingTo("25.90");
        assertThat(linha.semReceita()).isTrue();
        mvc.perform(postProduto("/produtos/novo", nome + "-2", categoria, "25,90"))
                .andExpect(redirectedUrl("/produtos/" + jdbc.queryForObject(
                        "SELECT id_produto FROM produtos WHERE nome = ?", Integer.class, nome + "-2") + "/ficha"));
    }

    @Test
    void deveMostrarErroDeCamposNoFormularioSemGravar() throws Exception {
        Integer categoria = criarCategoria();
        String nome = "prod-web" + sufixo;

        String semNome = html(mvc.perform(postProduto("/produtos/novo", " ", categoria, "10"))
                .andExpect(status().isOk()));
        assertThat(semNome).contains("Informe o nome do produto.", "Novo produto");

        String semCategoria = html(mvc.perform(postProduto("/produtos/novo", nome, null, "10"))
                .andExpect(status().isOk()));
        assertThat(semCategoria).contains("Selecione a categoria.");

        String precoInvalido = html(mvc.perform(postProduto("/produtos/novo", nome, categoria, "abc"))
                .andExpect(status().isOk()));
        assertThat(precoInvalido).contains("Informe um preço válido, por exemplo 25,90.", "value=\"" + nome + "\"");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM produtos WHERE nome = ?", Integer.class, nome)).isZero();
    }

    @Test
    void deveMostrarErroDeRegraDeNegocioNoFormulario() throws Exception {
        Integer categoria = criarCategoria();
        String nome = "prod-web" + sufixo;
        criarProduto(nome, categoria, "10,00");

        String negativo = html(mvc.perform(postProduto("/produtos/novo", nome + "-x", categoria, "-1"))
                .andExpect(status().isOk()));
        assertThat(negativo).contains(ProdutoService.MENSAGEM_PRECO_NEGATIVO);

        String duplicado = html(mvc.perform(postProduto("/produtos/novo", nome.toUpperCase(), categoria, "10"))
                .andExpect(status().isOk()));
        assertThat(duplicado).contains(ProdutoService.MENSAGEM_NOME_DUPLICADO);

        String categoriaInexistente = html(mvc.perform(postProduto("/produtos/novo", nome + "-y", Integer.MAX_VALUE,
                "10")).andExpect(status().isOk()));
        assertThat(categoriaInexistente).contains(ProdutoService.MENSAGEM_CATEGORIA_INEXISTENTE);
    }

    // ---------- edicao e situacao ----------

    @Test
    void deveExibirFormularioDeEdicaoComOsDadosDoProduto() throws Exception {
        Integer categoria = criarCategoria();
        Integer id = criarProduto("prod-web" + sufixo, categoria, "25,9");

        String pagina = html(mvc.perform(get("/produtos/" + id + "/editar").with(user(admin)))
                .andExpect(status().isOk()));

        assertThat(pagina).contains("Editar produto", "prod-web" + sufixo, "value=\"25,90\"")
                .containsPattern("value=\"" + categoria + "\"[^>]*selected");
    }

    @Test
    void deveAtualizarERedirecionarParaALista() throws Exception {
        Integer categoria = criarCategoria();
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");

        mvc.perform(postProduto("/produtos/" + id + "/editar", "prod-web-novo" + sufixo, categoria, "12,50"))
                .andExpect(redirectedUrl("/produtos"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_ATUALIZADO));

        ProdutoLinha linha = servico.detalhe(id);
        assertThat(linha.nome()).isEqualTo("prod-web-novo" + sufixo);
        assertThat(linha.preco()).isEqualByComparingTo("12.50");
    }

    @Test
    void deveMostrarErrosNaEdicao() throws Exception {
        Integer categoria = criarCategoria();
        Integer id = criarProduto("prod-web-a" + sufixo, categoria, "10,00");
        criarProduto("prod-web-b" + sufixo, categoria, "10,00");

        String invalido = html(mvc.perform(postProduto("/produtos/" + id + "/editar", "", categoria, "10"))
                .andExpect(status().isOk()));
        assertThat(invalido).contains("Informe o nome do produto.", "Editar produto");

        String duplicado = html(mvc.perform(postProduto("/produtos/" + id + "/editar", "prod-web-b" + sufixo,
                categoria, "10")).andExpect(status().isOk()));
        assertThat(duplicado).contains(ProdutoService.MENSAGEM_NOME_DUPLICADO);

        String inexistente = html(mvc.perform(postProduto("/produtos/" + Integer.MAX_VALUE + "/editar", "x" + sufixo,
                categoria, "10")).andExpect(status().isOk()));
        assertThat(inexistente).contains(ProdutoService.MENSAGEM_NAO_ENCONTRADO);
        assertThat(servico.detalhe(id).nome()).isEqualTo("prod-web-a" + sufixo);
    }

    @Test
    void deveVoltarParaARaizComMensagemAoEditarProdutoInexistente() throws Exception {
        mvc.perform(get("/produtos/" + Integer.MAX_VALUE + "/editar").with(user(admin)))
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("erro", ProdutoService.MENSAGEM_NAO_ENCONTRADO));
    }

    @Test
    void deveInativarEReativarPreservandoOProduto() throws Exception {
        Integer categoria = criarCategoria();
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");

        mvc.perform(post("/produtos/" + id + "/inativar").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_INATIVADO));
        assertThat(servico.detalhe(id).ativo()).isFalse();

        mvc.perform(post("/produtos/" + id + "/ativar").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_REATIVADO));
        assertThat(servico.detalhe(id).ativo()).isTrue();
    }

    @Test
    void deveAvisarAoMudarSituacaoDeProdutoInexistente() throws Exception {
        mvc.perform(post("/produtos/" + Integer.MAX_VALUE + "/inativar").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos"))
                .andExpect(flash().attribute("erro", ProdutoService.MENSAGEM_NAO_ENCONTRADO));
        mvc.perform(post("/produtos/" + Integer.MAX_VALUE + "/ativar").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos"))
                .andExpect(flash().attribute("erro", ProdutoService.MENSAGEM_NAO_ENCONTRADO));
    }

    // ---------- ficha tecnica ----------

    @Test
    void deveMostrarFichaVaziaComAvisoDeProdutoNaoVendavel() throws Exception {
        Integer categoria = criarCategoria();
        criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");

        String pagina = html(mvc.perform(get("/produtos/" + id + "/ficha").with(user(admin)))
                .andExpect(status().isOk()));

        assertThat(pagina).contains("prod-web" + sufixo, "Receita vazia", "ainda não tem receita",
                "Sem receita: não vendável", "name=\"idIngrediente\"", "name=\"quantidade\"", "ing-web" + sufixo);
    }

    @Test
    void deveMostrarAReceitaComCustoEMargemNoCabecalho() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");
        colocarNaReceita(id, ingrediente, "3");

        String pagina = html(mvc.perform(get("/produtos/" + id + "/ficha").with(user(admin)))
                .andExpect(status().isOk()));

        assertThat(pagina).contains("ing-web" + sufixo, "3,000", "Remover", "R$ 6,00", "R$ 4,00", "40,0%")
                .doesNotContain("Receita vazia", "ainda não tem receita");
    }

    @Test
    void deveSalvarItemDaFichaERedirecionar() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");

        mvc.perform(post("/produtos/" + id + "/ficha/itens").with(user(admin)).with(csrf())
                        .param("idIngrediente", String.valueOf(ingrediente)).param("quantidade", "1,5"))
                .andExpect(redirectedUrl("/produtos/" + id + "/ficha"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_ITEM_SALVO));

        assertThat(fichaServico.receita(id)).hasSize(1);
        assertThat(fichaServico.receita(id).get(0).quantidade()).isEqualByComparingTo("1.500");
    }

    @Test
    void deveMostrarErrosAoSalvarItemDaFicha() throws Exception {
        Integer categoria = criarCategoria();
        Integer inativo = criarIngrediente("ing-inativo" + sufixo, false);
        Integer ativo = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");

        String semIngrediente = html(mvc.perform(post("/produtos/" + id + "/ficha/itens").with(user(admin))
                .with(csrf()).param("quantidade", "1")).andExpect(status().isOk()));
        assertThat(semIngrediente).contains("Selecione o ingrediente.", "Ficha técnica");

        String formatoInvalido = html(mvc.perform(post("/produtos/" + id + "/ficha/itens").with(user(admin))
                .with(csrf()).param("idIngrediente", String.valueOf(ativo)).param("quantidade", "abc"))
                .andExpect(status().isOk()));
        assertThat(formatoInvalido).contains("Informe uma quantidade válida, por exemplo 150 ou 0,5.");

        String zero = html(mvc.perform(post("/produtos/" + id + "/ficha/itens").with(user(admin)).with(csrf())
                .param("idIngrediente", String.valueOf(ativo)).param("quantidade", "0")).andExpect(status().isOk()));
        assertThat(zero).contains(ProdutoFichaService.MENSAGEM_QUANTIDADE_ZERO);

        String ingredienteInativo = html(mvc.perform(post("/produtos/" + id + "/ficha/itens").with(user(admin))
                .with(csrf()).param("idIngrediente", String.valueOf(inativo)).param("quantidade", "1"))
                .andExpect(status().isOk()));
        assertThat(ingredienteInativo).contains(ProdutoFichaService.MENSAGEM_INGREDIENTE_INATIVO);
        assertThat(fichaServico.receita(id)).isEmpty();
    }

    @Test
    void deveRemoverItemDaFichaEAvisarQuandoNaoEstaNaReceita() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");
        colocarNaReceita(id, ingrediente, "2");

        mvc.perform(post("/produtos/" + id + "/ficha/itens/" + ingrediente + "/remover").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos/" + id + "/ficha"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_ITEM_REMOVIDO));
        assertThat(fichaServico.receita(id)).isEmpty();

        mvc.perform(post("/produtos/" + id + "/ficha/itens/" + ingrediente + "/remover").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos/" + id + "/ficha"))
                .andExpect(flash().attribute("erro", ProdutoFichaService.MENSAGEM_FORA_DA_RECEITA));
    }

    @Test
    void deveVoltarParaARaizAoAbrirFichaOuOpcoesDeProdutoInexistente() throws Exception {
        mvc.perform(get("/produtos/" + Integer.MAX_VALUE + "/ficha").with(user(admin)))
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("erro", ProdutoService.MENSAGEM_NAO_ENCONTRADO));
        mvc.perform(get("/produtos/" + Integer.MAX_VALUE + "/opcoes").with(user(admin)))
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("erro", ProdutoService.MENSAGEM_NAO_ENCONTRADO));
    }

    // ---------- opcoes ----------

    @Test
    void deveMostrarOpcoesVaziasEDepoisAsCadastradas() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");
        colocarNaReceita(id, ingrediente, "100");

        String vazia = html(mvc.perform(get("/produtos/" + id + "/opcoes").with(user(admin)))
                .andExpect(status().isOk()));
        assertThat(vazia).contains("Nenhuma opção cadastrada", "name=\"tipo\"", "name=\"precoAdicional\"",
                "Adicional (acrescenta um ingrediente)");

        criarOpcao(id, "ADICIONAL", "Extra" + sufixo, ingrediente, "30", "4,50");
        criarOpcao(id, "REMOVER", "Sem" + sufixo, ingrediente, null, null);

        String cheia = html(mvc.perform(get("/produtos/" + id + "/opcoes").with(user(admin)))
                .andExpect(status().isOk()));
        assertThat(linhaDaTabela(cheia, "Extra" + sufixo)).contains("Adicional", "30,000", "R$ 4,50", "Ativa",
                "Inativar");
        assertThat(linhaDaTabela(cheia, "Sem" + sufixo)).contains("Remover", "—", "Ativa");
        assertThat(cheia).doesNotContain("Nenhuma opção cadastrada");
    }

    @Test
    void deveCadastrarOpcaoERedirecionar() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");

        mvc.perform(post("/produtos/" + id + "/opcoes").with(user(admin)).with(csrf())
                        .param("tipo", "ADICIONAL").param("nome", "Extra" + sufixo)
                        .param("idIngrediente", String.valueOf(ingrediente))
                        .param("quantidade", "30").param("precoAdicional", "4,50"))
                .andExpect(redirectedUrl("/produtos/" + id + "/opcoes"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_OPCAO_CRIADA));

        assertThat(fichaServico.opcoes(id)).hasSize(1);
        assertThat(fichaServico.opcoes(id).get(0).precoAdicional()).isEqualByComparingTo("4.50");
    }

    @Test
    void deveMostrarErrosAoCadastrarOpcao() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");
        String url = "/produtos/" + id + "/opcoes";
        String idIngrediente = String.valueOf(ingrediente);

        String semCampos = html(mvc.perform(post(url).with(user(admin)).with(csrf()))
                .andExpect(status().isOk()));
        assertThat(semCampos).contains("Selecione o tipo da opção.", "Informe o nome da opção.",
                "Selecione o ingrediente.");

        String precoInvalido = html(mvc.perform(post(url).with(user(admin)).with(csrf()).param("tipo", "ADICIONAL")
                .param("nome", "Extra").param("idIngrediente", idIngrediente).param("quantidade", "1")
                .param("precoAdicional", "x")).andExpect(status().isOk()));
        assertThat(precoInvalido).contains("Informe um preço válido, por exemplo 2,50.");

        String semQuantidade = html(mvc.perform(post(url).with(user(admin)).with(csrf()).param("tipo", "ADICIONAL")
                .param("nome", "Extra").param("idIngrediente", idIngrediente)).andExpect(status().isOk()));
        assertThat(semQuantidade).contains(ProdutoFichaService.MENSAGEM_ADICIONAL_EXIGE_QUANTIDADE);

        String removerForaDaReceita = html(mvc.perform(post(url).with(user(admin)).with(csrf())
                .param("tipo", "REMOVER").param("nome", "Sem").param("idIngrediente", idIngrediente))
                .andExpect(status().isOk()));
        assertThat(removerForaDaReceita).contains(ProdutoFichaService.MENSAGEM_FORA_DA_RECEITA);
        assertThat(fichaServico.opcoes(id)).isEmpty();
    }

    @Test
    void deveInativarEReativarOpcaoEAvisarQuandoNaoExiste() throws Exception {
        Integer categoria = criarCategoria();
        Integer ingrediente = criarIngrediente("ing-web" + sufixo, true);
        Integer id = criarProduto("prod-web" + sufixo, categoria, "10,00");
        Integer idOpcao = criarOpcao(id, "ADICIONAL", "Extra" + sufixo, ingrediente, "30", "4");

        mvc.perform(post("/produtos/" + id + "/opcoes/" + idOpcao + "/inativar").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos/" + id + "/opcoes"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_OPCAO_INATIVADA));
        assertThat(fichaServico.opcoes(id).get(0).ativo()).isFalse();

        mvc.perform(post("/produtos/" + id + "/opcoes/" + idOpcao + "/ativar").with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/produtos/" + id + "/opcoes"))
                .andExpect(flash().attribute("ok", ProdutoController.OK_OPCAO_REATIVADA));
        assertThat(fichaServico.opcoes(id).get(0).ativo()).isTrue();

        mvc.perform(post("/produtos/" + id + "/opcoes/" + Integer.MAX_VALUE + "/inativar").with(user(admin))
                        .with(csrf()))
                .andExpect(redirectedUrl("/produtos/" + id + "/opcoes"))
                .andExpect(flash().attribute("erro", ProdutoFichaService.MENSAGEM_OPCAO_NAO_ENCONTRADA));
    }
}
