package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ProdutoSimuladorServiceTest {

    private static final Integer PRODUTO = 7;

    @Mock
    private ProdutoRepository produtos;

    @Mock
    private ProdutoCustoRepository custos;

    @InjectMocks
    private ProdutoSimuladorService servico;

    private ProdutoLinha linha(String custo, String preco, int ingredientes) {
        return new ProdutoLinha(PRODUTO, "item", "Lanches", new BigDecimal(preco), true, new BigDecimal(custo),
                BigDecimal.ZERO, BigDecimal.ZERO, false, ingredientes);
    }

    private void produtoComCusto(String custo) {
        when(custos.buscar(PRODUTO)).thenReturn(Optional.of(linha(custo, "10.00", 2)));
    }

    // ---------- simular: sucesso ----------

    @ParameterizedTest
    @CsvSource({"6.00,40,10.00", "6.00,0,6.00", "6.00,50,12.00", "6.00,'35,5',9.30", "6.00,99.99,60000.00",
            "6.00,'0,01',6.00", "10.00,20,12.50"})
    void deveCalcularOPrecoPelaFormulaCustoSobreUmMenosMargem(String custo, String margem, String esperado) {
        produtoComCusto(custo);

        SimulacaoPreco simulacao = servico.simular(PRODUTO, margem);

        assertThat(simulacao.precoSugerido()).isEqualByComparingTo(esperado);
        assertThat(simulacao.precoSugerido().scale()).isEqualTo(2);
        assertThat(simulacao.custo()).isEqualByComparingTo(custo);
        assertThat(simulacao.precoAtual()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveInformarADiferencaParaOPrecoAtual() {
        produtoComCusto("6.00");

        SimulacaoPreco simulacao = servico.simular(PRODUTO, "50");

        assertThat(simulacao.margem()).isEqualByComparingTo("50");
        assertThat(simulacao.diferenca()).isEqualByComparingTo("2.00");
    }

    @Test
    void deveAceitarMargemComPontoEEspacos() {
        produtoComCusto("6.00");

        assertThat(servico.simular(PRODUTO, " 40.0 ").precoSugerido()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveNaoGravarNadaAoSimular() {
        produtoComCusto("6.00");

        servico.simular(PRODUTO, "40");

        verify(produtos, never()).saveAndFlush(any(Produto.class));
    }

    // ---------- simular: falhas ----------

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", delimiter = '|', value = {
            "NULL|" + ProdutoSimuladorService.MENSAGEM_MARGEM_OBRIGATORIA,
            "   |" + ProdutoSimuladorService.MENSAGEM_MARGEM_OBRIGATORIA,
            "abc|" + ProdutoSimuladorService.MENSAGEM_MARGEM_INVALIDA,
            "1.234,5|" + ProdutoSimuladorService.MENSAGEM_MARGEM_INVALIDA,
            "99,995|" + ProdutoSimuladorService.MENSAGEM_MARGEM_CASAS,
            "100|" + ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA,
            "99,99001|" + ProdutoSimuladorService.MENSAGEM_MARGEM_CASAS,
            "100,00|" + ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA,
            "150|" + ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA,
            "-1|" + ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA,
            "-0,01|" + ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA})
    void deveRejeitarMargemInvalida(String margem, String mensagem) {
        produtoComCusto("6.00");

        assertThatThrownBy(() -> servico.simular(PRODUTO, margem))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(mensagem);
    }

    @Test
    void deveRejeitarProdutoInexistente() {
        when(custos.buscar(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.simular(99, "40"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);
    }

    @Test
    void deveRejeitarProdutoSemReceita() {
        when(custos.buscar(PRODUTO)).thenReturn(Optional.of(linha("0.00", "10.00", 0)));

        assertThatThrownBy(() -> servico.simular(PRODUTO, "40"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_SEM_RECEITA);
    }

    @Test
    void deveRejeitarPrecoCalculadoAcimaDoLimiteDoBanco() {
        produtoComCusto("20000.00");

        assertThatThrownBy(() -> servico.simular(PRODUTO, "99,99"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_PRECO_ACIMA_DO_LIMITE);
    }

    // ---------- aplicar ----------

    @Test
    void deveAplicarOPrecoSugeridoSoQuandoMandado() {
        produtoComCusto("6.00");
        Produto existente = new Produto("item", "descricao", 1, new BigDecimal("10.00"));
        ReflectionTestUtils.setField(existente, "id", PRODUTO);
        when(produtos.findById(PRODUTO)).thenReturn(Optional.of(existente));
        when(produtos.saveAndFlush(any(Produto.class))).thenAnswer(chamada -> chamada.getArgument(0));

        BigDecimal novoPreco = servico.aplicar(PRODUTO, "50");

        assertThat(novoPreco).isEqualByComparingTo("12.00");
        assertThat(existente.getPreco()).isEqualByComparingTo("12.00");
        assertThat(existente.getNome()).isEqualTo("item");
        assertThat(existente.getDescricao()).isEqualTo("descricao");
        assertThat(existente.getIdCategoria()).isEqualTo(1);
        verify(produtos).saveAndFlush(existente);
    }

    @Test
    void deveRecusarAplicarComMargemInvalidaSemGravar() {
        produtoComCusto("6.00");

        assertThatThrownBy(() -> servico.aplicar(PRODUTO, "100"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_MARGEM_FAIXA);

        verify(produtos, never()).saveAndFlush(any(Produto.class));
    }

    @Test
    void deveRecusarAplicarEmProdutoSemReceita() {
        when(custos.buscar(PRODUTO)).thenReturn(Optional.of(linha("0.00", "10.00", 0)));

        assertThatThrownBy(() -> servico.aplicar(PRODUTO, "40"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoSimuladorService.MENSAGEM_SEM_RECEITA);

        verify(produtos, never()).saveAndFlush(any(Produto.class));
    }

    @Test
    void deveRecusarAplicarQuandoOProdutoSumiuDoCadastro() {
        produtoComCusto("6.00");
        when(produtos.findById(PRODUTO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.aplicar(PRODUTO, "40"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);

        verify(produtos, never()).saveAndFlush(any(Produto.class));
    }
}
