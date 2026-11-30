package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.common.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Simulador de preco com o MySQL real: custo vindo da view vw_produtos_custo, o preco so muda quando
 * o usuario manda aplicar, e a margem da view bate com a margem pedida. Cada teste cria os proprios
 * dados com nomes unicos e e desfeito ao final (@Transactional); nao usa a procedure nem os dados de exemplo.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProdutoSimuladorIntegracaoTest {

    @Autowired
    private ProdutoSimuladorService simulador;

    @Autowired
    private ProdutoService produtoServico;

    @Autowired
    private ProdutoFichaService fichaServico;

    @Autowired
    private JdbcTemplate jdbc;

    private String sufixo;
    private Integer categoria;
    private Integer ingrediente;

    @BeforeEach
    void prepararCategoriaEIngrediente() {
        sufixo = "-" + System.nanoTime();
        jdbc.update("INSERT INTO categorias (nome) VALUES (?)", "cat-sim" + sufixo);
        categoria = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, saldo_atual, custo_atual) "
                + "VALUES (?, 'G', 0, 1000, 2.0000)", "ing-sim" + sufixo);
        ingrediente = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    private Integer criarProduto(String preco, String quantidadeNaReceita) {
        ProdutoForm form = new ProdutoForm();
        form.setNome("prod-sim" + sufixo);
        form.setDescricao("descricao de teste");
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

    @Test
    void deveSimularSemAlterarOPrecoDoProduto() {
        Integer id = criarProduto("8,00", "3");

        SimulacaoPreco simulacao = simulador.simular(id, "40");

        assertThat(simulacao.custo()).isEqualByComparingTo("6.00");
        assertThat(simulacao.precoAtual()).isEqualByComparingTo("8.00");
        assertThat(simulacao.precoSugerido()).isEqualByComparingTo("10.00");
        assertThat(simulacao.diferenca()).isEqualByComparingTo("2.00");
        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("8.00");
    }

    @Test
    void deveAplicarOPrecoEAMargemDaViewBateComAPedida() {
        Integer id = criarProduto("8,00", "3");

        assertThat(simulador.aplicar(id, "50")).isEqualByComparingTo("12.00");

        ProdutoLinha linha = produtoServico.detalhe(id);
        assertThat(linha.preco()).isEqualByComparingTo("12.00");
        assertThat(linha.custo()).isEqualByComparingTo("6.00");
        assertThat(linha.margemValor()).isEqualByComparingTo("6.00");
        assertThat(linha.margemPercentual()).isEqualByComparingTo("50.0");
        assertThat(linha.abaixoDoCusto()).isFalse();
        assertThat(linha.nome()).isEqualTo("prod-sim" + sufixo);
        assertThat(linha.categoria()).isEqualTo("cat-sim" + sufixo);
    }

    @Test
    void deveRecalcularComOCustoDoMomentoAoAplicar() {
        Integer id = criarProduto("8,00", "3");
        FichaForm menor = new FichaForm();
        menor.setIdIngrediente(ingrediente);
        menor.setQuantidade("1,5");
        fichaServico.salvarItem(id, menor);

        assertThat(simulador.aplicar(id, "50")).isEqualByComparingTo("6.00");

        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("6.00");
    }

    @Test
    void deveAceitarAsMargensDosLimites() {
        Integer id = criarProduto("8,00", "3");

        assertThat(simulador.simular(id, "0").precoSugerido()).isEqualByComparingTo("6.00");
        assertThat(simulador.aplicar(id, "99,99")).isEqualByComparingTo("60000.00");
        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("60000.00");
    }

    @Test
    void deveRecusarMargemForaDaFaixaSemMudarOPreco() {
        Integer id = criarProduto("8,00", "3");

        assertThatThrownBy(() -> simulador.aplicar(id, "100"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA);
        assertThatThrownBy(() -> simulador.aplicar(id, "-5"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA);
        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("8.00");
    }

    @Test
    void deveRecusarSimularProdutoSemReceita() {
        Integer id = criarProduto("8,00", null);

        assertThatThrownBy(() -> simulador.simular(id, "40"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_SEM_RECEITA);
        assertThatThrownBy(() -> simulador.aplicar(id, "40"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_SEM_RECEITA);
        assertThat(produtoServico.detalhe(id).preco()).isEqualByComparingTo("8.00");
    }

    @Test
    void deveRecusarProdutoInexistente() {
        assertThatThrownBy(() -> simulador.simular(Integer.MAX_VALUE, "40"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);
    }

}
