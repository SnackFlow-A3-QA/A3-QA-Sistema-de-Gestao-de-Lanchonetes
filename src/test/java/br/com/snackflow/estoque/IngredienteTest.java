package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class IngredienteTest {

    @Test
    void deveNascerAtivoSemSaldoNemCustoCarregados() {
        Ingrediente ingrediente = new Ingrediente("Molho", Unidade.ML, new BigDecimal("100"));

        assertThat(ingrediente.getNome()).isEqualTo("Molho");
        assertThat(ingrediente.getUnidade()).isEqualTo(Unidade.ML);
        assertThat(ingrediente.getEstoqueMinimo()).isEqualByComparingTo("100");
        assertThat(ingrediente.isAtivo()).isTrue();
        assertThat(ingrediente.getId()).isNull();
        assertThat(ingrediente.getSaldoAtual()).isNull();
        assertThat(ingrediente.getCustoAtual()).isNull();
    }

    @Test
    void deveAtualizarOsDadosDoCadastro() {
        Ingrediente ingrediente = new Ingrediente("Molho", Unidade.ML, new BigDecimal("100"));

        ingrediente.atualizarDados("Molho especial", Unidade.G, new BigDecimal("250.500"));

        assertThat(ingrediente.getNome()).isEqualTo("Molho especial");
        assertThat(ingrediente.getUnidade()).isEqualTo(Unidade.G);
        assertThat(ingrediente.getEstoqueMinimo()).isEqualByComparingTo("250.5");
    }

    @Test
    void deveInativarEReativar() {
        Ingrediente ingrediente = new Ingrediente("Molho", Unidade.ML, BigDecimal.TEN);

        ingrediente.setAtivo(false);
        assertThat(ingrediente.isAtivo()).isFalse();

        ingrediente.setAtivo(true);
        assertThat(ingrediente.isAtivo()).isTrue();
    }
}
