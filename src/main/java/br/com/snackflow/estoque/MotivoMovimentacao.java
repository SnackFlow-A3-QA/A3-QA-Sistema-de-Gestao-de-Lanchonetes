package br.com.snackflow.estoque;

/**
 * Motivos que o modulo estoque registra (coluna movimentacoes_estoque.motivo). VENDA e CANCELAMENTO
 * pertencem a procedure do pedido e nunca sao gravados por aqui.
 */
public enum MotivoMovimentacao {
    COMPRA,
    PERDA,
    AJUSTE
}
