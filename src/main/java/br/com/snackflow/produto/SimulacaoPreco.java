package br.com.snackflow.produto;

import java.math.BigDecimal;

/**
 * Resultado do simulador: com o custo da receita e a margem desejada (em %), o preco que a gera.
 * Nada e gravado ao simular; o preco so muda quando o usuario manda aplicar.
 */
public record SimulacaoPreco(BigDecimal custo, BigDecimal precoAtual, BigDecimal margem, BigDecimal precoSugerido) {

    /** Quanto o preco sugerido difere do atual (negativo se o sugerido for menor). */
    public BigDecimal diferenca() {
        return precoSugerido.subtract(precoAtual);
    }
}
