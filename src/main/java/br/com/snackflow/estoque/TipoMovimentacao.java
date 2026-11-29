package br.com.snackflow.estoque;

/** Sentido da movimentacao (coluna movimentacoes_estoque.tipo). */
public enum TipoMovimentacao {
    ENTRADA("Entrada (soma ao saldo)"),
    SAIDA("Saída (subtrai do saldo)");

    private final String descricao;

    TipoMovimentacao(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }
}
