package br.com.snackflow.relatorio;

import java.math.BigDecimal;

/** Faturamento de uma forma de pagamento (DINHEIRO, CREDITO, DEBITO, PIX ou OUTRO) no periodo. */
public record VendaPorForma(String forma, int pedidos, BigDecimal faturamento) {
}
