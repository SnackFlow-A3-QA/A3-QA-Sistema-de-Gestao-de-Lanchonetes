package br.com.snackflow.estoque;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Leitura de vw_estoque_ingredientes e do extrato, e gravacao de movimentacoes, tudo por JdbcTemplate.
 * Movimentacao e sempre um INSERT: os triggers calculam saldo e custo; nunca ha UPDATE nem DELETE.
 */
@Repository
class EstoqueRepository {

    static final int LIMITE_EXTRATO = 200;

    private static final String SQL_INGREDIENTES = "SELECT id_ingrediente, nome, unidade, saldo, estoque_minimo, "
            + "custo_atual, valor_em_estoque, ativo FROM vw_estoque_ingredientes";

    private static final String SQL_EXTRATO = "SELECT m.id_movimentacao, m.data_hora, i.nome AS ingrediente, "
            + "i.unidade, m.tipo, m.motivo, m.quantidade, m.custo_unitario, m.observacao, "
            + "f.nome AS responsavel, m.id_pedido "
            + "FROM movimentacoes_estoque m "
            + "JOIN ingredientes i ON i.id_ingrediente = m.id_ingrediente "
            + "JOIN funcionarios f ON f.id_funcionario = m.id_funcionario";

    private static final String SQL_ORDEM_EXTRATO = " ORDER BY m.data_hora DESC, m.id_movimentacao DESC LIMIT "
            + LIMITE_EXTRATO;

    private static final RowMapper<IngredienteEstoque> MAPEADOR_INGREDIENTE = (rs, n) -> new IngredienteEstoque(
            rs.getInt("id_ingrediente"),
            rs.getString("nome"),
            Unidade.valueOf(rs.getString("unidade")),
            rs.getBigDecimal("saldo"),
            rs.getBigDecimal("estoque_minimo"),
            rs.getBigDecimal("custo_atual"),
            rs.getBigDecimal("valor_em_estoque"),
            rs.getBoolean("ativo"));

    private final JdbcTemplate jdbc;

    EstoqueRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Todos os ingredientes (ativos e inativos), por nome. */
    List<IngredienteEstoque> listarIngredientes() {
        return jdbc.query(SQL_INGREDIENTES + " ORDER BY nome, id_ingrediente", MAPEADOR_INGREDIENTE);
    }

    Optional<IngredienteEstoque> buscarIngrediente(Integer id) {
        return jdbc.query(SQL_INGREDIENTES + " WHERE id_ingrediente = ?", MAPEADOR_INGREDIENTE, id)
                .stream().findFirst();
    }

    boolean temMovimentacoes(Integer idIngrediente) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM movimentacoes_estoque WHERE id_ingrediente = ?", Integer.class,
                idIngrediente);
        return total != null && total > 0;
    }

    /** INSERT em movimentacoes_estoque; saldo e custo medio sao calculados pelo trigger. */
    void registrarMovimentacao(Integer idIngrediente, Integer idFuncionario, TipoMovimentacao tipo,
                               MotivoMovimentacao motivo, BigDecimal quantidade, BigDecimal custoUnitario,
                               String observacao) {
        jdbc.update("INSERT INTO movimentacoes_estoque (id_ingrediente, id_funcionario, tipo, motivo, "
                        + "quantidade, custo_unitario, observacao) VALUES (?, ?, ?, ?, ?, ?, ?)",
                idIngrediente, idFuncionario, tipo.name(), motivo.name(), quantidade, custoUnitario, observacao);
    }

    /** Os 200 registros mais recentes, do mais novo ao mais antigo; idIngrediente nulo traz todos. */
    List<MovimentacaoExtrato> extrato(Integer idIngrediente) {
        if (idIngrediente == null) {
            return jdbc.query(SQL_EXTRATO + SQL_ORDEM_EXTRATO, this::mapearMovimentacao);
        }
        return jdbc.query(SQL_EXTRATO + " WHERE m.id_ingrediente = ?" + SQL_ORDEM_EXTRATO,
                this::mapearMovimentacao, idIngrediente);
    }

    private MovimentacaoExtrato mapearMovimentacao(ResultSet rs, int linha) throws SQLException {
        return new MovimentacaoExtrato(
                rs.getInt("id_movimentacao"),
                rs.getTimestamp("data_hora").toLocalDateTime(),
                rs.getString("ingrediente"),
                Unidade.valueOf(rs.getString("unidade")),
                rs.getString("tipo"),
                rs.getString("motivo"),
                rs.getBigDecimal("quantidade"),
                rs.getBigDecimal("custo_unitario"),
                rs.getString("observacao"),
                rs.getString("responsavel"),
                rs.getObject("id_pedido", Integer.class));
    }
}
