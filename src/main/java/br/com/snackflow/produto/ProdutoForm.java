package br.com.snackflow.produto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Dados do cadastro e da edicao de produto. Classe com getters e setters, como exige o th:field.
 * O preco e texto de proposito: o usuario digita "25,90" e o Service converte (veja {@link Numeros}).
 * Numero negativo passa neste filtro de formato para o Service responder com a regra de negocio.
 */
public class ProdutoForm {

    @NotBlank(message = "Informe o nome do produto.")
    @Size(max = 100, message = "Nome muito longo.")
    private String nome;

    @Size(max = 255, message = "Descrição muito longa.")
    private String descricao;

    @NotNull(message = "Selecione a categoria.")
    private Integer idCategoria;

    @NotBlank(message = "Informe o preço.")
    @Pattern(regexp = "\\s*(?:-?\\d+(?:[.,]\\d+)?\\s*)?", message = "Informe um preço válido, por exemplo 25,90.")
    private String preco;

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public Integer getIdCategoria() {
        return idCategoria;
    }

    public void setIdCategoria(Integer idCategoria) {
        this.idCategoria = idCategoria;
    }

    public String getPreco() {
        return preco;
    }

    public void setPreco(String preco) {
        this.preco = preco;
    }
}
