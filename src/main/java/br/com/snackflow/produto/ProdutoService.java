package br.com.snackflow.produto;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Regras do cadastro de produtos (ADMIN): nome unico, preco nao negativo, categoria escolhida entre
 * as existentes e inativacao que preserva o historico.
 *
 * <p>Sem {@code @Transactional}: a verificacao de nome e a gravacao nao sao atomicas, entao a corrida
 * no indice unico {@code uk_produtos_nome} e tratada no {@code catch} da gravacao. As mensagens nao
 * repetem o nome digitado.
 */
@Service
class ProdutoService {

    static final String MENSAGEM_NAO_ENCONTRADO = "Produto não encontrado.";
    static final String MENSAGEM_NOME_OBRIGATORIO = "Informe o nome do produto.";
    static final String MENSAGEM_NOME_DUPLICADO = "Já existe um produto com este nome.";
    static final String MENSAGEM_CATEGORIA_OBRIGATORIA = "Selecione a categoria.";
    static final String MENSAGEM_CATEGORIA_INEXISTENTE = "Categoria não encontrada.";
    static final String MENSAGEM_PRECO_OBRIGATORIO = "Informe o preço.";
    static final String MENSAGEM_PRECO_INVALIDO = "Informe um preço válido, por exemplo 25,90.";
    static final String MENSAGEM_PRECO_NEGATIVO = "O preço não pode ser negativo.";
    static final String MENSAGEM_PRECO_CASAS = "O preço deve ter no máximo duas casas decimais.";
    static final String MENSAGEM_PRECO_ALTO = "O preço informado é muito alto.";

    private static final int CASAS_DO_PRECO = 2;
    private static final int DIGITOS_INTEIROS_DO_PRECO = 8;
    private static final String SQLSTATE_INTEGRIDADE = "23000";
    private static final int CODIGO_MYSQL_DUPLICADO = 1062;

    private final ProdutoRepository repositorio;
    private final CategoriaRepository categorias;
    private final ProdutoCustoRepository custos;

    ProdutoService(ProdutoRepository repositorio, CategoriaRepository categorias, ProdutoCustoRepository custos) {
        this.repositorio = repositorio;
        this.categorias = categorias;
        this.custos = custos;
    }

    /** Todos os produtos (ativos e inativos), com custo e margem da view. */
    List<ProdutoLinha> listar() {
        return custos.listar();
    }

    /** Um produto com custo e margem (cabecalho da ficha tecnica e das opcoes). */
    ProdutoLinha detalhe(Integer id) {
        return custos.buscar(id).orElseThrow(() -> new RegraNegocioException(MENSAGEM_NAO_ENCONTRADO));
    }

    /** Categorias para o campo de selecao (id para nome), em ordem alfabetica. */
    Map<Integer, String> categoriasParaSelecao() {
        Map<Integer, String> opcoes = new LinkedHashMap<>();
        for (Categoria categoria : categorias.findAll(Sort.by("nome"))) {
            opcoes.put(categoria.getId(), categoria.getNome());
        }
        return opcoes;
    }

    ProdutoForm formularioDe(Integer id) {
        Produto produto = buscarExistente(id);
        ProdutoForm form = new ProdutoForm();
        form.setNome(produto.getNome());
        form.setDescricao(produto.getDescricao());
        form.setIdCategoria(produto.getIdCategoria());
        form.setPreco(Numeros.formatar(produto.getPreco(), CASAS_DO_PRECO));
        return form;
    }

    /** Cadastra e devolve o id do novo produto. O produto nasce ativo e sem receita (nao vendavel). */
    Integer cadastrar(ProdutoForm form) {
        DadosProduto dados = validar(form, null);
        Produto produto = gravar(new Produto(dados.nome(), dados.descricao(), dados.idCategoria(), dados.preco()));
        return produto.getId();
    }

    void atualizar(Integer id, ProdutoForm form) {
        Produto produto = buscarExistente(id);
        DadosProduto dados = validar(form, id);
        produto.atualizarDados(dados.nome(), dados.descricao(), dados.idCategoria(), dados.preco());
        gravar(produto);
    }

    /** Ativa ou inativa. Nunca exclui: o historico de pedidos continua apontando para o produto. */
    void alterarSituacao(Integer id, boolean ativo) {
        Produto produto = buscarExistente(id);
        produto.setAtivo(ativo);
        gravar(produto);
    }

    private Produto buscarExistente(Integer id) {
        return repositorio.findById(id).orElseThrow(() -> new RegraNegocioException(MENSAGEM_NAO_ENCONTRADO));
    }

    /** Valida primeiro o que nao precisa do banco; depois a categoria e a unicidade do nome. */
    private DadosProduto validar(ProdutoForm form, Integer idDoProprio) {
        String nome = nomeObrigatorio(form.getNome());
        String descricao = descricaoOpcional(form.getDescricao());
        Integer idCategoria = form.getIdCategoria();
        if (idCategoria == null) {
            throw new RegraNegocioException(MENSAGEM_CATEGORIA_OBRIGATORIA);
        }
        BigDecimal preco = precoValido(form.getPreco());
        if (!categorias.existsById(idCategoria)) {
            throw new RegraNegocioException(MENSAGEM_CATEGORIA_INEXISTENTE);
        }
        boolean repetido = idDoProprio == null
                ? repositorio.existsByNome(nome)
                : repositorio.existsByNomeAndIdNot(nome, idDoProprio);
        if (repetido) {
            throw new RegraNegocioException(MENSAGEM_NOME_DUPLICADO);
        }
        return new DadosProduto(nome, descricao, idCategoria, preco);
    }

    private static String nomeObrigatorio(String informado) {
        String nome = informado == null ? "" : informado.trim().replaceAll("\\s+", " ");
        if (nome.isEmpty()) {
            throw new RegraNegocioException(MENSAGEM_NOME_OBRIGATORIO);
        }
        return nome;
    }

    private static String descricaoOpcional(String informada) {
        String descricao = informada == null ? "" : informada.trim();
        return descricao.isEmpty() ? null : descricao;
    }

    private static BigDecimal precoValido(String informado) {
        if (informado == null || informado.isBlank()) {
            throw new RegraNegocioException(MENSAGEM_PRECO_OBRIGATORIO);
        }
        BigDecimal preco = Numeros.ler(informado)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_PRECO_INVALIDO));
        if (preco.signum() < 0) {
            throw new RegraNegocioException(MENSAGEM_PRECO_NEGATIVO);
        }
        if (!Numeros.casasAte(preco, CASAS_DO_PRECO)) {
            throw new RegraNegocioException(MENSAGEM_PRECO_CASAS);
        }
        if (!Numeros.digitosInteirosAte(preco, DIGITOS_INTEIROS_DO_PRECO)) {
            throw new RegraNegocioException(MENSAGEM_PRECO_ALTO);
        }
        return preco.setScale(CASAS_DO_PRECO);
    }

    private Produto gravar(Produto produto) {
        try {
            return repositorio.saveAndFlush(produto);
        } catch (DataIntegrityViolationException erro) {
            if (erro instanceof DuplicateKeyException || violouUnicidade(erro)) {
                throw new RegraNegocioException(MENSAGEM_NOME_DUPLICADO, erro);
            }
            throw erro;
        }
    }

    private static boolean violouUnicidade(Throwable erro) {
        Throwable atual = erro;
        while (atual != null) {
            if (atual instanceof SQLException sql && SQLSTATE_INTEGRIDADE.equals(sql.getSQLState())
                    && sql.getErrorCode() == CODIGO_MYSQL_DUPLICADO) {
                return true;
            }
            atual = atual.getCause() == atual ? null : atual.getCause();
        }
        return false;
    }

    /** Dados ja normalizados e validados, prontos para gravar. */
    private record DadosProduto(String nome, String descricao, Integer idCategoria, BigDecimal preco) {
    }
}
