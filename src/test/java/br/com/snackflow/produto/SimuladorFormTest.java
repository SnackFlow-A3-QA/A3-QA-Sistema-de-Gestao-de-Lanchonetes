package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SimuladorFormTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> mensagens(String margem) {
        SimuladorForm form = new SimuladorForm();
        form.setMargem(margem);
        return validador.validate(form).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    @ParameterizedTest
    @ValueSource(strings = {"40", "35,5", "35.5", "0", " 12 ", "-1", "100"})
    void deveAceitarQualquerNumeroSimplesEDeixarAFaixaParaOService(String margem) {
        assertThat(mensagens(margem)).isEmpty();
    }

    @Test
    void deveExigirAMargemComUmaSoMensagem() {
        assertThat(mensagens(" ")).containsExactly("Informe a margem desejada.");
        assertThat(mensagens(null)).containsExactly("Informe a margem desejada.");
    }

    @Test
    void deveRecusarTextoQueNaoENumero() {
        assertThat(mensagens("muito")).containsExactly("Informe uma margem válida, por exemplo 40 ou 35,5.");
    }
}
