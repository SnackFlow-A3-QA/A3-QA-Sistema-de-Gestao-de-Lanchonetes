package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ProdutoFichaFormsTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> mensagens(Object form) {
        return validador.validate(form).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    private FichaForm fichaForm(Integer idIngrediente, String quantidade) {
        FichaForm form = new FichaForm();
        form.setIdIngrediente(idIngrediente);
        form.setQuantidade(quantidade);
        return form;
    }

    private OpcaoForm opcaoForm(String tipo, String nome, Integer idIngrediente, String quantidade, String preco) {
        OpcaoForm form = new OpcaoForm();
        form.setTipo(tipo);
        form.setNome(nome);
        form.setIdIngrediente(idIngrediente);
        form.setQuantidade(quantidade);
        form.setPrecoAdicional(preco);
        return form;
    }

    @Test
    void deveAceitarFichaValidaComVirgulaOuPonto() {
        assertThat(mensagens(fichaForm(1, "150"))).isEmpty();
        assertThat(mensagens(fichaForm(1, "0,5"))).isEmpty();
        assertThat(mensagens(fichaForm(1, "0.5"))).isEmpty();
    }

    @Test
    void deveExigirIngredienteEQuantidadeNaFicha() {
        assertThat(mensagens(fichaForm(null, " ")))
                .containsExactlyInAnyOrder("Selecione o ingrediente.", "Informe a quantidade.");
    }

    @Test
    void deveRecusarQuantidadeQueNaoESimplesNaFicha() {
        assertThat(mensagens(fichaForm(1, "muito")))
                .containsExactly("Informe uma quantidade válida, por exemplo 150 ou 0,5.");
    }

    @Test
    void deveAceitarOpcaoRemoverSemQuantidadeNemPrecoENoAdicionalComAmbos() {
        assertThat(mensagens(opcaoForm("REMOVER", "Sem cebola", 1, null, null))).isEmpty();
        assertThat(mensagens(opcaoForm("ADICIONAL", "Bacon extra", 1, "30", "4,50"))).isEmpty();
    }

    @Test
    void deveExigirTipoNomeEIngredienteNaOpcao() {
        assertThat(mensagens(opcaoForm(" ", "", null, null, null)))
                .containsExactlyInAnyOrder("Selecione o tipo da opção.", "Informe o nome da opção.",
                        "Selecione o ingrediente.");
    }

    @Test
    void deveRecusarNumerosInvalidosELimitarONomeDaOpcao() {
        assertThat(mensagens(opcaoForm("ADICIONAL", "a".repeat(61), 1, "x", "y")))
                .containsExactlyInAnyOrder("Nome da opção muito longo.",
                        "Informe uma quantidade válida, por exemplo 30 ou 0,5.",
                        "Informe um preço válido, por exemplo 2,50.");
    }
}
