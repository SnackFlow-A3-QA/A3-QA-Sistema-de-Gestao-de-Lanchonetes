package br.com.snackflow.estoque;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cadastro e edicao de ingrediente. O estoque minimo e texto para aceitar virgula ("12,5");
 * o Service converte e valida o numero.
 */
public class IngredienteForm {

    @NotBlank(message = "Informe o nome.")
    @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres.")
    private String nome;

    @NotNull(message = "Selecione a unidade.")
    private Unidade unidade;

    @NotBlank(message = "Informe o estoque mínimo.")
    @Size(max = 20, message = "O estoque mínimo é grande demais.")
    private String estoqueMinimo;

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public Unidade getUnidade() {
        return unidade;
    }

    public void setUnidade(Unidade unidade) {
        this.unidade = unidade;
    }

    public String getEstoqueMinimo() {
        return estoqueMinimo;
    }

    public void setEstoqueMinimo(String estoqueMinimo) {
        this.estoqueMinimo = estoqueMinimo;
    }
}
