package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class NumerosBrTest {

    @Test
    void deveAceitarVirgulaComoSeparadorDecimal() {
        assertThat(NumerosBr.ler("12,5")).isEqualByComparingTo(new BigDecimal("12.5"));
    }

    @Test
    void deveAceitarPontoComoSeparadorDecimal() {
        assertThat(NumerosBr.ler("12.5")).isEqualByComparingTo(new BigDecimal("12.5"));
    }

    @Test
    void deveAceitarInteiroEApararEspacos() {
        assertThat(NumerosBr.ler("  50 ")).isEqualByComparingTo("50");
    }

    @Test
    void deveAceitarNegativoParaOServiceRecusar() {
        assertThat(NumerosBr.ler("-3")).isEqualByComparingTo("-3");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "abc", "1e3", "1.234,50", "1,2,3", "12,", ",5", "+5", "0x10", "123456789012345678901"})
    void deveDevolverNuloParaTextoQueNaoESimplesmenteUmNumero(String texto) {
        assertThat(NumerosBr.ler(texto)).isNull();
    }
}
