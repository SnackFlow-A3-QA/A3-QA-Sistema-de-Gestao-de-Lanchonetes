package br.com.snackflow.relatorio;

import java.math.BigDecimal;

/** Faturamento de uma forma de pagamento (DINHEIRO, CREDITO, DEBITO, PIX ou OUTRO) no periodo. */
public record VendaPorForma(String forma, int pedidos, BigDecimal faturamento) {

    /** Nome para a tela: Dinheiro, Credito, Debito, PIX ou Outro (qualquer valor desconhecido vira Outro). */
    public String rotulo() {
        return switch (forma) {
            case "DINHEIRO" -> "Dinheiro";
            case "CREDITO" -> "Crédito";
            case "DEBITO" -> "Débito";
            case "PIX" -> "PIX";
            default -> "Outro";
        };
    }
}
