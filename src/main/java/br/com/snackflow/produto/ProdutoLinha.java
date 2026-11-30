package br.com.snackflow.produto;

import java.math.BigDecimal;

/**
 * Linha da listagem: dados do produto e custo e margem vindos de vw_produtos_custo.
 * {@code margemPercentual} e nulo quando o preco e zero. {@code ingredientes} e a quantidade de itens da ficha tecnica.
 */
public record ProdutoLinha(Integer id, String nome, String categoria, BigDecimal preco, boolean ativo,
                           BigDecimal custo, BigDecimal margemValor, BigDecimal margemPercentual,
                           boolean abaixoDoCusto, int ingredientes) {

    /** Sem ficha tecnica o trigger de itens recusa a venda ("Produto sem receita nao pode ser vendido"). */
    public boolean semReceita() {
        return ingredientes == 0;
    }

    /** Pode ser vendido: ativo e com pelo menos um ingrediente na receita. */
    public boolean vendavel() {
        return ativo && !semReceita();
    }
}
