package br.com.snackflow.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Relatorio de vendas de um periodo (datas inicial e final inclusivas). Faturamento, custo, lucro e
 * ticket medio consideram so os pedidos que contam como venda; os cancelados aparecem a parte.
 * Lucro = faturamento menos o custo das saidas de estoque com motivo VENDA desses pedidos.
 */
public record RelatorioVendas(LocalDate inicio, LocalDate fim, int pedidos, BigDecimal faturamento,
                              BigDecimal custo, BigDecimal lucro, BigDecimal ticketMedio, int cancelados,
                              BigDecimal valorCancelados, List<VendaPorDia> porDia,
                              List<VendaPorForma> porForma, List<ProdutoVendido> ranking) {

    public String inicioFormatado() {
        return Datas.formatar(inicio);
    }

    public String fimFormatado() {
        return Datas.formatar(fim);
    }

    /** Nao ha nada a mostrar: nenhuma venda e nenhum cancelamento no periodo. */
    public boolean vazio() {
        return pedidos == 0 && cancelados == 0;
    }
}
