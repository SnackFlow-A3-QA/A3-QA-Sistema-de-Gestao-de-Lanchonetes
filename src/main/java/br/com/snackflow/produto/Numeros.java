package br.com.snackflow.produto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Leitura e formatacao de numeros digitados na tela (preco, quantidade, margem). Aceita virgula ou
 * ponto como separador decimal, sem separador de milhar. Existe para o formulario nao depender da
 * conversao automatica de numeros do Spring, que nao aceita a virgula.
 */
final class Numeros {

    private static final Pattern NUMERO = Pattern.compile("-?\\d+([.,]\\d+)?");

    private Numeros() {
    }

    /** Vazio se o texto for nulo, em branco ou nao for um numero simples. */
    static Optional<BigDecimal> ler(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        String limpo = texto.trim();
        if (!NUMERO.matcher(limpo).matches()) {
            return Optional.empty();
        }
        return Optional.of(new BigDecimal(limpo.replace(',', '.')));
    }

    /** True se o valor tem no maximo {@code maximo} casas decimais significativas. */
    static boolean casasAte(BigDecimal valor, int maximo) {
        return valor.stripTrailingZeros().scale() <= maximo;
    }

    /** True se a parte inteira do valor tem no maximo {@code maximo} digitos. */
    static boolean digitosInteirosAte(BigDecimal valor, int maximo) {
        BigDecimal absoluto = valor.abs();
        return absoluto.precision() - absoluto.scale() <= maximo;
    }

    /** Texto para preencher o formulario: virgula decimal e o numero de casas pedido (25.9 vira 25,90). */
    static String formatar(BigDecimal valor, int casas) {
        return valor.setScale(casas, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
