package br.com.snackflow.produto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Mapeia a tabela produtos. Nome unico (indice uk_produtos_nome) e preco nao negativo ficam
 * garantidos pelo Service e pelo banco. Nao existe exclusao: o produto e inativado, o que preserva
 * o historico de vendas.
 */
@Entity
@Table(name = "produtos")
public class Produto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_produto")
    private Integer id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(length = 255)
    private String descricao;

    @Column(name = "id_categoria", nullable = false)
    private Integer idCategoria;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal preco;

    @Column(nullable = false)
    private boolean ativo = true;

    protected Produto() {
        // exigido pelo JPA
    }

    public Produto(String nome, String descricao, Integer idCategoria, BigDecimal preco) {
        this.nome = nome;
        this.descricao = descricao;
        this.idCategoria = idCategoria;
        this.preco = preco;
    }

    public Integer getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public Integer getIdCategoria() {
        return idCategoria;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }

    /** Dados ja normalizados e validados pelo Service. */
    public void atualizarDados(String nome, String descricao, Integer idCategoria, BigDecimal preco) {
        this.nome = nome;
        this.descricao = descricao;
        this.idCategoria = idCategoria;
        this.preco = preco;
    }
}
