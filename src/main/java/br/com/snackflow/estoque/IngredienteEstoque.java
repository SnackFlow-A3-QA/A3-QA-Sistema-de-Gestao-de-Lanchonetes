package br.com.snackflow.estoque;

import java.math.BigDecimal;

/** Linha de vw_estoque_ingredientes (somente leitura). */
public record IngredienteEstoque(Integer id, String nome, Unidade unidade, BigDecimal saldo,
                                 BigDecimal estoqueMinimo, BigDecimal custoAtual, BigDecimal valorEmEstoque,
                                 boolean ativo) {
}
