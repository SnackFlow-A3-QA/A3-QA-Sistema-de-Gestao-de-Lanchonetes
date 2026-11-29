package br.com.snackflow.estoque;

import java.math.BigDecimal;

/** Situacao do saldo de um ingrediente, sempre mostrada com texto (nunca so por cor). */
public enum SituacaoEstoque {
    SEM_ESTOQUE("Sem estoque", "perigo", "x-circle"),
    ESTOQUE_BAIXO("Estoque baixo", "aviso", "alert-triangle"),
    NORMAL("Normal", "sucesso", "check-circle-2");

    private final String rotulo;
    private final String tipoBadge;
    private final String icone;

    SituacaoEstoque(String rotulo, String tipoBadge, String icone) {
        this.rotulo = rotulo;
        this.tipoBadge = tipoBadge;
        this.icone = icone;
    }

    public String getRotulo() {
        return rotulo;
    }

    public String getTipoBadge() {
        return tipoBadge;
    }

    public String getIcone() {
        return icone;
    }

    /** Saldo zero: sem estoque. Saldo menor que o minimo: baixo. Demais casos: normal. */
    public static SituacaoEstoque de(BigDecimal saldo, BigDecimal minimo) {
        if (saldo.signum() <= 0) {
            return SEM_ESTOQUE;
        }
        if (saldo.compareTo(minimo) < 0) {
            return ESTOQUE_BAIXO;
        }
        return NORMAL;
    }
}
