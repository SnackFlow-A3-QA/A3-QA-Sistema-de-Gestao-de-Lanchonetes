package br.com.snackflow.relatorio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RelatorioVendasModelosTest {

    @ParameterizedTest
    @CsvSource({"DINHEIRO,Dinheiro", "CREDITO,Crédito", "DEBITO,Débito", "PIX,PIX", "OUTRO,Outro", "QUALQUER,Outro"})
    void deveDarNomeLegivelParaAFormaDePagamento(String forma, String rotulo) {
        assertThat(new VendaPorForma(forma, 1, BigDecimal.TEN).rotulo()).isEqualTo(rotulo);
    }

    @Test
    void deveFormatarOsDiasComoDiaMesAno() {
        VendaPorDia dia = new VendaPorDia(LocalDate.of(2026, 3, 5), 1, BigDecimal.TEN, 0, BigDecimal.ZERO);
        RelatorioVendas relatorio = new RelatorioVendas(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), 0,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO,
                List.of(), List.of(), List.of());

        assertThat(dia.diaFormatado()).isEqualTo("05/03/2026");
        assertThat(relatorio.inicioFormatado()).isEqualTo("01/03/2026");
        assertThat(relatorio.fimFormatado()).isEqualTo("31/03/2026");
    }

    @Test
    void deveSerVazioSoSemVendasENemCancelamentos() {
        assertThat(relatorio(0, 0).vazio()).isTrue();
        assertThat(relatorio(1, 0).vazio()).isFalse();
        assertThat(relatorio(0, 1).vazio()).isFalse();
    }

    private RelatorioVendas relatorio(int pedidos, int cancelados) {
        return new RelatorioVendas(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), pedidos, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, cancelados, BigDecimal.ZERO, List.of(),
                List.of(), List.of());
    }
}
