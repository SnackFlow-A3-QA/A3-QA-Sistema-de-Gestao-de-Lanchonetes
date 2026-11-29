package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SituacaoEstoqueTest {

    @Test
    void deveClassificarSaldoZeroComoSemEstoque() {
        assertThat(SituacaoEstoque.de(new BigDecimal("0.000"), new BigDecimal("10"))).isEqualTo(SituacaoEstoque.SEM_ESTOQUE);
    }

    @Test
    void deveClassificarSaldoZeroComoSemEstoqueMesmoComMinimoZero() {
        assertThat(SituacaoEstoque.de(BigDecimal.ZERO, BigDecimal.ZERO)).isEqualTo(SituacaoEstoque.SEM_ESTOQUE);
    }

    @Test
    void deveClassificarSaldoMenorQueMinimoComoBaixo() {
        assertThat(SituacaoEstoque.de(new BigDecimal("9.999"), new BigDecimal("10"))).isEqualTo(SituacaoEstoque.ESTOQUE_BAIXO);
    }

    @Test
    void deveClassificarSaldoIgualAoMinimoComoNormal() {
        assertThat(SituacaoEstoque.de(new BigDecimal("10.000"), new BigDecimal("10"))).isEqualTo(SituacaoEstoque.NORMAL);
    }

    @Test
    void deveClassificarSaldoMaiorQueMinimoComoNormal() {
        assertThat(SituacaoEstoque.de(new BigDecimal("50"), new BigDecimal("10"))).isEqualTo(SituacaoEstoque.NORMAL);
    }

    @Test
    void deveExporRotuloTipoEIconeParaATela() {
        assertThat(SituacaoEstoque.SEM_ESTOQUE.getRotulo()).isEqualTo("Sem estoque");
        assertThat(SituacaoEstoque.ESTOQUE_BAIXO.getRotulo()).isEqualTo("Estoque baixo");
        assertThat(SituacaoEstoque.NORMAL.getRotulo()).isEqualTo("Normal");
        assertThat(SituacaoEstoque.SEM_ESTOQUE.getTipoBadge()).isEqualTo("perigo");
        assertThat(SituacaoEstoque.ESTOQUE_BAIXO.getTipoBadge()).isEqualTo("aviso");
        assertThat(SituacaoEstoque.NORMAL.getTipoBadge()).isEqualTo("sucesso");
        assertThat(SituacaoEstoque.NORMAL.getIcone()).isNotBlank();
    }
}
