package br.com.snackflow.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Um dia do periodo: pedidos que contam como venda e, em colunas proprias, os cancelados. */
public record VendaPorDia(LocalDate dia, int pedidos, BigDecimal faturamento, int cancelados,
                          BigDecimal valorCancelados) {

    /** Dia no formato dia/mes/ano para a tabela. */
    public String diaFormatado() {
        return Datas.formatar(dia);
    }
}
