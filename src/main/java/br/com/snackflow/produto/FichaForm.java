package br.com.snackflow.produto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Item da ficha tecnica. A quantidade e texto (aceita virgula); o Service converte (veja {@link Numeros}). */
public class FichaForm {

    @NotNull(message = "Selecione o ingrediente.")
    private Integer idIngrediente;

    @NotBlank(message = "Informe a quantidade.")
    @Pattern(regexp = "\\s*(?:-?\\d+(?:[.,]\\d+)?\\s*)?", message = "Informe uma quantidade válida, por exemplo 150 ou 0,5.")
    private String quantidade;

    public Integer getIdIngrediente() {
        return idIngrediente;
    }

    public void setIdIngrediente(Integer idIngrediente) {
        this.idIngrediente = idIngrediente;
    }

    public String getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(String quantidade) {
        this.quantidade = quantidade;
    }
}
