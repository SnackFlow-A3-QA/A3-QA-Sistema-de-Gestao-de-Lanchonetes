package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

@ExtendWith(MockitoExtension.class)
class ProdutoFichaServiceTest {

    private static final Integer PRODUTO = 7;
    private static final Integer INGREDIENTE = 3;

    @Mock
    private ProdutoRepository produtos;

    @Mock
    private ProdutoFichaRepository ficha;

    @InjectMocks
    private ProdutoFichaService servico;

    private void produtoExiste() {
        when(produtos.existsById(PRODUTO)).thenReturn(true);
    }

    private void ingredienteAtivo() {
        when(ficha.buscarIngrediente(INGREDIENTE)).thenReturn(Optional.of(new IngredienteFicha(INGREDIENTE, "Pão", "UN", true)));
    }

    private FichaForm fichaForm(Integer idIngrediente, String quantidade) {
        FichaForm form = new FichaForm();
        form.setIdIngrediente(idIngrediente);
        form.setQuantidade(quantidade);
        return form;
    }

    private OpcaoForm opcaoForm(String tipo, String nome, Integer idIngrediente, String quantidade, String preco) {
        OpcaoForm form = new OpcaoForm();
        form.setTipo(tipo);
        form.setNome(nome);
        form.setIdIngrediente(idIngrediente);
        form.setQuantidade(quantidade);
        form.setPrecoAdicional(preco);
        return form;
    }

    private OpcaoProduto opcao(String tipo) {
        return new OpcaoProduto(10, tipo, "Opcao", INGREDIENTE, "Pão", null, BigDecimal.ZERO, true);
    }

    // ---------- consultas ----------

    @Test
    void deveListarReceitaDoProduto() {
        produtoExiste();
        ItemFicha item = new ItemFicha(INGREDIENTE, "Pão", "UN", new BigDecimal("1.000"), true);
        when(ficha.receita(PRODUTO)).thenReturn(List.of(item));

        assertThat(servico.receita(PRODUTO)).containsExactly(item);
    }

    @Test
    void deveRecusarReceitaDeProdutoInexistente() {
        when(produtos.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> servico.receita(99))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
    }

    @Test
    void deveRecusarProdutoNuloComoInexistente() {
        assertThatThrownBy(() -> servico.opcoes(null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
    }

    @Test
    void deveListarOpcoesDoProduto() {
        produtoExiste();
        OpcaoProduto adicional = opcao("ADICIONAL");
        when(ficha.opcoes(PRODUTO)).thenReturn(List.of(adicional));

        assertThat(servico.opcoes(PRODUTO)).containsExactly(adicional);
    }

    @Test
    void deveMontarIngredientesAtivosParaSelecaoComUnidade() {
        when(ficha.ingredientesAtivos()).thenReturn(List.of(
                new IngredienteFicha(1, "Bacon", "G", true), new IngredienteFicha(2, "Pão", "UN", true)));

        assertThat(servico.ingredientesParaSelecao()).containsExactly(entry(1, "Bacon (G)"), entry(2, "Pão (UN)"));
    }

    @Test
    void deveMontarSelecaoVaziaSemIngredientesAtivos() {
        when(ficha.ingredientesAtivos()).thenReturn(List.of());

        assertThat(servico.ingredientesParaSelecao()).isEmpty();
    }

    // ---------- ficha tecnica: salvar ----------

    @Test
    void deveIncluirIngredienteNovoNaReceita() {
        produtoExiste();
        ingredienteAtivo();
        when(ficha.itemExiste(PRODUTO, INGREDIENTE)).thenReturn(false);

        servico.salvarItem(PRODUTO, fichaForm(INGREDIENTE, "150"));

        ArgumentCaptor<BigDecimal> quantidade = ArgumentCaptor.forClass(BigDecimal.class);
        verify(ficha).inserirItem(eq(PRODUTO), eq(INGREDIENTE), quantidade.capture());
        assertThat(quantidade.getValue()).isEqualByComparingTo("150.000");
        verify(ficha, never()).atualizarItem(any(), any(), any());
    }

    @Test
    void deveAtualizarQuantidadeDeIngredienteQueJaEstaNaReceita() {
        produtoExiste();
        ingredienteAtivo();
        when(ficha.itemExiste(PRODUTO, INGREDIENTE)).thenReturn(true);

        servico.salvarItem(PRODUTO, fichaForm(INGREDIENTE, "0,5"));

        ArgumentCaptor<BigDecimal> quantidade = ArgumentCaptor.forClass(BigDecimal.class);
        verify(ficha).atualizarItem(eq(PRODUTO), eq(INGREDIENTE), quantidade.capture());
        assertThat(quantidade.getValue()).isEqualByComparingTo("0.500");
        verify(ficha, never()).inserirItem(any(), any(), any());
    }

    @Test
    void deveRecusarIngredienteNuloNaFicha() {
        produtoExiste();

        assertThatThrownBy(() -> servico.salvarItem(PRODUTO, fichaForm(null, "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_INGREDIENTE_OBRIGATORIO);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", delimiter = '|', value = {
            "NULL|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_OBRIGATORIA,
            "abc|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_INVALIDA,
            "0|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_ZERO,
            "-1|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_ZERO,
            "1,2345|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_CASAS,
            "12345678|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_ALTA})
    void deveRejeitarQuantidadeInvalidaNaFicha(String quantidade, String mensagem) {
        produtoExiste();

        assertThatThrownBy(() -> servico.salvarItem(PRODUTO, fichaForm(INGREDIENTE, quantidade)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(mensagem);

        verify(ficha, never()).inserirItem(any(), any(), any());
    }

    @Test
    void deveRecusarIngredienteInexistenteNaFicha() {
        produtoExiste();
        when(ficha.buscarIngrediente(INGREDIENTE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.salvarItem(PRODUTO, fichaForm(INGREDIENTE, "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
    }

    @Test
    void deveRecusarIngredienteInativoNaFicha() {
        produtoExiste();
        when(ficha.buscarIngrediente(INGREDIENTE))
                .thenReturn(Optional.of(new IngredienteFicha(INGREDIENTE, "Pão", "UN", false)));

        assertThatThrownBy(() -> servico.salvarItem(PRODUTO, fichaForm(INGREDIENTE, "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_INGREDIENTE_INATIVO);

        verify(ficha, never()).inserirItem(any(), any(), any());
    }

    @Test
    void deveRecusarFichaDeProdutoInexistente() {
        when(produtos.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> servico.salvarItem(99, fichaForm(INGREDIENTE, "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
    }

    @Test
    void deveConverterCorridaNaReceitaEmRegraDeNegocio() {
        produtoExiste();
        ingredienteAtivo();
        when(ficha.itemExiste(PRODUTO, INGREDIENTE)).thenReturn(false);
        DuplicateKeyException corrida = new DuplicateKeyException("detalhe tecnico");
        doThrow(corrida).when(ficha).inserirItem(eq(PRODUTO), eq(INGREDIENTE), any(BigDecimal.class));

        assertThatThrownBy(() -> servico.salvarItem(PRODUTO, fichaForm(INGREDIENTE, "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_JA_NA_RECEITA)
                .hasCause(corrida);
    }

    // ---------- ficha tecnica: remover ----------

    @Test
    void deveRemoverIngredienteDaReceita() {
        produtoExiste();
        when(ficha.existeRemoverAtiva(PRODUTO, INGREDIENTE)).thenReturn(false);
        when(ficha.removerItem(PRODUTO, INGREDIENTE)).thenReturn(1);

        servico.removerItem(PRODUTO, INGREDIENTE);

        verify(ficha).removerItem(PRODUTO, INGREDIENTE);
    }

    @Test
    void deveRecusarRemoverIngredienteComOpcaoRemoverAtiva() {
        produtoExiste();
        when(ficha.existeRemoverAtiva(PRODUTO, INGREDIENTE)).thenReturn(true);

        assertThatThrownBy(() -> servico.removerItem(PRODUTO, INGREDIENTE))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_REMOVER_ATIVA);

        verify(ficha, never()).removerItem(any(), any());
    }

    @Test
    void deveRecusarRemoverIngredienteQueNaoEstaNaReceita() {
        produtoExiste();
        when(ficha.existeRemoverAtiva(PRODUTO, INGREDIENTE)).thenReturn(false);
        when(ficha.removerItem(PRODUTO, INGREDIENTE)).thenReturn(0);

        assertThatThrownBy(() -> servico.removerItem(PRODUTO, INGREDIENTE))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_FORA_DA_RECEITA);
    }

    @Test
    void deveRecusarRemoverIngredienteDeProdutoInexistente() {
        when(produtos.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> servico.removerItem(99, INGREDIENTE))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
    }

    // ---------- opcoes: ADICIONAL ----------

    @Test
    void deveCriarAdicionalComQuantidadeEPreco() {
        produtoExiste();
        ingredienteAtivo();
        when(ficha.opcaoExiste(PRODUTO, "ADICIONAL", INGREDIENTE)).thenReturn(false);

        servico.adicionarOpcao(PRODUTO, opcaoForm("ADICIONAL", "  Pão   extra ", INGREDIENTE, "1", "2,5"));

        ArgumentCaptor<BigDecimal> quantidade = ArgumentCaptor.forClass(BigDecimal.class);
        ArgumentCaptor<BigDecimal> preco = ArgumentCaptor.forClass(BigDecimal.class);
        verify(ficha).inserirOpcao(eq(PRODUTO), eq("ADICIONAL"), eq("Pão extra"), eq(INGREDIENTE),
                quantidade.capture(), preco.capture());
        assertThat(quantidade.getValue()).isEqualByComparingTo("1.000");
        assertThat(preco.getValue()).isEqualByComparingTo("2.50");
    }

    @Test
    void deveAceitarAdicionalSemPrecoComoPrecoZero() {
        produtoExiste();
        ingredienteAtivo();
        when(ficha.opcaoExiste(PRODUTO, "ADICIONAL", INGREDIENTE)).thenReturn(false);

        servico.adicionarOpcao(PRODUTO, opcaoForm("ADICIONAL", "Pão extra", INGREDIENTE, "1", " "));

        ArgumentCaptor<BigDecimal> preco = ArgumentCaptor.forClass(BigDecimal.class);
        verify(ficha).inserirOpcao(eq(PRODUTO), eq("ADICIONAL"), eq("Pão extra"), eq(INGREDIENTE),
                any(BigDecimal.class), preco.capture());
        assertThat(preco.getValue()).isEqualByComparingTo("0.00");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", delimiter = '|', value = {
            "NULL|NULL|" + ProdutoFichaService.MENSAGEM_ADICIONAL_EXIGE_QUANTIDADE,
            "   |NULL|" + ProdutoFichaService.MENSAGEM_ADICIONAL_EXIGE_QUANTIDADE,
            "abc|NULL|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_INVALIDA,
            "0|NULL|" + ProdutoFichaService.MENSAGEM_QUANTIDADE_ZERO,
            "1|abc|" + ProdutoFichaService.MENSAGEM_PRECO_INVALIDO,
            "1|-1|" + ProdutoFichaService.MENSAGEM_PRECO_NEGATIVO,
            "1|1,999|" + ProdutoFichaService.MENSAGEM_PRECO_CASAS,
            "1|123456789|" + ProdutoFichaService.MENSAGEM_PRECO_ALTO})
    void deveRejeitarAdicionalInvalido(String quantidade, String preco, String mensagem) {
        produtoExiste();

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("ADICIONAL", "Bacon", INGREDIENTE, quantidade, preco)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(mensagem);

        verify(ficha, never()).inserirOpcao(any(), any(), any(), any(), any(), any());
    }

    @Test
    void deveRecusarAdicionalComIngredienteInativo() {
        produtoExiste();
        when(ficha.buscarIngrediente(INGREDIENTE))
                .thenReturn(Optional.of(new IngredienteFicha(INGREDIENTE, "Bacon", "G", false)));

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("ADICIONAL", "Bacon", INGREDIENTE, "30", "4")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_INGREDIENTE_INATIVO);
    }

    @Test
    void deveRecusarAdicionalComIngredienteInexistente() {
        produtoExiste();
        when(ficha.buscarIngrediente(INGREDIENTE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("ADICIONAL", "Bacon", INGREDIENTE, "30", "4")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
    }

    // ---------- opcoes: REMOVER ----------

    @Test
    void deveCriarRemoverSemQuantidadeEComPrecoZero() {
        produtoExiste();
        when(ficha.itemExiste(PRODUTO, INGREDIENTE)).thenReturn(true);
        when(ficha.opcaoExiste(PRODUTO, "REMOVER", INGREDIENTE)).thenReturn(false);

        servico.adicionarOpcao(PRODUTO, opcaoForm("REMOVER", "Sem cebola", INGREDIENTE, null, ""));

        ArgumentCaptor<BigDecimal> preco = ArgumentCaptor.forClass(BigDecimal.class);
        verify(ficha).inserirOpcao(eq(PRODUTO), eq("REMOVER"), eq("Sem cebola"), eq(INGREDIENTE),
                isNull(), preco.capture());
        assertThat(preco.getValue()).isEqualByComparingTo("0.00");
    }

    @Test
    void deveRecusarRemoverParaIngredienteForaDaReceita() {
        produtoExiste();
        when(ficha.itemExiste(PRODUTO, INGREDIENTE)).thenReturn(false);

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("REMOVER", "Sem cebola", INGREDIENTE, null, null)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_FORA_DA_RECEITA);

        verify(ficha, never()).inserirOpcao(any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", delimiter = '|', value = {"30|NULL", "NULL|2,5", "0|0"})
    void deveRecusarRemoverComQuantidadeOuPreco(String quantidade, String preco) {
        produtoExiste();

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("REMOVER", "Sem cebola", INGREDIENTE, quantidade, preco)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_REMOVER_SEM_VALORES);
    }

    // ---------- opcoes: regras comuns ----------

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {"NULL", "''", "remocao"})
    void deveRecusarTipoDeOpcaoInvalido(String tipo) {
        produtoExiste();

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO, opcaoForm(tipo, "Algo", INGREDIENTE, "1", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_TIPO_INVALIDO);
    }

    @Test
    void deveRecusarNomeDeOpcaoEmBrancoOuLongo() {
        produtoExiste();

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO, opcaoForm("ADICIONAL", "   ", INGREDIENTE, "1", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_NOME_OPCAO_OBRIGATORIO);
        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("ADICIONAL", "a".repeat(61), INGREDIENTE, "1", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_NOME_OPCAO_LONGO);
    }

    @Test
    void deveRecusarOpcaoSemIngrediente() {
        produtoExiste();

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO, opcaoForm("ADICIONAL", "Bacon", null, "1", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_INGREDIENTE_OBRIGATORIO);
    }

    @Test
    void deveRecusarOpcaoDeProdutoInexistente() {
        when(produtos.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> servico.adicionarOpcao(99, opcaoForm("ADICIONAL", "Bacon", INGREDIENTE, "1", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
    }

    @Test
    void deveRecusarOpcaoRepetidaParaOMesmoTipoEIngrediente() {
        produtoExiste();
        ingredienteAtivo();
        when(ficha.opcaoExiste(PRODUTO, "ADICIONAL", INGREDIENTE)).thenReturn(true);

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("ADICIONAL", "Pão extra", INGREDIENTE, "1", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_OPCAO_DUPLICADA);

        verify(ficha, never()).inserirOpcao(any(), any(), any(), any(), any(), any());
    }

    @Test
    void deveConverterCorridaNaOpcaoEmRegraDeNegocio() {
        produtoExiste();
        ingredienteAtivo();
        when(ficha.opcaoExiste(PRODUTO, "ADICIONAL", INGREDIENTE)).thenReturn(false);
        DuplicateKeyException corrida = new DuplicateKeyException("detalhe tecnico");
        doThrow(corrida).when(ficha).inserirOpcao(any(), any(), any(), any(), any(), any());

        assertThatThrownBy(() -> servico.adicionarOpcao(PRODUTO,
                opcaoForm("ADICIONAL", "Pão extra", INGREDIENTE, "1", "1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_OPCAO_DUPLICADA)
                .hasCause(corrida);
    }

    // ---------- opcoes: ativar e inativar ----------

    @Test
    void deveInativarOpcaoSemExcluir() {
        produtoExiste();
        when(ficha.buscarOpcao(PRODUTO, 10)).thenReturn(Optional.of(opcao("ADICIONAL")));

        servico.alterarSituacaoOpcao(PRODUTO, 10, false);

        verify(ficha).alterarSituacaoOpcao(PRODUTO, 10, false);
    }

    @Test
    void deveInativarRemoverSemChecarAReceita() {
        produtoExiste();
        when(ficha.buscarOpcao(PRODUTO, 10)).thenReturn(Optional.of(opcao("REMOVER")));

        servico.alterarSituacaoOpcao(PRODUTO, 10, false);

        verify(ficha).alterarSituacaoOpcao(PRODUTO, 10, false);
        verify(ficha, never()).itemExiste(any(), any());
    }

    @Test
    void deveReativarAdicional() {
        produtoExiste();
        when(ficha.buscarOpcao(PRODUTO, 10)).thenReturn(Optional.of(opcao("ADICIONAL")));

        servico.alterarSituacaoOpcao(PRODUTO, 10, true);

        verify(ficha).alterarSituacaoOpcao(PRODUTO, 10, true);
    }

    @Test
    void deveReativarRemoverQuandoOIngredienteAindaEstaNaReceita() {
        produtoExiste();
        when(ficha.buscarOpcao(PRODUTO, 10)).thenReturn(Optional.of(opcao("REMOVER")));
        when(ficha.itemExiste(PRODUTO, INGREDIENTE)).thenReturn(true);

        servico.alterarSituacaoOpcao(PRODUTO, 10, true);

        verify(ficha).alterarSituacaoOpcao(PRODUTO, 10, true);
    }

    @Test
    void deveRecusarReativarRemoverSemOIngredienteNaReceita() {
        produtoExiste();
        when(ficha.buscarOpcao(PRODUTO, 10)).thenReturn(Optional.of(opcao("REMOVER")));
        when(ficha.itemExiste(PRODUTO, INGREDIENTE)).thenReturn(false);

        assertThatThrownBy(() -> servico.alterarSituacaoOpcao(PRODUTO, 10, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_REATIVAR_REMOVER);

        verify(ficha, never()).alterarSituacaoOpcao(any(), any(), any(Boolean.class));
    }

    @Test
    void deveRecusarMudarSituacaoDeOpcaoInexistente() {
        produtoExiste();
        when(ficha.buscarOpcao(PRODUTO, 10)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.alterarSituacaoOpcao(PRODUTO, 10, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_OPCAO_NAO_ENCONTRADA);
    }

    @Test
    void deveRecusarMudarSituacaoDeOpcaoDeProdutoInexistente() {
        when(produtos.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> servico.alterarSituacaoOpcao(99, 10, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoFichaService.MENSAGEM_PRODUTO_NAO_ENCONTRADO);
    }
}
