package br.com.snackflow.produto;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Ficha tecnica (produto_ingredientes) e opcoes (produto_opcoes) do produto, alem da leitura de
 * ingredientes na propria tabela ingredientes (este modulo nao importa nada do pacote estoque).
 * Classe publica de proposito: o @Repository gera proxy e metodos publicos evitam problemas de acesso.
 */
@Repository
public class ProdutoFichaRepository {

    private static final String INGREDIENTES = "SELECT id_ingrediente, nome, unidade, ativo FROM ingredientes";

    private static final String RECEITA = """
            SELECT pi.id_ingrediente, i.nome, i.unidade, pi.quantidade, i.ativo
              FROM produto_ingredientes pi
              JOIN ingredientes i ON i.id_ingrediente = pi.id_ingrediente
             WHERE pi.id_produto = ?
             ORDER BY i.nome, pi.id_ingrediente
            """;

    private static final String OPCOES = """
            SELECT o.id_opcao, o.tipo, o.nome, o.id_ingrediente, i.nome AS ingrediente,
                   o.quantidade, o.preco_adicional, o.ativo
              FROM produto_opcoes o
              JOIN ingredientes i ON i.id_ingrediente = o.id_ingrediente
             WHERE o.id_produto = ?
            """;

    private final JdbcTemplate jdbc;

    ProdutoFichaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- ingredientes ----------

    public List<IngredienteFicha> ingredientesAtivos() {
        return jdbc.query(INGREDIENTES + " WHERE ativo = 1 ORDER BY nome, id_ingrediente",
                (rs, n) -> mapearIngrediente(rs));
    }

    public Optional<IngredienteFicha> buscarIngrediente(Integer idIngrediente) {
        return jdbc.query(INGREDIENTES + " WHERE id_ingrediente = ?", (rs, n) -> mapearIngrediente(rs),
                idIngrediente).stream().findFirst();
    }

    // ---------- ficha tecnica ----------

    public List<ItemFicha> receita(Integer idProduto) {
        return jdbc.query(RECEITA, (rs, n) -> new ItemFicha(rs.getInt("id_ingrediente"), rs.getString("nome"),
                rs.getString("unidade"), rs.getBigDecimal("quantidade"), rs.getBoolean("ativo")), idProduto);
    }

    public boolean itemExiste(Integer idProduto, Integer idIngrediente) {
        return contar("SELECT COUNT(*) FROM produto_ingredientes WHERE id_produto = ? AND id_ingrediente = ?",
                idProduto, idIngrediente) > 0;
    }

    public void inserirItem(Integer idProduto, Integer idIngrediente, BigDecimal quantidade) {
        jdbc.update("INSERT INTO produto_ingredientes (id_produto, id_ingrediente, quantidade) VALUES (?, ?, ?)",
                idProduto, idIngrediente, quantidade);
    }

    public void atualizarItem(Integer idProduto, Integer idIngrediente, BigDecimal quantidade) {
        jdbc.update("UPDATE produto_ingredientes SET quantidade = ? WHERE id_produto = ? AND id_ingrediente = ?",
                quantidade, idProduto, idIngrediente);
    }

    /** Devolve quantas linhas foram removidas (zero se o ingrediente nao estava na receita). */
    public int removerItem(Integer idProduto, Integer idIngrediente) {
        return jdbc.update("DELETE FROM produto_ingredientes WHERE id_produto = ? AND id_ingrediente = ?",
                idProduto, idIngrediente);
    }

    // ---------- opcoes ----------

    public List<OpcaoProduto> opcoes(Integer idProduto) {
        return jdbc.query(OPCOES + " ORDER BY o.tipo, o.nome, o.id_opcao", (rs, n) -> mapearOpcao(rs), idProduto);
    }

    public Optional<OpcaoProduto> buscarOpcao(Integer idProduto, Integer idOpcao) {
        return jdbc.query(OPCOES + " AND o.id_opcao = ?", (rs, n) -> mapearOpcao(rs), idProduto, idOpcao)
                .stream().findFirst();
    }

    /** Vale tambem para opcao inativa: o indice uk_opcoes nao olha a situacao. */
    public boolean opcaoExiste(Integer idProduto, String tipo, Integer idIngrediente) {
        return contar("SELECT COUNT(*) FROM produto_opcoes WHERE id_produto = ? AND tipo = ? AND id_ingrediente = ?",
                idProduto, tipo, idIngrediente) > 0;
    }

    public boolean existeRemoverAtiva(Integer idProduto, Integer idIngrediente) {
        return contar("SELECT COUNT(*) FROM produto_opcoes WHERE id_produto = ? AND id_ingrediente = ? "
                + "AND tipo = 'REMOVER' AND ativo = 1", idProduto, idIngrediente) > 0;
    }

    /** Para REMOVER passe quantidade nula e preco zero (o CHECK ck_opcoes_regra exige). */
    public void inserirOpcao(Integer idProduto, String tipo, String nome, Integer idIngrediente,
                             BigDecimal quantidade, BigDecimal precoAdicional) {
        jdbc.update("INSERT INTO produto_opcoes (id_produto, tipo, nome, id_ingrediente, quantidade, "
                + "preco_adicional) VALUES (?, ?, ?, ?, ?, ?)",
                idProduto, tipo, nome, idIngrediente, quantidade, precoAdicional);
    }

    public void alterarSituacaoOpcao(Integer idProduto, Integer idOpcao, boolean ativo) {
        jdbc.update("UPDATE produto_opcoes SET ativo = ? WHERE id_produto = ? AND id_opcao = ?",
                ativo, idProduto, idOpcao);
    }

    // ---------- apoio ----------

    private int contar(String sql, Object... parametros) {
        Integer total = jdbc.queryForObject(sql, Integer.class, parametros);
        return total == null ? 0 : total;
    }

    private static IngredienteFicha mapearIngrediente(ResultSet rs) throws SQLException {
        return new IngredienteFicha(rs.getInt("id_ingrediente"), rs.getString("nome"), rs.getString("unidade"),
                rs.getBoolean("ativo"));
    }

    private static OpcaoProduto mapearOpcao(ResultSet rs) throws SQLException {
        return new OpcaoProduto(rs.getInt("id_opcao"), rs.getString("tipo"), rs.getString("nome"),
                rs.getInt("id_ingrediente"), rs.getString("ingrediente"), rs.getBigDecimal("quantidade"),
                rs.getBigDecimal("preco_adicional"), rs.getBoolean("ativo"));
    }
}
