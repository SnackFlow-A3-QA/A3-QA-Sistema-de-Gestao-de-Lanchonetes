package br.com.snackflow.relatorio;

import java.math.BigDecimal;

/**
 * Totais do periodo lidos de pedidos. Contam como venda EM_PREPARO, PRONTO e ENTREGUE; os CANCELADOS
 * ficam em campos proprios e nunca entram no faturamento. Pedido ABERTO nao entra em nada.
 */
public record TotaisVendas(int pedidos, BigDecimal faturamento, int cancelados, BigDecimal valorCancelados) {
}
