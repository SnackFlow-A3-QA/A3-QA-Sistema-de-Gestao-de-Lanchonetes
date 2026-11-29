package br.com.snackflow.produto;

import java.math.BigDecimal;

/**
 * Opcao do produto (tabela produto_opcoes). ADICIONAL tem quantidade e pode ter preco; REMOVER nao
 * tem quantidade nem preco (quantidade nula e preco zero). A opcao nao e excluida: itens de pedido
 * antigos apontam para ela, entao ela e inativada.
 */
public record OpcaoProduto(Integer id, String tipo, String nome, Integer idIngrediente, String ingrediente,
                           BigDecimal quantidade, BigDecimal precoAdicional, boolean ativo) {

    public static final String TIPO_ADICIONAL = "ADICIONAL";
    public static final String TIPO_REMOVER = "REMOVER";
}
