package br.com.snackflow.produto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Mapeia a tabela categorias. Somente leitura: o produto escolhe entre as categorias que ja existem. */
@Entity
@Table(name = "categorias")
public class Categoria {

    @Id
    @Column(name = "id_categoria")
    private Integer id;

    @Column(nullable = false, length = 50)
    private String nome;

    protected Categoria() {
        // exigido pelo JPA
    }

    public Categoria(Integer id, String nome) {
        this.id = id;
        this.nome = nome;
    }

    public Integer getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }
}
