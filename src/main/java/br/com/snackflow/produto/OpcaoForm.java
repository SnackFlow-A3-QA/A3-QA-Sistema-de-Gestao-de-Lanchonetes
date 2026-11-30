package br.com.snackflow.produto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Opcao do produto (ADICIONAL ou REMOVER). Quantidade e preco sao texto opcional neste filtro de formato;
 * quem decide o que cada tipo exige e o Service.
 */
public class OpcaoForm {

    private static final String NUMERO_OPCIONAL = "\\s*(?:-?\\d+(?:[.,]\\d+)?\\s*)?";

    @NotBlank(message = "Selecione o tipo da opção.")
    private String tipo;

    @NotBlank(message = "Informe o nome da opção.")
    @Size(max = 60, message = "Nome da opção muito longo.")
    private String nome;

    @NotNull(message = "Selecione o ingrediente.")
    private Integer idIngrediente;

    @Pattern(regexp = NUMERO_OPCIONAL, message = "Informe uma quantidade válida, por exemplo 30 ou 0,5.")
    private String quantidade;

    @Pattern(regexp = NUMERO_OPCIONAL, message = "Informe um preço válido, por exemplo 2,50.")
    private String precoAdicional;

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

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

    public String getPrecoAdicional() {
        return precoAdicional;
    }

    public void setPrecoAdicional(String precoAdicional) {
        this.precoAdicional = precoAdicional;
    }
}
