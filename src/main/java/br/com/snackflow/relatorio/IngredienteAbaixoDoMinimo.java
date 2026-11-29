package br.com.snackflow.relatorio;

import java.math.BigDecimal;

/** Linha da view vw_estoque_ingredientes para ingrediente ativo com saldo menor que o minimo. */
record IngredienteAbaixoDoMinimo(Integer id, String nome, String unidade, BigDecimal saldo,
                                 BigDecimal estoqueMinimo) {
}
