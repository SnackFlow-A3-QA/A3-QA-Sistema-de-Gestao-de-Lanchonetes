package br.com.snackflow.estoque;

import jakarta.validation.constraints.NotNull;

/** Ajuste: os dados da perda mais o sentido (ENTRADA soma, SAIDA subtrai). */
public class AjusteForm extends MovimentacaoForm {

    @NotNull(message = "Selecione o sentido do ajuste.")
    private TipoMovimentacao tipo;

    public TipoMovimentacao getTipo() {
        return tipo;
    }

    public void setTipo(TipoMovimentacao tipo) {
        this.tipo = tipo;
    }
}
