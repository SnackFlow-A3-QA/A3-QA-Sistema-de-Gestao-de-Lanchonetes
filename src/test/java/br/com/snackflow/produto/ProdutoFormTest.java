package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ProdutoFormTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private ProdutoForm form(String nome, String descricao, Integer idCategoria, String preco) {
        ProdutoForm form = new ProdutoForm();
        form.setNome(nome);
        form.setDescricao(descricao);
        form.setIdCategoria(idCategoria);
        form.setPreco(preco);
        return form;
    }

    private Set<String> mensagens(ProdutoForm form) {
        return validador.validate(form).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    @Test
    void deveAceitarFormularioValidoComVirgulaOuPonto() {
        assertThat(mensagens(form("X-Burger", "Pão e carne", 1, "25,90"))).isEmpty();
        assertThat(mensagens(form("X-Burger", null, 1, "25.90"))).isEmpty();
    }

    @Test
    void deveExigirNomeCategoriaEPrecoComUmaMensagemPorCampo() {
        assertThat(mensagens(form(" ", null, null, " ")))
                .containsExactlyInAnyOrder("Informe o nome do produto.", "Selecione a categoria.",
                        "Informe o preço.");
    }

    @Test
    void deveRecusarPrecoQueNaoESimplesComMensagemDeFormato() {
        assertThat(mensagens(form("X", null, 1, "abc"))).containsExactly("Informe um preço válido, por exemplo 25,90.");
        assertThat(mensagens(form("X", null, 1, "1.234,56")))
                .containsExactly("Informe um preço válido, por exemplo 25,90.");
    }

    @Test
    void deveDeixarOPrecoNegativoParaOServiceRecusar() {
        assertThat(mensagens(form("X", null, 1, "-5"))).isEmpty();
    }

    @Test
    void deveLimitarONomeEADescricao() {
        assertThat(mensagens(form("a".repeat(101), "b".repeat(256), 1, "5")))
                .containsExactlyInAnyOrder("Nome muito longo.", "Descrição muito longa.");
    }
}
