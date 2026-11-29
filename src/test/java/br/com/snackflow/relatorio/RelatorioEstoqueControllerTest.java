package br.com.snackflow.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

@ExtendWith(MockitoExtension.class)
class RelatorioEstoqueControllerTest {

    private static final String TELA = "relatorio/estoque";

    @Mock
    private RelatorioEstoqueService servico;

    @InjectMocks
    private RelatorioEstoqueController controller;

    @Test
    void deveExibirReposicaoEPeriodoResolvido() {
        LocalDate inicio = LocalDate.of(2026, 11, 1);
        LocalDate fim = LocalDate.of(2026, 11, 29);
        List<ReposicaoSugerida> reposicao = List.of(new ReposicaoSugerida(1, "Item", "G", BigDecimal.ZERO,
                BigDecimal.TEN, new BigDecimal("20")));
        RelatorioPerdasAjustes relatorio = new RelatorioPerdasAjustes(inicio, fim, List.of(), BigDecimal.ZERO,
                List.of(), BigDecimal.ZERO);
        when(servico.sugerirReposicao()).thenReturn(reposicao);
        when(servico.perdasEAjustes(null, null)).thenReturn(relatorio);
        Model modelo = new ExtendedModelMap();

        assertThat(controller.exibir(null, null, modelo)).isEqualTo(TELA);
        assertThat(modelo.getAttribute("reposicao")).isEqualTo(reposicao);
        assertThat(modelo.getAttribute("relatorio")).isSameAs(relatorio);
        assertThat(modelo.getAttribute("inicio")).isEqualTo(inicio);
        assertThat(modelo.getAttribute("fim")).isEqualTo(fim);
        assertThat(modelo.getAttribute("erro")).isNull();
    }

    @Test
    void deveMostrarOErroDoPeriodoMantendoAReposicao() {
        LocalDate inicio = LocalDate.of(2026, 11, 20);
        LocalDate fim = LocalDate.of(2026, 11, 10);
        when(servico.sugerirReposicao()).thenReturn(List.of());
        when(servico.perdasEAjustes(inicio, fim))
                .thenThrow(new RegraNegocioException(RelatorioEstoqueService.MENSAGEM_PERIODO_INVERTIDO));
        Model modelo = new ExtendedModelMap();

        assertThat(controller.exibir(inicio, fim, modelo)).isEqualTo(TELA);
        assertThat(modelo.getAttribute("erro")).isEqualTo(RelatorioEstoqueService.MENSAGEM_PERIODO_INVERTIDO);
        assertThat(modelo.getAttribute("relatorio")).isNull();
        assertThat(modelo.getAttribute("reposicao")).isEqualTo(List.of());
        assertThat(modelo.getAttribute("inicio")).isEqualTo(inicio);
        assertThat(modelo.getAttribute("fim")).isEqualTo(fim);
    }
}
