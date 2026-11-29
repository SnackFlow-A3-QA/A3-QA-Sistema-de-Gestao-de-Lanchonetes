package br.com.snackflow.estoque;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Lancamento de compra. Quantidade e custo sao texto (aceitam virgula). O custo e o preco pago por
 * unidade de compra (por kg, por L ou por unidade base); o Service converte para a unidade base.
 */
public class CompraForm {

    @NotNull(message = "Selecione o ingrediente.")
    private Integer idIngrediente;

    @NotBlank(message = "Informe a quantidade.")
    @Size(max = 20, message = "A quantidade é grande demais.")
    private String quantidade;

    @NotNull(message = "Selecione a unidade da compra.")
    private UnidadeCompra unidadeCompra = UnidadeCompra.BASE;

    @NotBlank(message = "Informe o custo.")
    @Size(max = 20, message = "O custo é grande demais.")
    private String custoUnitario;

    @Size(max = 255, message = "A observação deve ter no máximo 255 caracteres.")
    private String observacao;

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

    public UnidadeCompra getUnidadeCompra() {
        return unidadeCompra;
    }

    public void setUnidadeCompra(UnidadeCompra unidadeCompra) {
        this.unidadeCompra = unidadeCompra;
    }

    public String getCustoUnitario() {
        return custoUnitario;
    }

    public void setCustoUnitario(String custoUnitario) {
        this.custoUnitario = custoUnitario;
    }

    public String getObservacao() {
        return observacao;
    }

    public void setObservacao(String observacao) {
        this.observacao = observacao;
    }
}
