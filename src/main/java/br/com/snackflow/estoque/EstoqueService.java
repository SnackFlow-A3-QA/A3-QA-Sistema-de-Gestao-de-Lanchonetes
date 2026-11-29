package br.com.snackflow.estoque;

import br.com.snackflow.common.ErrosDoBanco;
import br.com.snackflow.common.RegraNegocioException;
import br.com.snackflow.funcionario.UsuarioLogado;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Regras do estoque: cadastro de ingredientes, compra (com conversao de kg e L), perda, ajuste e extrato.
 *
 * <p>Toda movimentacao e um INSERT em movimentacoes_estoque; os triggers calculam saldo e custo medio.
 * A verificacao de saldo aqui existe para dar uma mensagem clara; o trigger continua sendo a barreira
 * final. Sem {@code @Transactional}: cada operacao e uma unica gravacao. As mensagens nao repetem SQL,
 * indices nem dados pessoais.
 */
@Service
class EstoqueService {

    static final String MENSAGEM_INGREDIENTE_NAO_ENCONTRADO = "Ingrediente não encontrado.";
    static final String MENSAGEM_INGREDIENTE_INATIVO = "Ingrediente inativo. Reative-o para movimentar o estoque.";
    static final String MENSAGEM_SELECIONE_INGREDIENTE = "Selecione o ingrediente.";
    static final String MENSAGEM_NOME_OBRIGATORIO = "Informe o nome.";
    static final String MENSAGEM_NOME_LONGO = "O nome deve ter no máximo 100 caracteres.";
    static final String MENSAGEM_NOME_DUPLICADO = "Já existe um ingrediente com este nome.";
    static final String MENSAGEM_UNIDADE_OBRIGATORIA = "Selecione a unidade.";
    static final String MENSAGEM_UNIDADE_BLOQUEADA =
            "A unidade não pode ser alterada porque o ingrediente já tem movimentações.";
    static final String MENSAGEM_MINIMO_VAZIO = "Informe o estoque mínimo.";
    static final String MENSAGEM_MINIMO_INVALIDO =
            "Informe um estoque mínimo entre 0 e 9.999.999,999, com até 3 casas decimais.";
    static final String MENSAGEM_NUMERO_INVALIDO = "Informe um número válido, por exemplo 12,5.";
    static final String MENSAGEM_QUANTIDADE_VAZIA = "Informe a quantidade.";
    static final String MENSAGEM_QUANTIDADE_POSITIVA = "A quantidade deve ser maior que zero.";
    static final String MENSAGEM_QUANTIDADE_CASAS = "A quantidade aceita até 3 casas decimais.";
    static final String MENSAGEM_QUANTIDADE_LIMITE = "A quantidade informada é grande demais.";
    static final String MENSAGEM_CUSTO_VAZIO = "Informe o custo.";
    static final String MENSAGEM_CUSTO_POSITIVO = "O custo deve ser maior que zero.";
    static final String MENSAGEM_CUSTO_CASAS = "O custo aceita até 4 casas decimais.";
    static final String MENSAGEM_CUSTO_LIMITE = "O custo informado é grande demais.";
    static final String MENSAGEM_CUSTO_BAIXO =
            "O custo informado é baixo demais para a unidade base do ingrediente.";
    static final String MENSAGEM_UNIDADE_COMPRA = "Esta unidade de compra não serve para o ingrediente: "
            + "use kg para ingredientes em gramas, L para ingredientes em mililitros e a unidade base nos demais casos.";
    static final String MENSAGEM_JUSTIFICATIVA = "Informe a justificativa.";
    static final String MENSAGEM_JUSTIFICATIVA_LONGA = "A justificativa deve ter no máximo 255 caracteres.";
    static final String MENSAGEM_OBSERVACAO_LONGA = "A observação deve ter no máximo 255 caracteres.";
    static final String MENSAGEM_SENTIDO = "Selecione o sentido do ajuste.";
    static final String MENSAGEM_SALDO_INSUFICIENTE = "Saldo insuficiente para esta saída.";
    static final String MENSAGEM_USUARIO = "Não foi possível identificar o funcionário logado.";

    private static final int CASAS_QUANTIDADE = 3;
    private static final int CASAS_CUSTO = 4;
    private static final int TAMANHO_NOME = 100;
    private static final int TAMANHO_TEXTO = 255;
    private static final BigDecimal QUANTIDADE_MAXIMA = new BigDecimal("9999999.999");
    private static final BigDecimal CUSTO_MAXIMO = new BigDecimal("99999999.9999");
    private static final String SQLSTATE_INTEGRIDADE = "23000";
    private static final int CODIGO_MYSQL_DUPLICADO = 1062;

    private final IngredienteRepository ingredientes;
    private final EstoqueRepository estoque;

    EstoqueService(IngredienteRepository ingredientes, EstoqueRepository estoque) {
        this.ingredientes = ingredientes;
        this.estoque = estoque;
    }

    // ---------------------------------------------------------------- consulta

    /** Todos os ingredientes com a situacao: sem estoque (saldo zero), baixo (menor que o minimo) ou normal. */
    List<LinhaEstoque> listar() {
        return estoque.listarIngredientes().stream()
                .map(i -> new LinhaEstoque(i.id(), i.nome(), i.unidade(), i.saldo(), i.estoqueMinimo(),
                        i.custoAtual(), i.valorEmEstoque(), i.ativo(),
                        SituacaoEstoque.de(i.saldo(), i.estoqueMinimo())))
                .toList();
    }

    /** Ingredientes ativos para os campos de selecao: id para "Nome (UNIDADE)". */
    Map<Integer, String> opcoesDeIngredientes() {
        Map<Integer, String> opcoes = new LinkedHashMap<>();
        estoque.listarIngredientes().stream()
                .filter(IngredienteEstoque::ativo)
                .forEach(i -> opcoes.put(i.id(), i.nome() + " (" + i.unidade().name() + ")"));
        return opcoes;
    }

    /** Os 200 registros mais recentes; idIngrediente nulo traz todos os ingredientes. */
    List<MovimentacaoExtrato> extrato(Integer idIngrediente) {
        return estoque.extrato(idIngrediente);
    }

    // ---------------------------------------------------- cadastro de ingredientes

    void cadastrarIngrediente(IngredienteForm form) {
        String nome = nomeObrigatorio(form.getNome());
        Unidade unidade = unidadeObrigatoria(form.getUnidade());
        BigDecimal minimo = estoqueMinimo(form.getEstoqueMinimo());
        verificarNomeLivre(nome, null);

        gravar(new Ingrediente(nome, unidade, minimo));
    }

    IngredienteForm formularioDe(Integer id) {
        Ingrediente ingrediente = buscarExistente(id);
        IngredienteForm form = new IngredienteForm();
        form.setNome(ingrediente.getNome());
        form.setUnidade(ingrediente.getUnidade());
        form.setEstoqueMinimo(ingrediente.getEstoqueMinimo().stripTrailingZeros().toPlainString());
        return form;
    }

    /** A unidade so muda se o ingrediente ainda nao tem movimentacoes. */
    void atualizarIngrediente(Integer id, IngredienteForm form) {
        String nome = nomeObrigatorio(form.getNome());
        Unidade unidade = unidadeObrigatoria(form.getUnidade());
        BigDecimal minimo = estoqueMinimo(form.getEstoqueMinimo());
        Ingrediente ingrediente = buscarExistente(id);
        verificarNomeLivre(nome, id);
        if (ingrediente.getUnidade() != unidade && estoque.temMovimentacoes(id)) {
            throw new RegraNegocioException(MENSAGEM_UNIDADE_BLOQUEADA);
        }

        ingrediente.atualizarDados(nome, unidade, minimo);
        gravar(ingrediente);
    }

    void alterarSituacao(Integer id, boolean ativo) {
        Ingrediente ingrediente = buscarExistente(id);
        ingrediente.setAtivo(ativo);
        gravar(ingrediente);
    }

    // ------------------------------------------------------------ movimentacoes

    /**
     * Compra: exige custo. Aceita kg (ingredientes em G) e L (ingredientes em ML) e converte antes de
     * gravar: quantidade x 1000 (3 casas) e custo / 1000 (4 casas), porque o custo gravado e por unidade base.
     */
    void registrarCompra(CompraForm form, UsuarioLogado usuario) {
        exigirUsuario(usuario);
        Integer idIngrediente = ingredienteSelecionado(form.getIdIngrediente());
        UnidadeCompra unidadeCompra = form.getUnidadeCompra() == null ? UnidadeCompra.BASE : form.getUnidadeCompra();
        BigDecimal quantidadeBase = quantidadeEmBase(form.getQuantidade(), unidadeCompra);
        BigDecimal custoBase = custoEmBase(form.getCustoUnitario(), unidadeCompra);
        String observacao = observacaoOpcional(form.getObservacao());
        IngredienteEstoque ingrediente = ingredienteAtivo(idIngrediente);
        if (!unidadeCompra.aceita(ingrediente.unidade())) {
            throw new RegraNegocioException(MENSAGEM_UNIDADE_COMPRA);
        }

        registrar(idIngrediente, usuario, TipoMovimentacao.ENTRADA, MotivoMovimentacao.COMPRA, quantidadeBase,
                custoBase, observacao);
    }

    /** Perda: SAIDA com motivo PERDA; justificativa obrigatoria e saldo suficiente. */
    void registrarPerda(MovimentacaoForm form, UsuarioLogado usuario) {
        movimentarComJustificativa(form, usuario, TipoMovimentacao.SAIDA, MotivoMovimentacao.PERDA);
    }

    /** Ajuste: ENTRADA ou SAIDA com motivo AJUSTE; justificativa obrigatoria. Corrige erros sem UPDATE. */
    void registrarAjuste(AjusteForm form, UsuarioLogado usuario) {
        if (form.getTipo() == null) {
            throw new RegraNegocioException(MENSAGEM_SENTIDO);
        }
        movimentarComJustificativa(form, usuario, form.getTipo(), MotivoMovimentacao.AJUSTE);
    }

    private void movimentarComJustificativa(MovimentacaoForm form, UsuarioLogado usuario, TipoMovimentacao tipo,
                                            MotivoMovimentacao motivo) {
        exigirUsuario(usuario);
        Integer idIngrediente = ingredienteSelecionado(form.getIdIngrediente());
        String justificativa = justificativaObrigatoria(form.getJustificativa());
        BigDecimal quantidade = quantidadeEmBase(form.getQuantidade(), UnidadeCompra.BASE);
        IngredienteEstoque ingrediente = ingredienteAtivo(idIngrediente);
        if (tipo == TipoMovimentacao.SAIDA && ingrediente.saldo().compareTo(quantidade) < 0) {
            throw new RegraNegocioException(MENSAGEM_SALDO_INSUFICIENTE + " Saldo atual: "
                    + ingrediente.saldo().stripTrailingZeros().toPlainString() + " " + ingrediente.unidade().name()
                    + ".");
        }

        registrar(idIngrediente, usuario, tipo, motivo, quantidade, null, justificativa);
    }

    private void registrar(Integer idIngrediente, UsuarioLogado usuario, TipoMovimentacao tipo,
                           MotivoMovimentacao motivo, BigDecimal quantidade, BigDecimal custoUnitario,
                           String observacao) {
        try {
            estoque.registrarMovimentacao(idIngrediente, usuario.getId(), tipo, motivo, quantidade, custoUnitario,
                    observacao);
        } catch (DataAccessException erro) {
            throw ErrosDoBanco.converter(erro);
        }
    }

    // --------------------------------------------------------------- validacoes

    private static void exigirUsuario(UsuarioLogado usuario) {
        if (usuario == null || usuario.getId() == null) {
            throw new RegraNegocioException(MENSAGEM_USUARIO);
        }
    }

    private static Integer ingredienteSelecionado(Integer id) {
        if (id == null) {
            throw new RegraNegocioException(MENSAGEM_SELECIONE_INGREDIENTE);
        }
        return id;
    }

    private IngredienteEstoque ingredienteAtivo(Integer id) {
        IngredienteEstoque ingrediente = estoque.buscarIngrediente(id)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_INGREDIENTE_NAO_ENCONTRADO));
        if (!ingrediente.ativo()) {
            throw new RegraNegocioException(MENSAGEM_INGREDIENTE_INATIVO);
        }
        return ingrediente;
    }

    private Ingrediente buscarExistente(Integer id) {
        if (id == null) {
            throw new RegraNegocioException(MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
        }
        return ingredientes.findById(id)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_INGREDIENTE_NAO_ENCONTRADO));
    }

    private static String nomeObrigatorio(String valor) {
        String nome = valor == null ? "" : valor.trim().replaceAll("\\s+", " ");
        if (nome.isEmpty()) {
            throw new RegraNegocioException(MENSAGEM_NOME_OBRIGATORIO);
        }
        if (nome.length() > TAMANHO_NOME) {
            throw new RegraNegocioException(MENSAGEM_NOME_LONGO);
        }
        return nome;
    }

    private static Unidade unidadeObrigatoria(Unidade unidade) {
        if (unidade == null) {
            throw new RegraNegocioException(MENSAGEM_UNIDADE_OBRIGATORIA);
        }
        return unidade;
    }

    private static BigDecimal estoqueMinimo(String texto) {
        BigDecimal minimo = numero(texto, MENSAGEM_MINIMO_VAZIO);
        if (minimo.signum() < 0 || minimo.stripTrailingZeros().scale() > CASAS_QUANTIDADE
                || minimo.compareTo(QUANTIDADE_MAXIMA) > 0) {
            throw new RegraNegocioException(MENSAGEM_MINIMO_INVALIDO);
        }
        return minimo.setScale(CASAS_QUANTIDADE, RoundingMode.HALF_UP);
    }

    /** O nome e unico; a comparacao do banco ignora maiusculas e acentos (o proprio ingrediente e ignorado). */
    private void verificarNomeLivre(String nome, Integer idDoProprio) {
        boolean repetido = ingredientes.findByNome(nome)
                .filter(outro -> idDoProprio == null || !idDoProprio.equals(outro.getId()))
                .isPresent();
        if (repetido) {
            throw new RegraNegocioException(MENSAGEM_NOME_DUPLICADO);
        }
    }

    private static BigDecimal numero(String texto, String mensagemVazio) {
        if (texto == null || texto.isBlank()) {
            throw new RegraNegocioException(mensagemVazio);
        }
        BigDecimal valor = NumerosBr.ler(texto);
        if (valor == null) {
            throw new RegraNegocioException(MENSAGEM_NUMERO_INVALIDO);
        }
        return valor;
    }

    /** Quantidade maior que zero, ate 3 casas, convertida para a unidade base (3 casas) e dentro do limite. */
    private static BigDecimal quantidadeEmBase(String texto, UnidadeCompra unidadeCompra) {
        BigDecimal quantidade = numero(texto, MENSAGEM_QUANTIDADE_VAZIA);
        if (quantidade.signum() <= 0) {
            throw new RegraNegocioException(MENSAGEM_QUANTIDADE_POSITIVA);
        }
        if (quantidade.stripTrailingZeros().scale() > CASAS_QUANTIDADE) {
            throw new RegraNegocioException(MENSAGEM_QUANTIDADE_CASAS);
        }
        BigDecimal base = quantidade.multiply(unidadeCompra.getFator()).setScale(CASAS_QUANTIDADE, RoundingMode.HALF_UP);
        if (base.compareTo(QUANTIDADE_MAXIMA) > 0) {
            throw new RegraNegocioException(MENSAGEM_QUANTIDADE_LIMITE);
        }
        return base;
    }

    /** Custo maior que zero, ate 4 casas, dividido pelo fator da unidade de compra (4 casas, HALF_UP). */
    private static BigDecimal custoEmBase(String texto, UnidadeCompra unidadeCompra) {
        BigDecimal custo = numero(texto, MENSAGEM_CUSTO_VAZIO);
        if (custo.signum() <= 0) {
            throw new RegraNegocioException(MENSAGEM_CUSTO_POSITIVO);
        }
        if (custo.stripTrailingZeros().scale() > CASAS_CUSTO) {
            throw new RegraNegocioException(MENSAGEM_CUSTO_CASAS);
        }
        BigDecimal base = custo.divide(unidadeCompra.getFator(), CASAS_CUSTO, RoundingMode.HALF_UP);
        if (base.signum() <= 0) {
            throw new RegraNegocioException(MENSAGEM_CUSTO_BAIXO);
        }
        if (base.compareTo(CUSTO_MAXIMO) > 0) {
            throw new RegraNegocioException(MENSAGEM_CUSTO_LIMITE);
        }
        return base;
    }

    private static String justificativaObrigatoria(String valor) {
        String texto = valor == null ? "" : valor.trim();
        if (texto.isEmpty()) {
            throw new RegraNegocioException(MENSAGEM_JUSTIFICATIVA);
        }
        if (texto.length() > TAMANHO_TEXTO) {
            throw new RegraNegocioException(MENSAGEM_JUSTIFICATIVA_LONGA);
        }
        return texto;
    }

    private static String observacaoOpcional(String valor) {
        String texto = valor == null ? "" : valor.trim();
        if (texto.isEmpty()) {
            return null;
        }
        if (texto.length() > TAMANHO_TEXTO) {
            throw new RegraNegocioException(MENSAGEM_OBSERVACAO_LONGA);
        }
        return texto;
    }

    // ----------------------------------------------------------------- gravacao

    private void gravar(Ingrediente ingrediente) {
        try {
            ingredientes.saveAndFlush(ingrediente);
        } catch (DataIntegrityViolationException erro) {
            if (erro instanceof DuplicateKeyException || violouUnicidade(erro)) {
                throw new RegraNegocioException(MENSAGEM_NOME_DUPLICADO, erro);
            }
            throw ErrosDoBanco.converter(erro);
        } catch (DataAccessException erro) {
            throw ErrosDoBanco.converter(erro);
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
}
