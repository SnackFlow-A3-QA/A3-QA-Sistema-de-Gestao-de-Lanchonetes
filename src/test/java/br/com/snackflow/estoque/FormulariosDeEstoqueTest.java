package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Bean Validation dos formularios (formato dos campos); as regras de negocio ficam no Service. */
class FormulariosDeEstoqueTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> mensagens(Object form) {
        return validador.validate(form).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    private IngredienteForm ingrediente(String nome, Unidade unidade, String minimo) {
        IngredienteForm form = new IngredienteForm();
        form.setNome(nome);
        form.setUnidade(unidade);
        form.setEstoqueMinimo(minimo);
        return form;
    }

    private CompraForm compra(Integer id, String quantidade, UnidadeCompra unidade, String custo, String observacao) {
        CompraForm form = new CompraForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidade);
        form.setUnidadeCompra(unidade);
        form.setCustoUnitario(custo);
        form.setObservacao(observacao);
        return form;
    }

    private MovimentacaoForm perda(Integer id, String quantidade, String justificativa) {
        MovimentacaoForm form = new MovimentacaoForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidade);
        form.setJustificativa(justificativa);
        return form;
    }

    @Test
    void deveAceitarIngredienteValido() {
        assertThat(mensagens(ingrediente("Molho", Unidade.ML, "100,5"))).isEmpty();
    }

    @Test
    void deveExigirOsCamposDoIngrediente() {
        assertThat(mensagens(ingrediente(" ", null, "")))
                .containsExactlyInAnyOrder("Informe o nome.", "Selecione a unidade.", "Informe o estoque mínimo.");
    }

    @Test
    void deveLimitarOTamanhoDoNomeDoIngrediente() {
        assertThat(mensagens(ingrediente("a".repeat(101), Unidade.G, "1")))
                .containsExactly("O nome deve ter no máximo 100 caracteres.");
    }

    @Test
    void deveAceitarCompraValidaComUnidadeBasePorPadrao() {
        CompraForm form = new CompraForm();
        form.setIdIngrediente(1);
        form.setQuantidade("2");
        form.setCustoUnitario("25,90");

        assertThat(form.getUnidadeCompra()).isEqualTo(UnidadeCompra.BASE);
        assertThat(mensagens(form)).isEmpty();
    }

    @Test
    void deveExigirOsCamposDaCompra() {
        assertThat(mensagens(compra(null, "", null, " ", null)))
                .containsExactlyInAnyOrder("Selecione o ingrediente.", "Informe a quantidade.",
                        "Selecione a unidade da compra.", "Informe o custo.");
    }

    @Test
    void deveLimitarAObservacaoDaCompra() {
        assertThat(mensagens(compra(1, "1", UnidadeCompra.KG, "1", "x".repeat(256))))
                .containsExactly("A observação deve ter no máximo 255 caracteres.");
    }

    @Test
    void deveExigirOsCamposDaPerda() {
        assertThat(mensagens(perda(null, "", "  ")))
                .containsExactlyInAnyOrder("Selecione o ingrediente.", "Informe a quantidade.",
                        "Informe a justificativa.");
    }

    @Test
    void deveAceitarPerdaValidaELimitarAJustificativa() {
        assertThat(mensagens(perda(1, "3", "Validade vencida"))).isEmpty();
        assertThat(mensagens(perda(1, "3", "j".repeat(256))))
                .containsExactly("A justificativa deve ter no máximo 255 caracteres.");
    }

    @Test
    void deveExigirOSentidoDoAjuste() {
        AjusteForm form = new AjusteForm();
        form.setIdIngrediente(1);
        form.setQuantidade("3");
        form.setJustificativa("Contagem do inventario");

        assertThat(mensagens(form)).containsExactly("Selecione o sentido do ajuste.");

        form.setTipo(TipoMovimentacao.ENTRADA);
        assertThat(form.getTipo()).isEqualTo(TipoMovimentacao.ENTRADA);
        assertThat(mensagens(form)).isEmpty();
    }
}
