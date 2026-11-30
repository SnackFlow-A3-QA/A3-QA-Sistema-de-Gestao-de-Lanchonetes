package br.com.snackflow.produto;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Leitura da view vw_produtos_custo (custo da receita e margem) junto com os dados do produto. */
@Repository
public class ProdutoCustoRepository {

    private static final String SELECAO = """
            SELECT p.id_produto, p.nome, c.nome AS categoria, p.preco, p.ativo,
                   v.custo, v.margem_valor, v.margem_percentual, v.abaixo_do_custo,
                   (SELECT COUNT(*) FROM produto_ingredientes pi WHERE pi.id_produto = p.id_produto) AS ingredientes
              FROM produtos p
              JOIN categorias c ON c.id_categoria = p.id_categoria
              JOIN vw_produtos_custo v ON v.id_produto = p.id_produto
            """;

    private final JdbcTemplate jdbc;

    ProdutoCustoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ProdutoLinha> listar() {
        return jdbc.query(SELECAO + " ORDER BY p.nome, p.id_produto", (rs, n) -> mapear(rs));
    }

    public Optional<ProdutoLinha> buscar(Integer idProduto) {
        return jdbc.query(SELECAO + " WHERE p.id_produto = ?", (rs, n) -> mapear(rs), idProduto)
                .stream().findFirst();
    }

    private static ProdutoLinha mapear(ResultSet rs) throws SQLException {
        return new ProdutoLinha(rs.getInt("id_produto"), rs.getString("nome"), rs.getString("categoria"),
                rs.getBigDecimal("preco"), rs.getBoolean("ativo"), rs.getBigDecimal("custo"),
                rs.getBigDecimal("margem_valor"), rs.getBigDecimal("margem_percentual"),
                rs.getBoolean("abaixo_do_custo"), rs.getInt("ingredientes"));
    }
}
