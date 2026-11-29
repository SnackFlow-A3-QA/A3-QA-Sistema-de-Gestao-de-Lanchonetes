package br.com.snackflow.relatorio;

import java.math.BigDecimal;

/**
 * Ingrediente ativo com saldo menor que o minimo e a quantidade sugerida para repor, na unidade base
 * (UN, G ou ML): maior valor entre 0 e (2 x minimo - saldo).
 */
public record ReposicaoSugerida(Integer idIngrediente, String nome, String unidade, BigDecimal saldo,
                                BigDecimal estoqueMinimo, BigDecimal sugestao) {
}
