package br.com.snackflow.estoque;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Mapeia a tabela ingredientes (cadastro: nome, unidade, minimo e ativo).
 *
 * <p>saldo_atual e custo_atual sao calculados pelos triggers de movimentacoes_estoque: ficam somente
 * leitura (insertable/updatable = false) e a aplicacao nunca os grava. Como os triggers os alteram depois
 * da leitura, o valor guardado nesta entidade pode estar desatualizado; para saldo e custo use a view
 * vw_estoque_ingredientes (EstoqueRepository).
 */
@Entity
@Table(name = "ingredientes")
public class Ingrediente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ingrediente")
    private Integer id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Unidade unidade;

    @Column(name = "estoque_minimo", nullable = false)
    private BigDecimal estoqueMinimo;

    @Column(name = "saldo_atual", insertable = false, updatable = false)
    private BigDecimal saldoAtual;

    @Column(name = "custo_atual", insertable = false, updatable = false)
    private BigDecimal custoAtual;

    @Column(nullable = false)
    private boolean ativo = true;

    protected Ingrediente() {
        // exigido pelo JPA
    }

    public Ingrediente(String nome, Unidade unidade, BigDecimal estoqueMinimo) {
        this.nome = nome;
        this.unidade = unidade;
        this.estoqueMinimo = estoqueMinimo;
    }

    public Integer getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public Unidade getUnidade() {
        return unidade;
    }

    public BigDecimal getEstoqueMinimo() {
        return estoqueMinimo;
    }

    /** Somente leitura e possivelmente desatualizado (veja a documentacao da classe). */
    public BigDecimal getSaldoAtual() {
        return saldoAtual;
    }

    /** Somente leitura e possivelmente desatualizado (veja a documentacao da classe). */
    public BigDecimal getCustoAtual() {
        return custoAtual;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }

    public void atualizarDados(String nome, Unidade unidade, BigDecimal estoqueMinimo) {
        this.nome = nome;
        this.unidade = unidade;
        this.estoqueMinimo = estoqueMinimo;
    }
}
