package br.com.snackflow.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.springframework.dao.DataRetrievalFailureException;

@ExtendWith(MockitoExtension.class)
class RelatorioEstoqueServiceTest {

    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-11-29T15:00:00Z"), ZoneId.of("UTC"));

    @Mock
    private RelatorioEstoqueRepository repositorio;

    private RelatorioEstoqueService servico;

    @BeforeEach
    void preparar() {
        servico = new RelatorioEstoqueService(repositorio, RELOGIO);
    }

    private IngredienteAbaixoDoMinimo baixo(Integer id, String saldo, String minimo) {
        return new IngredienteAbaixoDoMinimo(id, "Item " + id, "G", new BigDecimal(saldo), new BigDecimal(minimo));
    }

    private PerdaAjuste movimento(Integer id, String tipo, String motivo, String quantidade, String custo) {
        return new PerdaAjuste(id, LocalDateTime.of(2026, 11, 20, 10, 0), "Item " + id, "G", tipo, motivo,
                new BigDecimal(quantidade), custo == null ? null : new BigDecimal(custo), "Justificativa " + id,
                "Responsavel");
    }

    // --------------------------------------------------------------- reposicao

    @Test
    void deveSugerirDuasVezesOMinimoMenosOSaldo() {
        when(repositorio.listarAbaixoDoMinimo()).thenReturn(List.of(
                baixo(1, "0.000", "10.000"),
                baixo(2, "4.000", "10.000"),
                baixo(3, "100.250", "500.500")));

        List<ReposicaoSugerida> sugestoes = servico.sugerirReposicao();

        assertThat(sugestoes).extracting(ReposicaoSugerida::sugestao)
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("20"), new BigDecimal("16"), new BigDecimal("900.750"));
        assertThat(sugestoes.get(0).idIngrediente()).isEqualTo(1);
        assertThat(sugestoes.get(0).nome()).isEqualTo("Item 1");
        assertThat(sugestoes.get(0).unidade()).isEqualTo("G");
        assertThat(sugestoes.get(0).saldo()).isEqualByComparingTo("0");
        assertThat(sugestoes.get(0).estoqueMinimo()).isEqualByComparingTo("10");
    }

    @Test
    void naoDeveSugerirQuantidadeNegativa() {
        when(repositorio.listarAbaixoDoMinimo()).thenReturn(List.of(baixo(1, "30", "10")));

        assertThat(servico.sugerirReposicao()).singleElement()
                .satisfies(s -> assertThat(s.sugestao()).isEqualByComparingTo("0"));
    }

    @Test
    void deveDevolverListaVaziaQuandoNenhumIngredienteEstaAbaixoDoMinimo() {
        when(repositorio.listarAbaixoDoMinimo()).thenReturn(List.of());

        assertThat(servico.sugerirReposicao()).isEmpty();
    }

    @Test
    void devePropagarFalhaDoBancoNaReposicao() {
        when(repositorio.listarAbaixoDoMinimo()).thenThrow(new DataRetrievalFailureException("falha"));

        assertThatThrownBy(() -> servico.sugerirReposicao()).isInstanceOf(DataRetrievalFailureException.class);
    }

    // ----------------------------------------------------------------- periodo

    @Test
    void deveUsarOsUltimosTrintaDiasQuandoNaoHaDatas() {
        when(repositorio.buscarPerdasEAjustes(LocalDateTime.of(2026, 10, 31, 0, 0),
                LocalDateTime.of(2026, 11, 30, 0, 0))).thenReturn(List.of());

        RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(null, null);

        assertThat(relatorio.inicio()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(relatorio.fim()).isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(relatorio.perdas()).isEmpty();
        assertThat(relatorio.ajustes()).isEmpty();
        assertThat(relatorio.totalPerdas()).isEqualByComparingTo("0");
        assertThat(relatorio.totalAjustes()).isEqualByComparingTo("0");
    }

    @Test
    void deveTerminarHojeQuandoSoOInicioFoiInformado() {
        when(repositorio.buscarPerdasEAjustes(LocalDateTime.of(2026, 11, 1, 0, 0),
                LocalDateTime.of(2026, 11, 30, 0, 0))).thenReturn(List.of());

        RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(LocalDate.of(2026, 11, 1), null);

        assertThat(relatorio.inicio()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(relatorio.fim()).isEqualTo(LocalDate.of(2026, 11, 29));
    }

    @Test
    void deveComecarTrintaDiasAntesQuandoSoOFimFoiInformado() {
        when(repositorio.buscarPerdasEAjustes(LocalDateTime.of(2026, 6, 1, 0, 0),
                LocalDateTime.of(2026, 7, 1, 0, 0))).thenReturn(List.of());

        RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(null, LocalDate.of(2026, 6, 30));

        assertThat(relatorio.inicio()).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(relatorio.fim()).isEqualTo(LocalDate.of(2026, 6, 30));
    }

    @Test
    void deveIncluirODiaFinalConsultandoAteOInicioDoDiaSeguinte() {
        when(repositorio.buscarPerdasEAjustes(LocalDateTime.of(2026, 11, 10, 0, 0),
                LocalDateTime.of(2026, 11, 11, 0, 0))).thenReturn(List.of());

        RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(LocalDate.of(2026, 11, 10),
                LocalDate.of(2026, 11, 10));

        assertThat(relatorio.inicio()).isEqualTo(relatorio.fim());
    }

    @Test
    void deveRejeitarPeriodoInvertidoSemConsultarOBanco() {
        assertThatThrownBy(() -> servico.perdasEAjustes(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 10)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(RelatorioEstoqueService.MENSAGEM_PERIODO_INVERTIDO);
        verifyNoInteractions(repositorio);
    }

    @Test
    void deveRejeitarInicioNoFuturoQuandoNaoHaDataFinal() {
        assertThatThrownBy(() -> servico.perdasEAjustes(LocalDate.of(2026, 12, 15), null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(RelatorioEstoqueService.MENSAGEM_PERIODO_INVERTIDO);
        verifyNoInteractions(repositorio);
    }

    // ------------------------------------------------------------------- totais

    @Test
    void deveSepararPerdasDeAjustesETotalizarOsValores() {
        when(repositorio.buscarPerdasEAjustes(LocalDateTime.of(2026, 11, 1, 0, 0),
                LocalDateTime.of(2026, 12, 1, 0, 0))).thenReturn(List.of(
                movimento(1, "SAIDA", "PERDA", "2.000", "3.0000"),
                movimento(2, "ENTRADA", "AJUSTE", "10.000", "2.0000"),
                movimento(3, "SAIDA", "PERDA", "1.500", "2.0000"),
                movimento(4, "SAIDA", "AJUSTE", "4.000", "2.0000"),
                movimento(5, "ENTRADA", "AJUSTE", "5.000", null)));

        RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 30));

        assertThat(relatorio.perdas()).extracting(PerdaAjuste::id).containsExactly(1, 3);
        assertThat(relatorio.ajustes()).extracting(PerdaAjuste::id).containsExactly(2, 4, 5);
        assertThat(relatorio.totalPerdas()).isEqualByComparingTo("9.00");
        assertThat(relatorio.totalAjustes()).isEqualByComparingTo("12.00");
    }

    @Test
    void deveArredondarOsTotaisParaDuasCasas() {
        when(repositorio.buscarPerdasEAjustes(LocalDateTime.of(2026, 11, 1, 0, 0),
                LocalDateTime.of(2026, 11, 2, 0, 0))).thenReturn(List.of(
                movimento(1, "SAIDA", "PERDA", "3.000", "0.0259")));

        RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 1));

        assertThat(relatorio.totalPerdas()).isEqualTo(new BigDecimal("0.08"));
    }

    @Test
    void devePropagarFalhaDoBancoNoPeriodo() {
        when(repositorio.buscarPerdasEAjustes(LocalDateTime.of(2026, 10, 31, 0, 0),
                LocalDateTime.of(2026, 11, 30, 0, 0))).thenThrow(new DataRetrievalFailureException("falha"));

        assertThatThrownBy(() -> servico.perdasEAjustes(null, null))
                .isInstanceOf(DataRetrievalFailureException.class);
    }
}
