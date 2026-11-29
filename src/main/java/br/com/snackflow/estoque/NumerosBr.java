package br.com.snackflow.estoque;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Leitura de numeros digitados no formulario. Aceita virgula ou ponto como separador decimal
 * ("12,5" ou "12.5"), sem separador de milhar, sem notacao cientifica e com no maximo 20 caracteres.
 */
final class NumerosBr {

    private static final Pattern PADRAO = Pattern.compile("-?\\d+([.,]\\d+)?");
    private static final int TAMANHO_MAXIMO = 20;

    private NumerosBr() {
    }

    /** Devolve o numero, ou null se o texto estiver vazio ou nao for um numero simples. */
    static BigDecimal ler(String texto) {
        if (texto == null) {
            return null;
        }
        String limpo = texto.trim();
        if (limpo.isEmpty() || limpo.length() > TAMANHO_MAXIMO || !PADRAO.matcher(limpo).matches()) {
            return null;
        }
        return new BigDecimal(limpo.replace(',', '.'));
    }
}
