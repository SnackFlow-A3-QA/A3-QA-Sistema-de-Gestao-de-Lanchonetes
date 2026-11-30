package br.com.snackflow.produto;

/** Ingrediente lido da tabela ingredientes para montar a ficha tecnica (unidade base: UN, G ou ML). */
public record IngredienteFicha(Integer id, String nome, String unidade, boolean ativo) {
}
