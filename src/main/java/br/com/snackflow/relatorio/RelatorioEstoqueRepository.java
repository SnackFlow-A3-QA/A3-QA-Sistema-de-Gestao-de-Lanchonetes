package br.com.snackflow.relatorio;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Consultas do relatorio de estoque por JdbcTemplate. Le a view vw_estoque_ingredientes e as tabelas
 * movimentacoes_estoque, ingredientes e funcionarios; nao usa classes de outros modulos.
 */
@Repository
class RelatorioEstoqueRepository {

    private final JdbcTemplate jdbc;

    RelatorioEstoqueRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Ingredientes ativos com saldo menor que o minimo (inclui saldo zero), por nome. */
    List<IngredienteAbaixoDoMinimo> listarAbaixoDoMinimo() {
        return jdbc.query("SELECT id_ingrediente, nome, unidade, saldo, estoque_minimo "
                        + "FROM vw_estoque_ingredientes WHERE ativo = 1 AND saldo < estoque_minimo "
                        + "ORDER BY nome, id_ingrediente",
                (rs, n) -> new IngredienteAbaixoDoMinimo(rs.getInt("id_ingrediente"), rs.getString("nome"),
                        rs.getString("unidade"), rs.getBigDecimal("saldo"), rs.getBigDecimal("estoque_minimo")));
    }

    /** PERDA e AJUSTE com inicio <= data_hora < fimExclusivo, do mais recente ao mais antigo. */
    List<PerdaAjuste> buscarPerdasEAjustes(LocalDateTime inicio, LocalDateTime fimExclusivo) {
        return jdbc.query("SELECT m.id_movimentacao, m.data_hora, i.nome AS ingrediente, i.unidade, m.tipo, "
                        + "m.motivo, m.quantidade, m.custo_unitario, m.observacao, f.nome AS responsavel "
                        + "FROM movimentacoes_estoque m "
                        + "JOIN ingredientes i ON i.id_ingrediente = m.id_ingrediente "
                        + "JOIN funcionarios f ON f.id_funcionario = m.id_funcionario "
                        + "WHERE m.motivo IN ('PERDA', 'AJUSTE') AND m.data_hora >= ? AND m.data_hora < ? "
                        + "ORDER BY m.data_hora DESC, m.id_movimentacao DESC",
                (rs, n) -> new PerdaAjuste(rs.getInt("id_movimentacao"),
                        rs.getTimestamp("data_hora").toLocalDateTime(), rs.getString("ingrediente"),
                        rs.getString("unidade"), rs.getString("tipo"), rs.getString("motivo"),
                        rs.getBigDecimal("quantidade"), rs.getBigDecimal("custo_unitario"),
                        rs.getString("observacao"), rs.getString("responsavel")),
                Timestamp.valueOf(inicio), Timestamp.valueOf(fimExclusivo));
    }
}
