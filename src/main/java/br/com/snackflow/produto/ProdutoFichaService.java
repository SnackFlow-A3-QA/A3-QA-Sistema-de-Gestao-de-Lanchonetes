package br.com.snackflow.produto;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Regras da ficha tecnica e das opcoes do produto (ADMIN).
 *
 * <p>Ficha: so ingredientes ativos, quantidade maior que zero. Opcoes: ADICIONAL exige quantidade
 * (e aceita preco); REMOVER so vale para ingrediente que esta na receita e nao tem quantidade nem
 * preco. Opcao nao e excluida (pedidos antigos apontam para ela): e inativada. Sem
 * {@code @Transactional}: as verificacoes previas nao sao atomicas, entao a corrida nos indices
 * unicos e tratada no {@code catch} da gravacao.
 */
@Service
class ProdutoFichaService {

    static final String MENSAGEM_PRODUTO_NAO_ENCONTRADO = "Produto não encontrado.";
    static final String MENSAGEM_INGREDIENTE_OBRIGATORIO = "Selecione o ingrediente.";
    static final String MENSAGEM_INGREDIENTE_NAO_ENCONTRADO = "Ingrediente não encontrado.";
    static final String MENSAGEM_INGREDIENTE_INATIVO = "Só ingredientes ativos podem ser usados. Escolha outro.";
    static final String MENSAGEM_QUANTIDADE_OBRIGATORIA = "Informe a quantidade.";
    static final String MENSAGEM_QUANTIDADE_INVALIDA = "Informe uma quantidade válida, por exemplo 150 ou 0,5.";
    static final String MENSAGEM_QUANTIDADE_ZERO = "A quantidade deve ser maior que zero.";
    static final String MENSAGEM_QUANTIDADE_CASAS = "A quantidade deve ter no máximo três casas decimais.";
    static final String MENSAGEM_QUANTIDADE_ALTA = "A quantidade informada é muito alta.";
    static final String MENSAGEM_JA_NA_RECEITA = "Este ingrediente já está na receita.";
    static final String MENSAGEM_FORA_DA_RECEITA = "Este ingrediente não está na receita do produto.";
    static final String MENSAGEM_REMOVER_ATIVA = "Inative a opção REMOVER deste ingrediente antes de tirá-lo da receita.";
    static final String MENSAGEM_TIPO_INVALIDO = "Selecione o tipo da opção.";
    static final String MENSAGEM_NOME_OPCAO_OBRIGATORIO = "Informe o nome da opção.";
    static final String MENSAGEM_NOME_OPCAO_LONGO = "Nome da opção muito longo.";
    static final String MENSAGEM_ADICIONAL_EXIGE_QUANTIDADE = "A opção ADICIONAL exige a quantidade.";
    static final String MENSAGEM_REMOVER_SEM_VALORES = "A opção REMOVER não tem quantidade nem preço.";
    static final String MENSAGEM_PRECO_INVALIDO = "Informe um preço válido, por exemplo 2,50.";
    static final String MENSAGEM_PRECO_NEGATIVO = "O preço adicional não pode ser negativo.";
    static final String MENSAGEM_PRECO_CASAS = "O preço deve ter no máximo duas casas decimais.";
    static final String MENSAGEM_PRECO_ALTO = "O preço informado é muito alto.";
    static final String MENSAGEM_OPCAO_DUPLICADA =
            "Já existe uma opção deste tipo para este ingrediente (ela pode estar inativa).";
    static final String MENSAGEM_OPCAO_NAO_ENCONTRADA = "Opção não encontrada.";
    static final String MENSAGEM_REATIVAR_REMOVER =
            "O ingrediente não está mais na receita. Adicione-o à receita antes de reativar esta opção.";

    private static final int CASAS_QUANTIDADE = 3;
    private static final int DIGITOS_INTEIROS_QUANTIDADE = 7;
    private static final int CASAS_PRECO = 2;
    private static final int DIGITOS_INTEIROS_PRECO = 8;
    private static final int TAMANHO_NOME_OPCAO = 60;

    private final ProdutoRepository produtos;
    private final ProdutoFichaRepository ficha;

    ProdutoFichaService(ProdutoRepository produtos, ProdutoFichaRepository ficha) {
        this.produtos = produtos;
        this.ficha = ficha;
    }

    // ---------- consultas ----------

    List<ItemFicha> receita(Integer idProduto) {
        garantirProduto(idProduto);
        return ficha.receita(idProduto);
    }

    List<OpcaoProduto> opcoes(Integer idProduto) {
        garantirProduto(idProduto);
        return ficha.opcoes(idProduto);
    }

    /** Ingredientes ativos para o campo de selecao (id para "nome (unidade)"). */
    Map<Integer, String> ingredientesParaSelecao() {
        Map<Integer, String> opcoes = new LinkedHashMap<>();
        for (IngredienteFicha ingrediente : ficha.ingredientesAtivos()) {
            opcoes.put(ingrediente.id(), ingrediente.nome() + " (" + ingrediente.unidade() + ")");
        }
        return opcoes;
    }

    // ---------- ficha tecnica ----------

    /** Inclui o ingrediente na receita ou, se ele ja estiver, atualiza a quantidade. */
    void salvarItem(Integer idProduto, FichaForm form) {
        garantirProduto(idProduto);
        Integer idIngrediente = ingredienteObrigatorio(form.getIdIngrediente());
        BigDecimal quantidade = quantidadeValida(form.getQuantidade());
        exigirIngredienteAtivo(idIngrediente);
        if (ficha.itemExiste(idProduto, idIngrediente)) {
            ficha.atualizarItem(idProduto, idIngrediente, quantidade);
            return;
        }
        try {
            ficha.inserirItem(idProduto, idIngrediente, quantidade);
        } catch (DuplicateKeyException corrida) {
            throw new RegraNegocioException(MENSAGEM_JA_NA_RECEITA, corrida);
        }
    }

    /** Tira o ingrediente da receita. Recusa se ainda houver opcao REMOVER ativa para ele. */
    void removerItem(Integer idProduto, Integer idIngrediente) {
        garantirProduto(idProduto);
        if (ficha.existeRemoverAtiva(idProduto, idIngrediente)) {
            throw new RegraNegocioException(MENSAGEM_REMOVER_ATIVA);
        }
        if (ficha.removerItem(idProduto, idIngrediente) == 0) {
            throw new RegraNegocioException(MENSAGEM_FORA_DA_RECEITA);
        }
    }

    // ---------- opcoes ----------

    void adicionarOpcao(Integer idProduto, OpcaoForm form) {
        garantirProduto(idProduto);
        String tipo = tipoValido(form.getTipo());
        String nome = nomeDaOpcao(form.getNome());
        Integer idIngrediente = ingredienteObrigatorio(form.getIdIngrediente());
        BigDecimal quantidade = null;
        BigDecimal preco = BigDecimal.ZERO.setScale(CASAS_PRECO);
        if (OpcaoProduto.TIPO_ADICIONAL.equals(tipo)) {
            quantidade = quantidadeDoAdicional(form.getQuantidade());
            preco = precoAdicional(form.getPrecoAdicional());
            exigirIngredienteAtivo(idIngrediente);
        } else {
            exigirRemoverSemValores(form);
            exigirNaReceita(idProduto, idIngrediente);
        }
        if (ficha.opcaoExiste(idProduto, tipo, idIngrediente)) {
            throw new RegraNegocioException(MENSAGEM_OPCAO_DUPLICADA);
        }
        try {
            ficha.inserirOpcao(idProduto, tipo, nome, idIngrediente, quantidade, preco);
        } catch (DuplicateKeyException corrida) {
            throw new RegraNegocioException(MENSAGEM_OPCAO_DUPLICADA, corrida);
        }
    }

    /** Ativa ou inativa a opcao. Reativar uma REMOVER exige o ingrediente ainda na receita. */
    void alterarSituacaoOpcao(Integer idProduto, Integer idOpcao, boolean ativo) {
        garantirProduto(idProduto);
        OpcaoProduto opcao = ficha.buscarOpcao(idProduto, idOpcao)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_OPCAO_NAO_ENCONTRADA));
        if (ativo && OpcaoProduto.TIPO_REMOVER.equals(opcao.tipo())) {
            exigirNaReceitaParaReativar(idProduto, opcao.idIngrediente());
        }
        ficha.alterarSituacaoOpcao(idProduto, idOpcao, ativo);
    }

    // ---------- validacoes ----------

    private void garantirProduto(Integer idProduto) {
        if (idProduto == null || !produtos.existsById(idProduto)) {
            throw new RegraNegocioException(MENSAGEM_PRODUTO_NAO_ENCONTRADO);
        }
    }

    private static Integer ingredienteObrigatorio(Integer idIngrediente) {
        if (idIngrediente == null) {
            throw new RegraNegocioException(MENSAGEM_INGREDIENTE_OBRIGATORIO);
        }
        return idIngrediente;
    }

    private void exigirIngredienteAtivo(Integer idIngrediente) {
        IngredienteFicha ingrediente = ficha.buscarIngrediente(idIngrediente)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_INGREDIENTE_NAO_ENCONTRADO));
        if (!ingrediente.ativo()) {
            throw new RegraNegocioException(MENSAGEM_INGREDIENTE_INATIVO);
        }
    }

    private void exigirNaReceita(Integer idProduto, Integer idIngrediente) {
        if (!ficha.itemExiste(idProduto, idIngrediente)) {
            throw new RegraNegocioException(MENSAGEM_FORA_DA_RECEITA);
        }
    }

    private void exigirNaReceitaParaReativar(Integer idProduto, Integer idIngrediente) {
        if (!ficha.itemExiste(idProduto, idIngrediente)) {
            throw new RegraNegocioException(MENSAGEM_REATIVAR_REMOVER);
        }
    }

    private static String tipoValido(String informado) {
        if (OpcaoProduto.TIPO_ADICIONAL.equals(informado) || OpcaoProduto.TIPO_REMOVER.equals(informado)) {
            return informado;
        }
        throw new RegraNegocioException(MENSAGEM_TIPO_INVALIDO);
    }

    private static String nomeDaOpcao(String informado) {
        String nome = informado == null ? "" : informado.trim().replaceAll("\\s+", " ");
        if (nome.isEmpty()) {
            throw new RegraNegocioException(MENSAGEM_NOME_OPCAO_OBRIGATORIO);
        }
        if (nome.length() > TAMANHO_NOME_OPCAO) {
            throw new RegraNegocioException(MENSAGEM_NOME_OPCAO_LONGO);
        }
        return nome;
    }

    private static BigDecimal quantidadeDoAdicional(String informada) {
        if (informada == null || informada.isBlank()) {
            throw new RegraNegocioException(MENSAGEM_ADICIONAL_EXIGE_QUANTIDADE);
        }
        return quantidadeValida(informada);
    }

    private static void exigirRemoverSemValores(OpcaoForm form) {
        boolean temQuantidade = form.getQuantidade() != null && !form.getQuantidade().isBlank();
        boolean temPreco = form.getPrecoAdicional() != null && !form.getPrecoAdicional().isBlank();
        if (temQuantidade || temPreco) {
            throw new RegraNegocioException(MENSAGEM_REMOVER_SEM_VALORES);
        }
    }

    private static BigDecimal quantidadeValida(String informada) {
        if (informada == null || informada.isBlank()) {
            throw new RegraNegocioException(MENSAGEM_QUANTIDADE_OBRIGATORIA);
        }
        BigDecimal quantidade = Numeros.ler(informada)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_QUANTIDADE_INVALIDA));
        if (quantidade.signum() <= 0) {
            throw new RegraNegocioException(MENSAGEM_QUANTIDADE_ZERO);
        }
        if (!Numeros.casasAte(quantidade, CASAS_QUANTIDADE)) {
            throw new RegraNegocioException(MENSAGEM_QUANTIDADE_CASAS);
        }
        if (!Numeros.digitosInteirosAte(quantidade, DIGITOS_INTEIROS_QUANTIDADE)) {
            throw new RegraNegocioException(MENSAGEM_QUANTIDADE_ALTA);
        }
        return quantidade.setScale(CASAS_QUANTIDADE);
    }

    /** Preco em branco vale zero (adicional sem custo para o cliente). */
    private static BigDecimal precoAdicional(String informado) {
        if (informado == null || informado.isBlank()) {
            return BigDecimal.ZERO.setScale(CASAS_PRECO);
        }
        BigDecimal preco = Numeros.ler(informado)
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_PRECO_INVALIDO));
        if (preco.signum() < 0) {
            throw new RegraNegocioException(MENSAGEM_PRECO_NEGATIVO);
        }
        if (!Numeros.casasAte(preco, CASAS_PRECO)) {
            throw new RegraNegocioException(MENSAGEM_PRECO_CASAS);
        }
        if (!Numeros.digitosInteirosAte(preco, DIGITOS_INTEIROS_PRECO)) {
            throw new RegraNegocioException(MENSAGEM_PRECO_ALTO);
        }
        return preco.setScale(CASAS_PRECO);
    }
}
