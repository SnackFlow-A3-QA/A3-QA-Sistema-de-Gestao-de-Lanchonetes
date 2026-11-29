package br.com.snackflow.estoque;

import java.math.BigDecimal;

/** Linha da tela de estoque: a view mais a situacao calculada pelo Service. */
public record LinhaEstoque(Integer id, String nome, Unidade unidade, BigDecimal saldo, BigDecimal estoqueMinimo,
                           BigDecimal custoAtual, BigDecimal valorEmEstoque, boolean ativo,
                           SituacaoEstoque situacao) {
}
