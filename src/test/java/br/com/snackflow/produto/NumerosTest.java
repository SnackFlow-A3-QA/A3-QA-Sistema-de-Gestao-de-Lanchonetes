package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NumerosTest {

    @ParameterizedTest
    @ValueSource(strings = {"25,90", "25.90", " 25,90 ", "25", "-3,5", "0"})
    void deveLerNumeroComVirgulaOuPonto(String texto) {
        assertThat(Numeros.ler(texto)).isPresent();
    }

    @Test
    void deveConverterVirgulaEmPontoDecimal() {
        assertThat(Numeros.ler("25,9")).contains(new BigDecimal("25.9"));
        assertThat(Numeros.ler("-3,5")).contains(new BigDecimal("-3.5"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "abc", "1.234,56", "1,2,3", "12a", ",5", "5,", "R$ 5"})
    void deveRecusarTextoQueNaoEUmNumeroSimples(String texto) {
        assertThat(Numeros.ler(texto)).isEmpty();
    }

    @Test
    void deveRecusarNulo() {
        assertThat(Numeros.ler(null)).isEmpty();
    }

    @Test
    void deveContarCasasDecimaisSignificativas() {
        assertThat(Numeros.casasAte(new BigDecimal("10.50"), 2)).isTrue();
        assertThat(Numeros.casasAte(new BigDecimal("10.500"), 2)).isTrue();
        assertThat(Numeros.casasAte(new BigDecimal("100"), 2)).isTrue();
        assertThat(Numeros.casasAte(new BigDecimal("10.505"), 2)).isFalse();
    }

    @Test
    void deveContarDigitosDaParteInteira() {
        assertThat(Numeros.digitosInteirosAte(new BigDecimal("12345678.99"), 8)).isTrue();
        assertThat(Numeros.digitosInteirosAte(new BigDecimal("0.50"), 8)).isTrue();
        assertThat(Numeros.digitosInteirosAte(new BigDecimal("123456789"), 8)).isFalse();
        assertThat(Numeros.digitosInteirosAte(new BigDecimal("-123456789"), 8)).isFalse();
    }

    @Test
    void deveFormatarComVirgulaENumeroDeCasas() {
        assertThat(Numeros.formatar(new BigDecimal("25.9"), 2)).isEqualTo("25,90");
        assertThat(Numeros.formatar(new BigDecimal("3"), 3)).isEqualTo("3,000");
        assertThat(Numeros.formatar(new BigDecimal("0.005"), 2)).isEqualTo("0,01");
    }
}
