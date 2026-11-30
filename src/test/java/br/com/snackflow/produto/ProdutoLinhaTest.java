package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ProdutoLinhaTest {

    private ProdutoLinha linha(boolean ativo, int ingredientes) {
        return new ProdutoLinha(1, "item", "Lanches", new BigDecimal("10.00"), ativo, new BigDecimal("4.00"),
                new BigDecimal("6.00"), new BigDecimal("60.0"), false, ingredientes);
    }

    @Test
    void deveSinalizarProdutoSemReceita() {
        assertThat(linha(true, 0).semReceita()).isTrue();
        assertThat(linha(true, 2).semReceita()).isFalse();
    }

    @Test
    void deveSerVendavelSoQuandoAtivoEComReceita() {
        assertThat(linha(true, 2).vendavel()).isTrue();
        assertThat(linha(false, 2).vendavel()).isFalse();
        assertThat(linha(true, 0).vendavel()).isFalse();
        assertThat(linha(false, 0).vendavel()).isFalse();
    }
}
