package br.com.snackflow.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RelatorioVendasServiceTest {

    /** "Hoje" fixo nos testes: 29/11/2026. */
    private static final LocalDate HOJE = LocalDate.of(2026, 11, 29);

    @Mock
    private RelatorioVendasRepository repositorio;

    private RelatorioVendasService servico;

    @BeforeEach
    void criarServico() {
        Clock relogio = Clock.fixed(Instant.parse("2026-11-29T15:00:00Z"), ZoneId.of("UTC"));
        servico = new RelatorioVendasService(repositorio, relogio);
    }

    private void repositorioRetorna(TotaisVendas totais, String custo) {
        when(repositorio.totais(any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(totais);
        when(repositorio.custoDasVendas(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal(custo));
        when(repositorio.porDia(any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(List.of());
        when(repositorio.porFormaDePagamento(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(repositorio.ranking(any(LocalDateTime.class), any(LocalDateTime.class), any(Integer.class)))
                .thenReturn(List.of());
    }

    private TotaisVendas totais(int pedidos, String faturamento, int cancelados, String valorCancelados) {
        return new TotaisVendas(pedidos, new BigDecimal(faturamento), cancelados, new BigDecimal(valorCancelados));
    }

    // ---------- periodo ----------

    @Test
    void deveUsarOsUltimos30DiasQuandoNaoHaDatas() {
        repositorioRetorna(totais(0, "0.00", 0, "0.00"), "0");

        RelatorioVendas relatorio = servico.gerar(null, null);

        assertThat(relatorio.inicio()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(relatorio.fim()).isEqualTo(HOJE);
        verify(repositorio).totais(LocalDateTime.of(2026, 10, 31, 0, 0), LocalDateTime.of(2026, 11, 30, 0, 0));
    }

    @Test
    void deveContarOsDoisExtremosDoPeriodoPadraoComo30Dias() {
        repositorioRetorna(totais(0, "0.00", 0, "0.00"), "0");

        RelatorioVendas relatorio = servico.gerar(null, null);

        assertThat(relatorio.inicio().datesUntil(relatorio.fim().plusDays(1)).count()).isEqualTo(30);
    }

    @Test
    void deveAssumirHojeComoFimQuandoSoOInicioFoiInformado() {
        repositorioRetorna(totais(0, "0.00", 0, "0.00"), "0");

        RelatorioVendas relatorio = servico.gerar(LocalDate.of(2026, 11, 1), null);

        assertThat(relatorio.inicio()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(relatorio.fim()).isEqualTo(HOJE);
    }

    @Test
    void deveAssumir30DiasAntesDoFimQuandoSoOFimFoiInformado() {
        repositorioRetorna(totais(0, "0.00", 0, "0.00"), "0");

        RelatorioVendas relatorio = servico.gerar(null, LocalDate.of(2026, 11, 10));

        assertThat(relatorio.inicio()).isEqualTo(LocalDate.of(2026, 10, 12));
        assertThat(relatorio.fim()).isEqualTo(LocalDate.of(2026, 11, 10));
    }

    @Test
    void deveConsultarOFimInclusivoComoODiaSeguinteExclusivo() {
        repositorioRetorna(totais(0, "0.00", 0, "0.00"), "0");

        servico.gerar(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10));

        LocalDateTime de = LocalDateTime.of(2026, 11, 10, 0, 0);
        LocalDateTime ate = LocalDateTime.of(2026, 11, 11, 0, 0);
        verify(repositorio).totais(de, ate);
        verify(repositorio).custoDasVendas(de, ate);
        verify(repositorio).porDia(de, ate);
        verify(repositorio).porFormaDePagamento(de, ate);
        verify(repositorio).ranking(de, ate, RelatorioVendasService.TAMANHO_DO_RANKING);
    }

    @Test
    void deveAvancarOMesNoFimInclusivoDoUltimoDiaDoMes() {
        repositorioRetorna(totais(0, "0.00", 0, "0.00"), "0");

        servico.gerar(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

        verify(repositorio).totais(LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2027, 1, 1, 0, 0));
    }

    @Test
    void deveRejeitarPeriodoInvertidoSemConsultarOBanco() {
        assertThatThrownBy(() -> servico.gerar(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 9)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(RelatorioVendasService.MENSAGEM_PERIODO_INVERTIDO);

        verifyNoInteractions(repositorio);
    }

    @Test
    void deveRejeitarInicioNoFuturoQuandoOFimEOPadrao() {
        assertThatThrownBy(() -> servico.gerar(HOJE.plusDays(1), null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(RelatorioVendasService.MENSAGEM_PERIODO_INVERTIDO);

        verifyNoInteractions(repositorio);
    }

    // ---------- calculo ----------

    @Test
    void deveCalcularFaturamentoCustoLucroETicketMedio() {
        repositorioRetorna(totais(3, "45.00", 2, "25.00"), "20.0000000");

        RelatorioVendas relatorio = servico.gerar(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(relatorio.pedidos()).isEqualTo(3);
        assertThat(relatorio.faturamento()).isEqualByComparingTo("45.00");
        assertThat(relatorio.custo()).isEqualByComparingTo("20.00");
        assertThat(relatorio.lucro()).isEqualByComparingTo("25.00");
        assertThat(relatorio.ticketMedio()).isEqualByComparingTo("15.00");
        assertThat(relatorio.cancelados()).isEqualTo(2);
        assertThat(relatorio.valorCancelados()).isEqualByComparingTo("25.00");
        assertThat(relatorio.vazio()).isFalse();
    }

    @Test
    void deveArredondarOTicketMedioEOCustoEmDuasCasas() {
        repositorioRetorna(totais(3, "10.00", 0, "0.00"), "1.0050000");

        RelatorioVendas relatorio = servico.gerar(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(relatorio.ticketMedio()).isEqualByComparingTo("3.33");
        assertThat(relatorio.ticketMedio().scale()).isEqualTo(2);
        assertThat(relatorio.custo()).isEqualByComparingTo("1.01");
        assertThat(relatorio.lucro()).isEqualByComparingTo("8.99");
    }

    @Test
    void deveMostrarLucroNegativoQuandoOCustoPassaDoFaturamento() {
        repositorioRetorna(totais(1, "5.00", 0, "0.00"), "6.00");

        RelatorioVendas relatorio = servico.gerar(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(relatorio.lucro()).isEqualByComparingTo("-1.00");
    }

    @Test
    void deveEvitarDivisaoPorZeroSemPedidos() {
        repositorioRetorna(totais(0, "0.00", 0, "0.00"), "0");

        RelatorioVendas relatorio = servico.gerar(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(relatorio.ticketMedio()).isEqualByComparingTo("0.00");
        assertThat(relatorio.faturamento()).isEqualByComparingTo("0.00");
        assertThat(relatorio.lucro()).isEqualByComparingTo("0.00");
        assertThat(relatorio.vazio()).isTrue();
        assertThat(relatorio.porDia()).isEmpty();
        assertThat(relatorio.porForma()).isEmpty();
        assertThat(relatorio.ranking()).isEmpty();
    }

    @Test
    void naoDeveSerVazioQuandoSoHaCancelados() {
        repositorioRetorna(totais(0, "0.00", 1, "10.00"), "0");

        RelatorioVendas relatorio = servico.gerar(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(relatorio.vazio()).isFalse();
        assertThat(relatorio.ticketMedio()).isEqualByComparingTo("0.00");
        assertThat(relatorio.cancelados()).isEqualTo(1);
        assertThat(relatorio.valorCancelados()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveRepassarDiaFormaDePagamentoERanking() {
        VendaPorDia dia = new VendaPorDia(LocalDate.of(2026, 11, 10), 2, new BigDecimal("30.00"), 1,
                new BigDecimal("10.00"));
        VendaPorForma forma = new VendaPorForma("PIX", 2, new BigDecimal("35.00"));
        ProdutoVendido produto = new ProdutoVendido(1, "X-Burger", 3, new BigDecimal("30.00"));
        when(repositorio.totais(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(totais(2, "30.00", 1, "10.00"));
        when(repositorio.custoDasVendas(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal("12"));
        when(repositorio.porDia(any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(List.of(dia));
        when(repositorio.porFormaDePagamento(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(forma));
        when(repositorio.ranking(any(LocalDateTime.class), any(LocalDateTime.class), any(Integer.class)))
                .thenReturn(List.of(produto));

        RelatorioVendas relatorio = servico.gerar(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10));

        assertThat(relatorio.porDia()).containsExactly(dia);
        assertThat(relatorio.porForma()).containsExactly(forma);
        assertThat(relatorio.ranking()).containsExactly(produto);
    }
}
