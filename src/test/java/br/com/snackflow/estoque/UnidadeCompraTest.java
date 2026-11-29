package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class UnidadeCompraTest {

    @Test
    void deveAceitarUnidadeBaseEmQualquerIngrediente() {
        for (Unidade unidade : Unidade.values()) {
            assertThat(UnidadeCompra.BASE.aceita(unidade)).isTrue();
        }
        assertThat(UnidadeCompra.BASE.getFator()).isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void deveAceitarQuilogramaSomenteParaGramas() {
        assertThat(UnidadeCompra.KG.aceita(Unidade.G)).isTrue();
        assertThat(UnidadeCompra.KG.aceita(Unidade.ML)).isFalse();
        assertThat(UnidadeCompra.KG.aceita(Unidade.UN)).isFalse();
        assertThat(UnidadeCompra.KG.getFator()).isEqualByComparingTo("1000");
    }

    @Test
    void deveAceitarLitroSomenteParaMililitros() {
        assertThat(UnidadeCompra.L.aceita(Unidade.ML)).isTrue();
        assertThat(UnidadeCompra.L.aceita(Unidade.G)).isFalse();
        assertThat(UnidadeCompra.L.aceita(Unidade.UN)).isFalse();
        assertThat(UnidadeCompra.L.getFator()).isEqualByComparingTo("1000");
    }

    @Test
    void deveExporDescricoesParaOsCampos() {
        assertThat(UnidadeCompra.KG.getDescricao()).contains("kg");
        assertThat(UnidadeCompra.L.getDescricao()).contains("L");
        assertThat(UnidadeCompra.BASE.getDescricao()).isNotBlank();
        assertThat(Unidade.G.getDescricao()).isNotBlank();
        assertThat(TipoMovimentacao.SAIDA.getDescricao()).isNotBlank();
        assertThat(TipoMovimentacao.ENTRADA.getDescricao()).isNotBlank();
    }
}
