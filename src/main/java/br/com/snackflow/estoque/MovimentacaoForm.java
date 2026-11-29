package br.com.snackflow.estoque;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Perda: ingrediente, quantidade (na unidade base) e justificativa obrigatoria. */
public class MovimentacaoForm {

    @NotNull(message = "Selecione o ingrediente.")
    private Integer idIngrediente;

    @NotBlank(message = "Informe a quantidade.")
    @Size(max = 20, message = "A quantidade é grande demais.")
    private String quantidade;

    @NotBlank(message = "Informe a justificativa.")
    @Size(max = 255, message = "A justificativa deve ter no máximo 255 caracteres.")
    private String justificativa;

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

    public String getJustificativa() {
        return justificativa;
    }

    public void setJustificativa(String justificativa) {
        this.justificativa = justificativa;
    }
}
