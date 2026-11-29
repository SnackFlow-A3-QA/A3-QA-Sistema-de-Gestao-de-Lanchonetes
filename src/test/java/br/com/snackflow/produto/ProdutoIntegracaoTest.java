package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.common.RegraNegocioException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de produtos e view vw_produtos_custo com o MySQL real (Testcontainers). Cada teste cria
 * a propria categoria, ingrediente e produtos com nomes unicos e e desfeito ao final
 * (@Transactional); nao usa a procedure, nao depende dos dados de exemplo e so verifica o que criou.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProdutoIntegracaoTest {

    @Autowired
    private ProdutoService servico;

    @Autowired
    private ProdutoRepository repositorio;

    @Autowired
    private CategoriaRepository categorias;

    @Autowired
    private ProdutoCustoRepository custos;

    @Autowired
    private JdbcTemplate jdbc;

    private String sufixo() {
        return "-" + System.nanoTime();
    }

    private ProdutoForm form(String nome, Integer idCategoria, String preco) {
        ProdutoForm form = new ProdutoForm();
        form.setNome(nome);
        form.setDescricao("descricao de teste");
        form.setIdCategoria(idCategoria);
        form.setPreco(preco);
        return form;
    }

    private Integer criarCategoria(String nome) {
        jdbc.update("INSERT INTO categorias (nome) VALUES (?)", nome);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    /** Ingrediente em gramas com custo unitario fixo (a tabela nao tem trigger de escrita). */
    private Integer criarIngrediente(String nome, String custoUnitario) {
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, saldo_atual, custo_atual) "
                + "VALUES (?, 'G', 0, 1000, ?)", nome, custoUnitario);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    private void adicionarNaReceita(Integer idProduto, Integer idIngrediente, String quantidade) {
        jdbc.update("INSERT INTO produto_ingredientes (id_produto, id_ingrediente, quantidade) VALUES (?, ?, ?)",
                idProduto, idIngrediente, quantidade);
    }

    private ProdutoLinha linhaDe(Integer idProduto) {
        List<ProdutoLinha> encontradas = servico.listar().stream().filter(l -> l.id().equals(idProduto)).toList();
        assertThat(encontradas).hasSize(1);
        return encontradas.get(0);
    }

    @Test
    void deveCadastrarEListarComCustoEMargemDaView() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, "2.0000");

        Integer id = servico.cadastrar(form("prod-it" + sufixo, categoria, "10,00"));
        adicionarNaReceita(id, ingrediente, "3.000");

        ProdutoLinha linha = linhaDe(id);
        assertThat(linha.nome()).isEqualTo("prod-it" + sufixo);
        assertThat(linha.categoria()).isEqualTo("cat-it" + sufixo);
        assertThat(linha.ativo()).isTrue();
        assertThat(linha.ingredientes()).isEqualTo(1);
        assertThat(linha.semReceita()).isFalse();
        assertThat(linha.vendavel()).isTrue();
        assertThat(linha.preco()).isEqualByComparingTo("10.00");
        assertThat(linha.custo()).isEqualByComparingTo("6.00");
        assertThat(linha.margemValor()).isEqualByComparingTo("4.00");
        assertThat(linha.margemPercentual()).isEqualByComparingTo("40.0");
        assertThat(linha.abaixoDoCusto()).isFalse();
    }

    @Test
    void deveDetalharUmProdutoPelaViewERecusarOInexistente() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        Integer id = servico.cadastrar(form("prod-it" + sufixo, categoria, "10,00"));

        ProdutoLinha linha = servico.detalhe(id);

        assertThat(linha.id()).isEqualTo(id);
        assertThat(linha.nome()).isEqualTo("prod-it" + sufixo);
        assertThat(linha.categoria()).isEqualTo("cat-it" + sufixo);
        assertThatThrownBy(() -> servico.detalhe(Integer.MAX_VALUE))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);
    }

    @Test
    void deveSinalizarProdutoAbaixoDoCusto() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        Integer ingrediente = criarIngrediente("ing-it" + sufixo, "2.0000");

        Integer id = servico.cadastrar(form("prod-it" + sufixo, categoria, "5,00"));
        adicionarNaReceita(id, ingrediente, "3.000");

        ProdutoLinha linha = linhaDe(id);
        assertThat(linha.custo()).isEqualByComparingTo("6.00");
        assertThat(linha.margemValor()).isEqualByComparingTo("-1.00");
        assertThat(linha.margemPercentual()).isEqualByComparingTo("-20.0");
        assertThat(linha.abaixoDoCusto()).isTrue();
    }

    @Test
    void deveSinalizarProdutoSemReceitaEAceitarMargemPercentualNula() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);

        Integer id = servico.cadastrar(form("prod-it" + sufixo, categoria, "0"));

        ProdutoLinha linha = linhaDe(id);
        assertThat(linha.ingredientes()).isZero();
        assertThat(linha.semReceita()).isTrue();
        assertThat(linha.vendavel()).isFalse();
        assertThat(linha.preco()).isEqualByComparingTo("0.00");
        assertThat(linha.custo()).isEqualByComparingTo("0.00");
        assertThat(linha.margemPercentual()).isNull();
    }

    @Test
    void deveRecusarNomeRepetidoSemDiferenciarMaiusculas() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        String nome = "prod-it" + sufixo;
        servico.cadastrar(form(nome, categoria, "10"));

        assertThatThrownBy(() -> servico.cadastrar(form(nome.toUpperCase(Locale.ROOT), categoria, "12")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_DUPLICADO);
    }

    @Test
    void deveConverterCorridaDoIndiceUnicoRealEmRegraDeNegocio() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        String nome = "prod-it" + sufixo;
        servico.cadastrar(form(nome, categoria, "10"));
        // simula a corrida: a verificacao previa nao enxerga o produto, quem barra e o indice do banco
        ProdutoRepository semVerificacao = mock(ProdutoRepository.class, delegatesTo(repositorio));
        doReturn(false).when(semVerificacao).existsByNome(anyString());
        ProdutoService comCorrida = new ProdutoService(semVerificacao, categorias, custos);

        assertThatThrownBy(() -> comCorrida.cadastrar(form(nome, categoria, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_DUPLICADO)
                .hasCauseInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deveRecusarCategoriaInexistenteSemGravar() {
        String nome = "prod-it" + sufixo();

        assertThatThrownBy(() -> servico.cadastrar(form(nome, Integer.MAX_VALUE, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_CATEGORIA_INEXISTENTE);
        assertThat(repositorio.existsByNome(nome)).isFalse();
    }

    @Test
    void deveAtualizarOProdutoMantendoOProprioNome() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        String nome = "prod-it" + sufixo;
        Integer id = servico.cadastrar(form(nome, categoria, "10"));

        servico.atualizar(id, form(nome, categoria, "12,50"));

        ProdutoLinha linha = linhaDe(id);
        assertThat(linha.nome()).isEqualTo(nome);
        assertThat(linha.preco()).isEqualByComparingTo("12.50");
        assertThat(servico.formularioDe(id).getPreco()).isEqualTo("12,50");
    }

    @Test
    void deveRecusarAtualizarParaONomeDeOutroProduto() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        servico.cadastrar(form("prod-it-a" + sufixo, categoria, "10"));
        Integer idB = servico.cadastrar(form("prod-it-b" + sufixo, categoria, "10"));

        assertThatThrownBy(() -> servico.atualizar(idB, form("prod-it-a" + sufixo, categoria, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_DUPLICADO);
    }

    @Test
    void deveInativarEReativarSemPerderOProduto() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);
        Integer id = servico.cadastrar(form("prod-it" + sufixo, categoria, "10"));

        servico.alterarSituacao(id, false);
        assertThat(linhaDe(id).ativo()).isFalse();
        assertThat(repositorio.existsById(id)).isTrue();

        servico.alterarSituacao(id, true);
        assertThat(linhaDe(id).ativo()).isTrue();
    }

    @Test
    void deveListarAsCategoriasCriadasPeloTeste() {
        String sufixo = sufixo();
        Integer categoria = criarCategoria("cat-it" + sufixo);

        Map<Integer, String> opcoes = servico.categoriasParaSelecao();

        assertThat(opcoes).containsEntry(categoria, "cat-it" + sufixo);
    }
}
