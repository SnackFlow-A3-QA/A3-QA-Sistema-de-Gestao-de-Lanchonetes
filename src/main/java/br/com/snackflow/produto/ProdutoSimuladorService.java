package br.com.snackflow.produto;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Simulador de preco (ADMIN): preco = custo / (1 - margem), em BigDecimal, com margem de 0 a 99,99%.
 * O custo vem da view vw_produtos_custo. Simular nunca altera o preco; so {@link #aplicar} grava, e
 * recalcula com o custo do momento, para o preco gravado nunca ficar defasado em relacao a receita.
 */
@Service
class ProdutoSimuladorService {

    static final String MENSAGEM_MARGEM_OBRIGATORIA = "Informe a margem desejada.";
    static final String MENSAGEM_MARGEM_INVALIDA = "Informe uma margem válida, por exemplo 40 ou 35,5.";
    static final String MENSAGEM_MARGEM_CASAS = "A margem deve ter no máximo duas casas decimais.";
    static final String MENSAGEM_MARGEM_FAIXA = "A margem deve estar entre 0% e 99,99%.";
    static final String MENSAGEM_SEM_RECEITA =
            "Este produto não tem receita. Monte a ficha técnica antes de simular o preço.";
    static final String MENSAGEM_PRECO_ACIMA_DO_LIMITE =
            "O preço calculado passa do limite permitido. Use uma margem menor.";

    private static final BigDecimal MARGEM_MAXIMA = new BigDecimal("99.99");
    private static final BigDecimal CEM = new BigDecimal("100");
    private static final int CASAS_DA_MARGEM = 2;
    private static final int CASAS_DO_PRECO = 2;
    private static final int DIGITOS_INTEIROS_DO_PRECO = 8;

    private final ProdutoRepository produtos;
    private final ProdutoCustoRepository custos;

    ProdutoSimuladorService(ProdutoRepository produtos, ProdutoCustoRepository custos) {
        this.produtos = produtos;
        this.custos = custos;
    }

    /** Calcula o preco para a margem informada, sem gravar nada. */
    SimulacaoPreco simular(Integer idProduto, String margemInformada) {
        ProdutoLinha produto = custos.buscar(idProduto)
                .orElseThrow(() -> new RegraNegocioException(ProdutoService.MENSAGEM_NAO_ENCONTRADO));
        if (produto.semReceita()) {
            throw new RegraNegocioException(MENSAGEM_SEM_RECEITA);
        }
        BigDecimal margem = margemValida(margemInformada);
        BigDecimal divisor = BigDecimal.ONE.subtract(margem.divide(CEM));
        BigDecimal sugerido = produto.custo().divide(divisor, CASAS_DO_PRECO, RoundingMode.HALF_UP);
        if (!Numeros.digitosInteirosAte(sugerido, DIGITOS_INTEIROS_DO_PRECO)) {
            throw new RegraNegocioException(MENSAGEM_PRECO_ACIMA_DO_LIMITE);
        }
        return new SimulacaoPreco(produto.custo(), produto.preco(), margem, sugerido);
    }

    /** Acao explicita do usuario: recalcula e grava o preco sugerido. Devolve o novo preco. */
    BigDecimal aplicar(Integer idProduto, String margemInformada) {
        SimulacaoPreco simulacao = simular(idProduto, margemInformada);
        Produto produto = produtos.findById(idProduto)
                .orElseThrow(() -> new RegraNegocioException(ProdutoService.MENSAGEM_NAO_ENCONTRADO));
        produto.atualizarDados(produto.getNome(), produto.getDescricao(), produto.getIdCategoria(),
                simulacao.precoSugerido());
        produtos.saveAndFlush(produto);
        return simulacao.precoSugerido();
    }

    private static BigDecimal margemValida(String informada) {
        if (informada == null || informada.isBlank()) {
            throw new RegraNegocioException(MENSAGEM_MARGEM_OBRIGATORIA);
        }
        BigDecimal margem = Numeros.ler(informada)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_MARGEM_INVALIDA));
        if (!Numeros.casasAte(margem, CASAS_DA_MARGEM)) {
            throw new RegraNegocioException(MENSAGEM_MARGEM_CASAS);
        }
        if (margem.signum() < 0 || margem.compareTo(MARGEM_MAXIMA) > 0) {
            throw new RegraNegocioException(MENSAGEM_MARGEM_FAIXA);
        }
        return margem;
    }
}
