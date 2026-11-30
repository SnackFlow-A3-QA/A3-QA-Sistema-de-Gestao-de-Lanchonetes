package br.com.snackflow.relatorio;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Consultas do relatorio de vendas (somente leitura, JdbcTemplate). O periodo chega como
 * {@code [inicio, fimExclusivo)}: a data final da tela e inclusiva, entao o Service passa o dia seguinte
 * a meia-noite. Pedidos e movimentacoes de estoque sao consultados separadamente para o JOIN nao
 * multiplicar o valor dos pedidos. Classe publica de proposito (o @Repository gera proxy).
 */
@Repository
public class RelatorioVendasRepository {

    private static final String CONTAM = "p.status IN ('EM_PREPARO', 'PRONTO', 'ENTREGUE')";
    private static final String NO_PERIODO = "p.data_hora >= ? AND p.data_hora < ?";

    private static final String TOTAIS = """
            SELECT COALESCE(SUM(CASE WHEN %1$s THEN 1 ELSE 0 END), 0) AS pedidos,
                   COALESCE(SUM(CASE WHEN %1$s THEN p.valor_total ELSE 0 END), 0) AS faturamento,
                   COALESCE(SUM(CASE WHEN p.status = 'CANCELADO' THEN 1 ELSE 0 END), 0) AS cancelados,
                   COALESCE(SUM(CASE WHEN p.status = 'CANCELADO' THEN p.valor_total ELSE 0 END), 0) AS valor_cancelados
              FROM pedidos p
             WHERE %2$s
            """.formatted(CONTAM, NO_PERIODO);

    private static final String CUSTO = """
            SELECT COALESCE(SUM(m.quantidade * m.custo_unitario), 0) AS custo
              FROM movimentacoes_estoque m
              JOIN pedidos p ON p.id_pedido = m.id_pedido
             WHERE m.tipo = 'SAIDA' AND m.motivo = 'VENDA'
               AND %1$s AND %2$s
            """.formatted(CONTAM, NO_PERIODO);

    private static final String POR_DIA = """
            SELECT DATE(p.data_hora) AS dia,
                   SUM(CASE WHEN %1$s THEN 1 ELSE 0 END) AS pedidos,
                   SUM(CASE WHEN %1$s THEN p.valor_total ELSE 0 END) AS faturamento,
                   SUM(CASE WHEN p.status = 'CANCELADO' THEN 1 ELSE 0 END) AS cancelados,
                   SUM(CASE WHEN p.status = 'CANCELADO' THEN p.valor_total ELSE 0 END) AS valor_cancelados
              FROM pedidos p
             WHERE %2$s AND p.status <> 'ABERTO'
             GROUP BY DATE(p.data_hora)
             ORDER BY dia
            """.formatted(CONTAM, NO_PERIODO);

    private static final String POR_FORMA = """
            SELECT COALESCE(p.forma_pagamento, 'OUTRO') AS forma, COUNT(*) AS pedidos,
                   SUM(p.valor_total) AS faturamento
              FROM pedidos p
             WHERE %1$s AND %2$s
             GROUP BY COALESCE(p.forma_pagamento, 'OUTRO')
             ORDER BY faturamento DESC, forma
            """.formatted(CONTAM, NO_PERIODO);

    private static final String RANKING = """
            SELECT pr.id_produto, pr.nome, SUM(i.quantidade) AS unidades, SUM(i.subtotal) AS valor
              FROM itens_pedido i
              JOIN pedidos p ON p.id_pedido = i.id_pedido
              JOIN produtos pr ON pr.id_produto = i.id_produto
             WHERE %1$s AND %2$s
             GROUP BY pr.id_produto, pr.nome
             ORDER BY unidades DESC, valor DESC, pr.nome, pr.id_produto
             LIMIT ?
            """.formatted(CONTAM, NO_PERIODO);

    private final JdbcTemplate jdbc;

    RelatorioVendasRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public TotaisVendas totais(LocalDateTime inicio, LocalDateTime fimExclusivo) {
        return jdbc.queryForObject(TOTAIS, (rs, n) -> new TotaisVendas(rs.getInt("pedidos"),
                rs.getBigDecimal("faturamento"), rs.getInt("cancelados"), rs.getBigDecimal("valor_cancelados")),
                inicio, fimExclusivo);
    }

    /** Soma de quantidade x custo_unitario das saidas VENDA dos pedidos que contam como venda. */
    public BigDecimal custoDasVendas(LocalDateTime inicio, LocalDateTime fimExclusivo) {
        BigDecimal custo = jdbc.queryForObject(CUSTO, BigDecimal.class, inicio, fimExclusivo);
        return custo == null ? BigDecimal.ZERO : custo;
    }

    public List<VendaPorDia> porDia(LocalDateTime inicio, LocalDateTime fimExclusivo) {
        return jdbc.query(POR_DIA, (rs, n) -> mapearDia(rs), inicio, fimExclusivo);
    }

    public List<VendaPorForma> porFormaDePagamento(LocalDateTime inicio, LocalDateTime fimExclusivo) {
        return jdbc.query(POR_FORMA, (rs, n) -> new VendaPorForma(rs.getString("forma"), rs.getInt("pedidos"),
                rs.getBigDecimal("faturamento")), inicio, fimExclusivo);
    }

    public List<ProdutoVendido> ranking(LocalDateTime inicio, LocalDateTime fimExclusivo, int limite) {
        return jdbc.query(RANKING, (rs, n) -> new ProdutoVendido(rs.getInt("id_produto"), rs.getString("nome"),
                rs.getLong("unidades"), rs.getBigDecimal("valor")), inicio, fimExclusivo, limite);
    }

    private static VendaPorDia mapearDia(ResultSet rs) throws SQLException {
        return new VendaPorDia(rs.getObject("dia", LocalDate.class), rs.getInt("pedidos"),
                rs.getBigDecimal("faturamento"), rs.getInt("cancelados"), rs.getBigDecimal("valor_cancelados"));
    }
}
