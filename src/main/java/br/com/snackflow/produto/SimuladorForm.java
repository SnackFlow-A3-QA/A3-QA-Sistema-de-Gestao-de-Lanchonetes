package br.com.snackflow.produto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Margem desejada em porcentagem. Texto de proposito (aceita virgula); o Service converte e valida a faixa. */
public class SimuladorForm {

    @NotBlank(message = "Informe a margem desejada.")
    @Pattern(regexp = "\\s*(?:-?\\d+(?:[.,]\\d+)?\\s*)?", message = "Informe uma margem válida, por exemplo 40 ou 35,5.")
    private String margem;

    public String getMargem() {
        return margem;
    }

    public void setMargem(String margem) {
        this.margem = margem;
    }
}
