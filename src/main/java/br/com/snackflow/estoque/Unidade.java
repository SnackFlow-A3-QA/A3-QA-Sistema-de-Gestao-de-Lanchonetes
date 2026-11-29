package br.com.snackflow.estoque;

/** Unidade base do ingrediente (coluna ingredientes.unidade). */
public enum Unidade {
    UN("Unidade (UN)"),
    G("Gramas (G)"),
    ML("Mililitros (ML)");

    private final String descricao;

    Unidade(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }
}
