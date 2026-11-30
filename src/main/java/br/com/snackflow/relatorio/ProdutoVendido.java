package br.com.snackflow.relatorio;

import java.math.BigDecimal;

/** Linha do ranking de produtos mais vendidos: unidades e valor (preco mais adicionais) no periodo. */
public record ProdutoVendido(Integer idProduto, String nome, long unidades, BigDecimal valor) {
}
