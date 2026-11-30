package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.common.RegraNegocioException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ficha tecnica e opcoes com o MySQL real (Testcontainers): CHECK ck_opcoes_regra, indice uk_opcoes,
 * chaves estrangeiras e reflexo da receita no custo da view. Cada teste cria os proprios dados com
 * nomes unicos e e desfeito ao final (@Transactional); nao usa a procedure nem os dados de exemplo.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProdutoFichaIntegracaoTest {

    @Autowired
    private ProdutoService produtoServico;

    @Autowired
    private ProdutoFichaService servico;

    @Autowired
    private ProdutoRepository produtos;

    @Autowired
    private ProdutoFichaRepository ficha;

    @Autowired
    private JdbcTemplate jdbc;

    private String sufixo() {
        return "-" + System.nanoTime();
    }

    private Integer criarProduto(String sufixo) {
        jdbc.update("INSERT INTO categorias (nome) VALUES (?)", "cat-it" + sufixo);
        Integer categoria = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
        ProdutoForm form = new ProdutoForm();
        form.setNome("prod-it" + sufixo);
        form.setIdCategoria(categoria);
        form.setPreco("20,00");
        return produtoServico.cadastrar(form);
    }

    private Integer criarIngrediente(String nome, boolean ativo) {
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, saldo_atual, custo_atual, ativo) "
                + "VALUES (?, 'G', 0, 1000, 2.0000, ?)", nome, ativo);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    private FichaForm fichaForm(Integer idIngrediente, String quantidade) {
        FichaForm form = new FichaForm();
        form.setIdIngrediente(idIngrediente);
        form.setQuantidade(quantidade);
        return form;
    }

    private OpcaoForm opcaoForm(String tipo, String nome, Integer idIngrediente, String quantidade, String preco) {
        OpcaoForm form = new OpcaoForm();
        form.setTipo(tipo);
        form.setNome(nome);
        form.setIdIngrediente(idIngrediente);
        form.setQuantidade(quantidade);
        form.setPrecoAdicional(preco);
        return form;
    }

    private ProdutoLinha linhaDe(Integer idProduto) {
        return produtoServico.listar().stream().filter(l -> l.id().equals(idProduto)).findFirst().orElseThrow();
    }

    private OpcaoProduto opcaoDe(Integer idProduto, String tipo, Integer idIngrediente) {
        return servico.opcoes(idProduto).stream()
                .filter(o -> o.tipo().equals(tipo) && o.idIngrediente().equals(idIngrediente))
                .findFirst().orElseThrow();
    }

    // ---------- ficha tecnica ----------

    @Test
    void deveMontarAReceitaEAtualizarACustoNaView() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);

        assertThat(linhaDe(produto).semReceita()).isTrue();

        servico.salvarItem(produto, fichaForm(ingrediente, "3"));
        assertThat(servico.receita(produto)).hasSize(1);
        assertThat(servico.receita(produto).get(0).quantidade()).isEqualByComparingTo("3.000");
        assertThat(linhaDe(produto).semReceita()).isFalse();
        assertThat(linhaDe(produto).custo()).isEqualByComparingTo("6.00");

        servico.salvarItem(produto, fichaForm(ingrediente, "1,5"));
        assertThat(servico.receita(produto)).hasSize(1);
        assertThat(linhaDe(produto).custo()).isEqualByComparingTo("3.00");
    }

    @Test
    void deveRecusarIngredienteInativoNaFichaSemGravar() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer inativo = criarIngrediente("ing-it" + sufixo, false);

        assertThatThrownBy(() -> servico.salvarItem(produto, fichaForm(inativo, "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_INGREDIENTE_INATIVO);
        assertThat(servico.receita(produto)).isEmpty();
    }

    @Test
    void deveListarNaSelecaoSoIngredientesAtivos() {
        String sufixo = sufixo();
        Integer ativo = criarIngrediente("ing-ativo" + sufixo, true);
        Integer inativo = criarIngrediente("ing-inativo" + sufixo, false);

        assertThat(servico.ingredientesParaSelecao()).containsEntry(ativo, "ing-ativo" + sufixo + " (G)")
                .doesNotContainKey(inativo);
    }

    @Test
    void deveRemoverIngredienteDaReceitaEVoltarASemReceita() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);
        servico.salvarItem(produto, fichaForm(ingrediente, "2"));

        servico.removerItem(produto, ingrediente);

        assertThat(servico.receita(produto)).isEmpty();
        assertThat(linhaDe(produto).semReceita()).isTrue();
        assertThatThrownBy(() -> servico.removerItem(produto, ingrediente))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_FORA_DA_RECEITA);
    }

    @Test
    void deveRecusarQuantidadeZeroSemTocarNoBanco() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);

        assertThatThrownBy(() -> servico.salvarItem(produto, fichaForm(ingrediente, "0")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_QUANTIDADE_ZERO);
        assertThat(servico.receita(produto)).isEmpty();
    }

    // ---------- opcoes ----------

    @Test
    void deveGravarAdicionalERemoverComOsValoresQueOBancoExige() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);
        servico.salvarItem(produto, fichaForm(ingrediente, "100"));

        servico.adicionarOpcao(produto, opcaoForm("ADICIONAL", "Extra", ingrediente, "30", "4,50"));
        servico.adicionarOpcao(produto, opcaoForm("REMOVER", "Sem", ingrediente, null, null));

        OpcaoProduto adicional = opcaoDe(produto, "ADICIONAL", ingrediente);
        assertThat(adicional.nome()).isEqualTo("Extra");
        assertThat(adicional.quantidade()).isEqualByComparingTo("30.000");
        assertThat(adicional.precoAdicional()).isEqualByComparingTo("4.50");
        assertThat(adicional.ativo()).isTrue();
        OpcaoProduto remover = opcaoDe(produto, "REMOVER", ingrediente);
        assertThat(remover.quantidade()).isNull();
        assertThat(remover.precoAdicional()).isEqualByComparingTo("0.00");
        assertThat(remover.ingrediente()).isEqualTo("ing-it" + sufixo);
    }

    @Test
    void deveRecusarRemoverDeIngredienteForaDaReceita() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);

        assertThatThrownBy(() -> servico.adicionarOpcao(produto, opcaoForm("REMOVER", "Sem", ingrediente, null, null)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_FORA_DA_RECEITA);
        assertThat(servico.opcoes(produto)).isEmpty();
    }

    @Test
    void deveRecusarAdicionalSemQuantidade() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);

        assertThatThrownBy(() -> servico.adicionarOpcao(produto, opcaoForm("ADICIONAL", "Extra", ingrediente, "", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_ADICIONAL_EXIGE_QUANTIDADE);
    }

    @Test
    void deveRecusarOpcaoRepetidaMesmoInativa() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);
        servico.adicionarOpcao(produto, opcaoForm("ADICIONAL", "Extra", ingrediente, "30", "4"));
        Integer idOpcao = opcaoDe(produto, "ADICIONAL", ingrediente).id();
        servico.alterarSituacaoOpcao(produto, idOpcao, false);

        assertThatThrownBy(() -> servico.adicionarOpcao(produto,
                opcaoForm("ADICIONAL", "Outro nome", ingrediente, "10", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_OPCAO_DUPLICADA);
    }

    @Test
    void deveConverterCorridaDoIndiceUkOpcoesEmRegraDeNegocio() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);
        servico.adicionarOpcao(produto, opcaoForm("ADICIONAL", "Extra", ingrediente, "30", "4"));
        // simula a corrida: a verificacao previa nao enxerga a opcao, quem barra e o indice do banco
        ProdutoFichaRepository semVerificacao = mock(ProdutoFichaRepository.class, delegatesTo(ficha));
        doReturn(false).when(semVerificacao).opcaoExiste(any(), any(), any());
        ProdutoFichaService comCorrida = new ProdutoFichaService(produtos, semVerificacao);

        assertThatThrownBy(() -> comCorrida.adicionarOpcao(produto,
                opcaoForm("ADICIONAL", "Extra de novo", ingrediente, "10", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_OPCAO_DUPLICADA)
                .hasCauseInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void deveInativarEReativarOpcaoSemPerdelaEAceitarRepetirOEstado() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);
        servico.adicionarOpcao(produto, opcaoForm("ADICIONAL", "Extra", ingrediente, "30", "4"));
        Integer idOpcao = opcaoDe(produto, "ADICIONAL", ingrediente).id();

        servico.alterarSituacaoOpcao(produto, idOpcao, false);
        servico.alterarSituacaoOpcao(produto, idOpcao, false);
        assertThat(opcaoDe(produto, "ADICIONAL", ingrediente).ativo()).isFalse();

        servico.alterarSituacaoOpcao(produto, idOpcao, true);
        assertThat(opcaoDe(produto, "ADICIONAL", ingrediente).ativo()).isTrue();
    }

    @Test
    void deveRecusarMudarSituacaoDeOpcaoDeOutroProduto() {
        String sufixo = sufixo();
        Integer produtoA = criarProduto("-a" + sufixo);
        Integer produtoB = criarProduto("-b" + sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);
        servico.adicionarOpcao(produtoA, opcaoForm("ADICIONAL", "Extra", ingrediente, "30", "4"));
        Integer idOpcao = opcaoDe(produtoA, "ADICIONAL", ingrediente).id();

        assertThatThrownBy(() -> servico.alterarSituacaoOpcao(produtoB, idOpcao, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_OPCAO_NAO_ENCONTRADA);
        assertThat(opcaoDe(produtoA, "ADICIONAL", ingrediente).ativo()).isTrue();
    }

    // ---------- REMOVER depende da receita ----------

    @Test
    void deveProtegerAReceitaEnquantoHouverRemoverAtivaEBloquearReativacaoSemIngrediente() {
        String sufixo = sufixo();
        Integer produto = criarProduto(sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, true);
        servico.salvarItem(produto, fichaForm(ingrediente, "50"));
        servico.adicionarOpcao(produto, opcaoForm("REMOVER", "Sem", ingrediente, null, null));
        Integer idOpcao = opcaoDe(produto, "REMOVER", ingrediente).id();

        assertThatThrownBy(() -> servico.removerItem(produto, ingrediente))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_REMOVER_ATIVA);
        assertThat(servico.receita(produto)).hasSize(1);

        servico.alterarSituacaoOpcao(produto, idOpcao, false);
        servico.removerItem(produto, ingrediente);
        assertThat(servico.receita(produto)).isEmpty();

        assertThatThrownBy(() -> servico.alterarSituacaoOpcao(produto, idOpcao, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_REATIVAR_REMOVER);
        List<OpcaoProduto> opcoes = servico.opcoes(produto);
        assertThat(opcoes).hasSize(1);
        assertThat(opcoes.get(0).ativo()).isFalse();
    }

    @Test
    void deveRecusarFichaEOpcoesDeProdutoInexistente() {
        assertThatThrownBy(() -> servico.receita(Integer.MAX_VALUE))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
        assertThatThrownBy(() -> servico.opcoes(Integer.MAX_VALUE))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
    }
}
