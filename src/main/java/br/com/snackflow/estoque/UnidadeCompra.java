package br.com.snackflow.estoque;

import java.math.BigDecimal;

/**
 * Unidade em que a compra e digitada. kg vale para ingredientes em G e L para ingredientes em ML;
 * a conversao para a unidade base multiplica a quantidade por 1000 e divide o custo por 1000.
 */
public enum UnidadeCompra {
    BASE("Unidade base do ingrediente", 1, null),
    KG("Quilograma (kg)", 1000, Unidade.G),
    L("Litro (L)", 1000, Unidade.ML);

    private final String descricao;
    private final BigDecimal fator;
    private final Unidade unidadeExigida;

    UnidadeCompra(String descricao, int fator, Unidade unidadeExigida) {
        this.descricao = descricao;
        this.fator = BigDecimal.valueOf(fator);
        this.unidadeExigida = unidadeExigida;
    }

    public String getDescricao() {
        return descricao;
    }

    public BigDecimal getFator() {
        return fator;
    }

    /** BASE vale para qualquer ingrediente; KG so para G; L so para ML. */
    public boolean aceita(Unidade unidadeDoIngrediente) {
        return unidadeExigida == null || unidadeExigida == unidadeDoIngrediente;
    }
}
