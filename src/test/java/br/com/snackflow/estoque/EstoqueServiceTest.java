package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.snackflow.common.RegraNegocioException;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EstoqueServiceTest {

    private static final String MENSAGEM_GENERICA = "Não foi possível concluir a operação. Tente novamente.";

    @Mock
    private IngredienteRepository ingredientes;

    @Mock
    private EstoqueRepository estoque;

    @InjectMocks
    private EstoqueService servico;

    @Captor
    private ArgumentCaptor<BigDecimal> quantidade;

    @Captor
    private ArgumentCaptor<BigDecimal> custo;

    @Captor
    private ArgumentCaptor<Ingrediente> gravado;

    private final UsuarioLogado estoquista = new UsuarioLogado(4, "Julia", "julia.estoque", "hash", Perfil.ESTOQUE,
            true);

    // ------------------------------------------------------------------ apoio

    private IngredienteEstoque linha(Integer id, Unidade unidade, String saldo, String minimo, boolean ativo) {
        return new IngredienteEstoque(id, "Item " + id, unidade, new BigDecimal(saldo), new BigDecimal(minimo),
                new BigDecimal("1.0000"), BigDecimal.ZERO, ativo);
    }

    private void ingredienteAtivoNoBanco(Integer id, Unidade unidade, String saldo) {
        when(estoque.buscarIngrediente(id)).thenReturn(Optional.of(linha(id, unidade, saldo, "10", true)));
    }

    private Ingrediente entidade(Integer id, String nome, Unidade unidade) {
        Ingrediente ingrediente = new Ingrediente(nome, unidade, new BigDecimal("500.000"));
        ReflectionTestUtils.setField(ingrediente, "id", id);
        return ingrediente;
    }

    private IngredienteForm formIngrediente(String nome, Unidade unidade, String minimo) {
        IngredienteForm form = new IngredienteForm();
        form.setNome(nome);
        form.setUnidade(unidade);
        form.setEstoqueMinimo(minimo);
        return form;
    }

    private CompraForm compra(Integer id, String quantidadeTexto, UnidadeCompra unidade, String custoTexto,
                              String observacao) {
        CompraForm form = new CompraForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidadeTexto);
        form.setUnidadeCompra(unidade);
        form.setCustoUnitario(custoTexto);
        form.setObservacao(observacao);
        return form;
    }

    private MovimentacaoForm perda(Integer id, String quantidadeTexto, String justificativa) {
        MovimentacaoForm form = new MovimentacaoForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidadeTexto);
        form.setJustificativa(justificativa);
        return form;
    }

    private AjusteForm ajuste(Integer id, String quantidadeTexto, String justificativa, TipoMovimentacao tipo) {
        AjusteForm form = new AjusteForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidadeTexto);
        form.setJustificativa(justificativa);
        form.setTipo(tipo);
        return form;
    }

    private String mensagemDaCompra(String quantidadeTexto, String custoTexto) {
        Throwable erro = org.assertj.core.api.Assertions.catchThrowable(
                () -> servico.registrarCompra(compra(1, quantidadeTexto, UnidadeCompra.BASE, custoTexto, null),
                        estoquista));
        assertThat(erro).isInstanceOf(RegraNegocioException.class);
        return erro.getMessage();
    }

    private void verificarSemMovimentacao() {
        verify(estoque, never()).registrarMovimentacao(any(), any(), any(), any(), any(), any(), any());
    }

    // ------------------------------------------------------------------ listar

    @Test
    void deveClassificarASituacaoDeCadaIngrediente() {
        when(estoque.listarIngredientes()).thenReturn(List.of(
                linha(1, Unidade.UN, "0.000", "10", true),
                linha(2, Unidade.G, "5.000", "10", true),
                linha(3, Unidade.ML, "10.000", "10", true),
                linha(4, Unidade.G, "0.000", "0", true)));

        List<LinhaEstoque> linhas = servico.listar();

        assertThat(linhas).extracting(LinhaEstoque::situacao).containsExactly(SituacaoEstoque.SEM_ESTOQUE,
                SituacaoEstoque.ESTOQUE_BAIXO, SituacaoEstoque.NORMAL, SituacaoEstoque.SEM_ESTOQUE);
        assertThat(linhas.get(1).nome()).isEqualTo("Item 2");
        assertThat(linhas.get(1).unidade()).isEqualTo(Unidade.G);
    }

    @Test
    void deveListarVazioQuandoNaoHaIngredientes() {
        when(estoque.listarIngredientes()).thenReturn(List.of());

        assertThat(servico.listar()).isEmpty();
    }

    @Test
    void devePropagarFalhaDoBancoAoListar() {
        when(estoque.listarIngredientes()).thenThrow(new DataRetrievalFailureException("falha"));

        assertThatThrownBy(() -> servico.listar()).isInstanceOf(DataRetrievalFailureException.class);
    }

    @Test
    void deveOferecerSomenteIngredientesAtivosNasOpcoes() {
        when(estoque.listarIngredientes()).thenReturn(List.of(
                linha(1, Unidade.UN, "5", "1", true),
                linha(2, Unidade.G, "5", "1", false),
                linha(3, Unidade.ML, "5", "1", true)));

        Map<Integer, String> opcoes = servico.opcoesDeIngredientes();

        assertThat(opcoes).containsExactly(Map.entry(1, "Item 1 (UN)"), Map.entry(3, "Item 3 (ML)"));
    }

    @Test
    void deveDevolverOpcoesVaziasQuandoTodosEstaoInativos() {
        when(estoque.listarIngredientes()).thenReturn(List.of(linha(2, Unidade.G, "5", "1", false)));

        assertThat(servico.opcoesDeIngredientes()).isEmpty();
    }

    // ------------------------------------------------------------------ extrato

    @Test
    void deveRepassarOFiltroDeIngredienteAoExtrato() {
        MovimentacaoExtrato movimento = new MovimentacaoExtrato(9, LocalDateTime.of(2026, 11, 29, 10, 0),
                "Item 1", Unidade.G, "SAIDA", "PERDA", new BigDecimal("3.000"), new BigDecimal("1.0000"),
                "Validade", "Julia", null);
        when(estoque.extrato(1)).thenReturn(List.of(movimento));

        assertThat(servico.extrato(1)).containsExactly(movimento);
    }

    @Test
    void deveTrazerOExtratoDeTodosQuandoNaoHaFiltro() {
        when(estoque.extrato(null)).thenReturn(List.of());

        assertThat(servico.extrato(null)).isEmpty();
        verify(estoque).extrato(null);
    }

    // ------------------------------------------------- cadastrar ingrediente

    @Test
    void deveCadastrarIngredienteNormalizandoONomeEOMinimo() {
        when(ingredientes.findByNome("Molho especial")).thenReturn(Optional.empty());

        servico.cadastrarIngrediente(formIngrediente("  Molho   especial ", Unidade.ML, "250,5"));

        verify(ingredientes).saveAndFlush(gravado.capture());
        assertThat(gravado.getValue().getNome()).isEqualTo("Molho especial");
        assertThat(gravado.getValue().getUnidade()).isEqualTo(Unidade.ML);
        assertThat(gravado.getValue().getEstoqueMinimo()).isEqualByComparingTo("250.500");
        assertThat(gravado.getValue().isAtivo()).isTrue();
    }

    @Test
    void deveAceitarEstoqueMinimoZero() {
        when(ingredientes.findByNome("Sal")).thenReturn(Optional.empty());

        servico.cadastrarIngrediente(formIngrediente("Sal", Unidade.G, "0"));

        verify(ingredientes).saveAndFlush(gravado.capture());
        assertThat(gravado.getValue().getEstoqueMinimo()).isEqualByComparingTo("0");
    }

    @Test
    void deveRecusarCadastroSemNomeUnidadeOuMinimo() {
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("  ", Unidade.G, "1")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_NOME_OBRIGATORIO);
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente(null, Unidade.G, "1")))
                .hasMessage(EstoqueService.MENSAGEM_NOME_OBRIGATORIO);
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Sal", null, "1")))
                .hasMessage(EstoqueService.MENSAGEM_UNIDADE_OBRIGATORIA);
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Sal", Unidade.G, " ")))
                .hasMessage(EstoqueService.MENSAGEM_MINIMO_VAZIO);
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Sal", Unidade.G, null)))
                .hasMessage(EstoqueService.MENSAGEM_MINIMO_VAZIO);
        verifyNoInteractions(ingredientes);
    }

    @Test
    void deveRecusarNomeComMaisDe100Caracteres() {
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("a".repeat(101), Unidade.G, "1")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_NOME_LONGO);
    }

    @Test
    void deveRecusarEstoqueMinimoInvalido() {
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Sal", Unidade.G, "abc")))
                .hasMessage(EstoqueService.MENSAGEM_NUMERO_INVALIDO);
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Sal", Unidade.G, "-1")))
                .hasMessage(EstoqueService.MENSAGEM_MINIMO_INVALIDO);
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Sal", Unidade.G, "1,0001")))
                .hasMessage(EstoqueService.MENSAGEM_MINIMO_INVALIDO);
        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Sal", Unidade.G, "10000000")))
                .hasMessage(EstoqueService.MENSAGEM_MINIMO_INVALIDO);
        verifyNoInteractions(ingredientes);
    }

    @Test
    void deveRecusarNomeDeIngredienteJaCadastrado() {
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.of(entidade(7, "molho", Unidade.ML)));

        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Molho", Unidade.ML, "1")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_NOME_DUPLICADO);
        verify(ingredientes, never()).saveAndFlush(any(Ingrediente.class));
    }

    @Test
    void deveTratarCorridaNoIndiceUnicoDoNome() {
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.empty());
        when(ingredientes.saveAndFlush(any(Ingrediente.class))).thenThrow(new DuplicateKeyException("indice"));

        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Molho", Unidade.ML, "1")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_NOME_DUPLICADO)
                .hasMessageNotContaining("indice");
    }

    @Test
    void deveTratarViolacaoDeUnicidadeComoNomeDuplicado() {
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.empty());
        when(ingredientes.saveAndFlush(any(Ingrediente.class))).thenThrow(
                new DataIntegrityViolationException("x", new SQLException("Duplicate entry", "23000", 1062)));

        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Molho", Unidade.ML, "1")))
                .hasMessage(EstoqueService.MENSAGEM_NOME_DUPLICADO);
    }

    @Test
    void deveEsconderErroTecnicoDoBancoAoCadastrar() {
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.empty());
        when(ingredientes.saveAndFlush(any(Ingrediente.class)))
                .thenThrow(new DataIntegrityViolationException("SQL secreto"));

        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Molho", Unidade.ML, "1")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM_GENERICA);
    }

    @Test
    void deveEsconderQualquerOutroErroDeAcessoAoBancoAoCadastrar() {
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.empty());
        when(ingredientes.saveAndFlush(any(Ingrediente.class))).thenThrow(new DataRetrievalFailureException("x"));

        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente("Molho", Unidade.ML, "1")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM_GENERICA);
    }

    // ------------------------------------------------- editar ingrediente

    @Test
    void deveDevolverOFormularioDeEdicao() {
        when(ingredientes.findById(5)).thenReturn(Optional.of(entidade(5, "Molho", Unidade.ML)));

        IngredienteForm form = servico.formularioDe(5);

        assertThat(form.getNome()).isEqualTo("Molho");
        assertThat(form.getUnidade()).isEqualTo(Unidade.ML);
        assertThat(form.getEstoqueMinimo()).isEqualTo("500");
    }

    @Test
    void deveMostrarMinimoFracionadoNoFormulario() {
        Ingrediente ingrediente = new Ingrediente("Sal", Unidade.G, new BigDecimal("12.500"));
        when(ingredientes.findById(5)).thenReturn(Optional.of(ingrediente));

        assertThat(servico.formularioDe(5).getEstoqueMinimo()).isEqualTo("12.5");
    }

    @Test
    void deveRecusarFormularioDeIngredienteInexistenteOuNulo() {
        when(ingredientes.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.formularioDe(99)).isInstanceOf(RegraNegocioException.class)
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
        assertThatThrownBy(() -> servico.formularioDe(null))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
    }

    @Test
    void deveAtualizarOCadastroSemMexerNaUnidade() {
        Ingrediente existente = entidade(5, "Molho", Unidade.ML);
        when(ingredientes.findById(5)).thenReturn(Optional.of(existente));
        when(ingredientes.findByNome("Molho novo")).thenReturn(Optional.empty());

        servico.atualizarIngrediente(5, formIngrediente("Molho novo", Unidade.ML, "300"));

        verify(ingredientes).saveAndFlush(existente);
        assertThat(existente.getNome()).isEqualTo("Molho novo");
        assertThat(existente.getEstoqueMinimo()).isEqualByComparingTo("300");
        verify(estoque, never()).temMovimentacoes(any());
    }

    @Test
    void devePermitirManterOProprioNomeNaEdicao() {
        Ingrediente existente = entidade(5, "Molho", Unidade.ML);
        when(ingredientes.findById(5)).thenReturn(Optional.of(existente));
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.of(existente));

        servico.atualizarIngrediente(5, formIngrediente("Molho", Unidade.ML, "10"));

        verify(ingredientes).saveAndFlush(existente);
    }

    @Test
    void deveRecusarNomeDeOutroIngredienteNaEdicao() {
        when(ingredientes.findById(5)).thenReturn(Optional.of(entidade(5, "Molho", Unidade.ML)));
        when(ingredientes.findByNome("Sal")).thenReturn(Optional.of(entidade(9, "Sal", Unidade.G)));

        assertThatThrownBy(() -> servico.atualizarIngrediente(5, formIngrediente("Sal", Unidade.ML, "10")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_NOME_DUPLICADO);
        verify(ingredientes, never()).saveAndFlush(any(Ingrediente.class));
    }

    @Test
    void deveTrocarAUnidadeQuandoNaoHaMovimentacoes() {
        Ingrediente existente = entidade(5, "Molho", Unidade.ML);
        when(ingredientes.findById(5)).thenReturn(Optional.of(existente));
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.of(existente));
        when(estoque.temMovimentacoes(5)).thenReturn(false);

        servico.atualizarIngrediente(5, formIngrediente("Molho", Unidade.G, "10"));

        assertThat(existente.getUnidade()).isEqualTo(Unidade.G);
        verify(ingredientes).saveAndFlush(existente);
    }

    @Test
    void deveRecusarTrocarAUnidadeQuandoJaHaMovimentacoes() {
        Ingrediente existente = entidade(5, "Molho", Unidade.ML);
        when(ingredientes.findById(5)).thenReturn(Optional.of(existente));
        when(ingredientes.findByNome("Molho")).thenReturn(Optional.of(existente));
        when(estoque.temMovimentacoes(5)).thenReturn(true);

        assertThatThrownBy(() -> servico.atualizarIngrediente(5, formIngrediente("Molho", Unidade.G, "10")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_UNIDADE_BLOQUEADA);
        assertThat(existente.getUnidade()).isEqualTo(Unidade.ML);
        verify(ingredientes, never()).saveAndFlush(any(Ingrediente.class));
    }

    @Test
    void deveRecusarEdicaoDeIngredienteInexistenteOuComFormularioInvalido() {
        when(ingredientes.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.atualizarIngrediente(99, formIngrediente("Sal", Unidade.G, "1")))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
        assertThatThrownBy(() -> servico.atualizarIngrediente(null, formIngrediente("Sal", Unidade.G, "1")))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
        assertThatThrownBy(() -> servico.atualizarIngrediente(5, formIngrediente("", Unidade.G, "1")))
                .hasMessage(EstoqueService.MENSAGEM_NOME_OBRIGATORIO);
    }

    // ------------------------------------------------- ativar e inativar

    @Test
    void deveInativarEReativarIngrediente() {
        Ingrediente existente = entidade(5, "Molho", Unidade.ML);
        when(ingredientes.findById(5)).thenReturn(Optional.of(existente));

        servico.alterarSituacao(5, false);
        assertThat(existente.isAtivo()).isFalse();

        servico.alterarSituacao(5, true);
        assertThat(existente.isAtivo()).isTrue();
        verify(ingredientes, org.mockito.Mockito.times(2)).saveAndFlush(existente);
    }

    @Test
    void deveRecusarAlterarSituacaoDeIngredienteInexistente() {
        when(ingredientes.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.alterarSituacao(99, false)).isInstanceOf(RegraNegocioException.class)
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
        verify(ingredientes, never()).saveAndFlush(any(Ingrediente.class));
    }

    // ------------------------------------------------------------- compra

    @Test
    void deveRegistrarCompraNaUnidadeBaseSemConversao() {
        ingredienteAtivoNoBanco(1, Unidade.G, "0");

        servico.registrarCompra(compra(1, "50", UnidadeCompra.BASE, "4,00", "  NF 123 "), estoquista);

        verify(estoque).registrarMovimentacao(eq(1), eq(4), eq(TipoMovimentacao.ENTRADA),
                eq(MotivoMovimentacao.COMPRA), quantidade.capture(), custo.capture(), eq("NF 123"));
        assertThat(quantidade.getValue()).isEqualByComparingTo("50.000");
        assertThat(custo.getValue()).isEqualByComparingTo("4.0000");
    }

    @Test
    void deveConverterQuilogramaParaGramasEOCustoPorGrama() {
        ingredienteAtivoNoBanco(1, Unidade.G, "0");

        servico.registrarCompra(compra(1, "2", UnidadeCompra.KG, "25,90", null), estoquista);

        verify(estoque).registrarMovimentacao(eq(1), eq(4), eq(TipoMovimentacao.ENTRADA),
                eq(MotivoMovimentacao.COMPRA), quantidade.capture(), custo.capture(), isNull());
        assertThat(quantidade.getValue()).isEqualByComparingTo("2000.000");
        assertThat(custo.getValue()).isEqualByComparingTo("0.0259");
    }

    @Test
    void deveConverterLitroParaMililitrosEOCustoPorMililitro() {
        ingredienteAtivoNoBanco(2, Unidade.ML, "0");

        servico.registrarCompra(compra(2, "1,5", UnidadeCompra.L, "8", "   "), estoquista);

        verify(estoque).registrarMovimentacao(eq(2), eq(4), eq(TipoMovimentacao.ENTRADA),
                eq(MotivoMovimentacao.COMPRA), quantidade.capture(), custo.capture(), isNull());
        assertThat(quantidade.getValue()).isEqualByComparingTo("1500.000");
        assertThat(custo.getValue()).isEqualByComparingTo("0.0080");
    }

    @Test
    void deveTratarUnidadeDeCompraNulaComoUnidadeBase() {
        ingredienteAtivoNoBanco(3, Unidade.UN, "0");

        servico.registrarCompra(compra(3, "12", null, "2,5", null), estoquista);

        verify(estoque).registrarMovimentacao(eq(3), eq(4), eq(TipoMovimentacao.ENTRADA),
                eq(MotivoMovimentacao.COMPRA), quantidade.capture(), custo.capture(), isNull());
        assertThat(quantidade.getValue()).isEqualByComparingTo("12");
        assertThat(custo.getValue()).isEqualByComparingTo("2.5");
    }

    @ParameterizedTest
    @CsvSource({"KG,UN", "KG,ML", "L,G", "L,UN"})
    void deveRecusarUnidadeDeCompraIncompativelComOIngrediente(String unidadeCompra, String unidadeIngrediente) {
        ingredienteAtivoNoBanco(1, Unidade.valueOf(unidadeIngrediente), "0");

        assertThatThrownBy(() -> servico.registrarCompra(
                compra(1, "1", UnidadeCompra.valueOf(unidadeCompra), "5", null), estoquista))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_UNIDADE_COMPRA);
        verificarSemMovimentacao();
    }

    @Test
    void deveRecusarCompraSemCustoOuComCustoInvalido() {
        assertThat(mensagemDaCompra("1", null)).isEqualTo(EstoqueService.MENSAGEM_CUSTO_VAZIO);
        assertThat(mensagemDaCompra("1", "  ")).isEqualTo(EstoqueService.MENSAGEM_CUSTO_VAZIO);
        assertThat(mensagemDaCompra("1", "abc")).isEqualTo(EstoqueService.MENSAGEM_NUMERO_INVALIDO);
        assertThat(mensagemDaCompra("1", "0")).isEqualTo(EstoqueService.MENSAGEM_CUSTO_POSITIVO);
        assertThat(mensagemDaCompra("1", "-2")).isEqualTo(EstoqueService.MENSAGEM_CUSTO_POSITIVO);
        assertThat(mensagemDaCompra("1", "0,00001")).isEqualTo(EstoqueService.MENSAGEM_CUSTO_CASAS);
        assertThat(mensagemDaCompra("1", "100000000")).isEqualTo(EstoqueService.MENSAGEM_CUSTO_LIMITE);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarCustoQueArredondaParaZeroNaUnidadeBase() {
        Throwable erro = org.assertj.core.api.Assertions.catchThrowable(() -> servico.registrarCompra(
                compra(1, "1", UnidadeCompra.KG, "0,0004", null), estoquista));

        assertThat(erro).isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_CUSTO_BAIXO);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarCompraComQuantidadeInvalida() {
        assertThat(mensagemDaCompra(null, "4")).isEqualTo(EstoqueService.MENSAGEM_QUANTIDADE_VAZIA);
        assertThat(mensagemDaCompra("", "4")).isEqualTo(EstoqueService.MENSAGEM_QUANTIDADE_VAZIA);
        assertThat(mensagemDaCompra("x", "4")).isEqualTo(EstoqueService.MENSAGEM_NUMERO_INVALIDO);
        assertThat(mensagemDaCompra("0", "4")).isEqualTo(EstoqueService.MENSAGEM_QUANTIDADE_POSITIVA);
        assertThat(mensagemDaCompra("-1", "4")).isEqualTo(EstoqueService.MENSAGEM_QUANTIDADE_POSITIVA);
        assertThat(mensagemDaCompra("1,0001", "4")).isEqualTo(EstoqueService.MENSAGEM_QUANTIDADE_CASAS);
        assertThat(mensagemDaCompra("10000000", "4")).isEqualTo(EstoqueService.MENSAGEM_QUANTIDADE_LIMITE);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarCompraQueEstouraOLimiteDepoisDaConversao() {
        Throwable erro = org.assertj.core.api.Assertions.catchThrowable(() -> servico.registrarCompra(
                compra(1, "10000", UnidadeCompra.KG, "5", null), estoquista));

        assertThat(erro).isInstanceOf(RegraNegocioException.class)
                .hasMessage(EstoqueService.MENSAGEM_QUANTIDADE_LIMITE);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarCompraSemIngredienteSelecionadoOuSemUsuario() {
        assertThatThrownBy(() -> servico.registrarCompra(compra(null, "1", UnidadeCompra.BASE, "5", null), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_SELECIONE_INGREDIENTE);
        assertThatThrownBy(() -> servico.registrarCompra(compra(1, "1", UnidadeCompra.BASE, "5", null), null))
                .hasMessage(EstoqueService.MENSAGEM_USUARIO);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarCompraDeIngredienteInexistenteOuInativo() {
        when(estoque.buscarIngrediente(1)).thenReturn(Optional.empty());
        when(estoque.buscarIngrediente(2)).thenReturn(Optional.of(linha(2, Unidade.G, "5", "1", false)));

        assertThatThrownBy(() -> servico.registrarCompra(compra(1, "1", UnidadeCompra.BASE, "5", null), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
        assertThatThrownBy(() -> servico.registrarCompra(compra(2, "1", UnidadeCompra.BASE, "5", null), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_INATIVO);
        verificarSemMovimentacao();
    }

    @Test
    void deveRecusarObservacaoDeCompraComMaisDe255Caracteres() {
        Throwable erro = org.assertj.core.api.Assertions.catchThrowable(() -> servico.registrarCompra(
                compra(1, "1", UnidadeCompra.BASE, "5", "x".repeat(256)), estoquista));

        assertThat(erro).isInstanceOf(RegraNegocioException.class)
                .hasMessage(EstoqueService.MENSAGEM_OBSERVACAO_LONGA);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveMostrarAMensagemDoTriggerAoRegistrarCompra() {
        ingredienteAtivoNoBanco(1, Unidade.G, "0");
        doThrow(new DataIntegrityViolationException("x",
                new SQLException("Ingrediente inexistente", "45000")))
                .when(estoque).registrarMovimentacao(any(), any(), any(), any(), any(), any(), any());

        assertThatThrownBy(() -> servico.registrarCompra(compra(1, "1", UnidadeCompra.BASE, "5", null), estoquista))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Ingrediente inexistente");
    }

    @Test
    void deveEsconderErroTecnicoDoBancoAoRegistrarCompra() {
        ingredienteAtivoNoBanco(1, Unidade.G, "0");
        doThrow(new DataIntegrityViolationException("SQL secreto"))
                .when(estoque).registrarMovimentacao(any(), any(), any(), any(), any(), any(), any());

        assertThatThrownBy(() -> servico.registrarCompra(compra(1, "1", UnidadeCompra.BASE, "5", null), estoquista))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM_GENERICA);
    }

    // -------------------------------------------------------------- perda

    @Test
    void deveRegistrarPerdaComoSaidaComJustificativa() {
        ingredienteAtivoNoBanco(1, Unidade.UN, "10");

        servico.registrarPerda(perda(1, "3", "  Validade vencida "), estoquista);

        verify(estoque).registrarMovimentacao(eq(1), eq(4), eq(TipoMovimentacao.SAIDA),
                eq(MotivoMovimentacao.PERDA), quantidade.capture(), isNull(), eq("Validade vencida"));
        assertThat(quantidade.getValue()).isEqualByComparingTo("3.000");
    }

    @Test
    void devePermitirPerdaDeTodoOSaldo() {
        ingredienteAtivoNoBanco(1, Unidade.G, "3.000");

        servico.registrarPerda(perda(1, "3", "Queda no chao"), estoquista);

        verify(estoque).registrarMovimentacao(eq(1), eq(4), eq(TipoMovimentacao.SAIDA),
                eq(MotivoMovimentacao.PERDA), any(BigDecimal.class), isNull(), eq("Queda no chao"));
    }

    @Test
    void deveRecusarPerdaSemJustificativa() {
        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "3", "   "), estoquista))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_JUSTIFICATIVA);
        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "3", null), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_JUSTIFICATIVA);
        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "3", "j".repeat(256)), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_JUSTIFICATIVA_LONGA);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarPerdaComSaldoInsuficienteSemTocarNoBanco() {
        ingredienteAtivoNoBanco(1, Unidade.G, "2.000");

        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "3", "Validade"), estoquista))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(EstoqueService.MENSAGEM_SALDO_INSUFICIENTE + " Saldo atual: 2 G.");
        verificarSemMovimentacao();
    }

    @Test
    void deveMostrarSaldoInteiroSemNotacaoCientificaNaMensagem() {
        ingredienteAtivoNoBanco(1, Unidade.G, "1000.000");

        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "2000", "Validade"), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_SALDO_INSUFICIENTE + " Saldo atual: 1000 G.");
    }

    @Test
    void deveRecusarPerdaComQuantidadeIngredienteOuUsuarioInvalidos() {
        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "0", "Validade"), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_QUANTIDADE_POSITIVA);
        assertThatThrownBy(() -> servico.registrarPerda(perda(null, "1", "Validade"), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_SELECIONE_INGREDIENTE);
        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "1", "Validade"), null))
                .hasMessage(EstoqueService.MENSAGEM_USUARIO);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarPerdaDeIngredienteInativoOuInexistente() {
        when(estoque.buscarIngrediente(1)).thenReturn(Optional.of(linha(1, Unidade.G, "5", "1", false)));
        when(estoque.buscarIngrediente(2)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "1", "Validade"), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_INATIVO);
        assertThatThrownBy(() -> servico.registrarPerda(perda(2, "1", "Validade"), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_NAO_ENCONTRADO);
        verificarSemMovimentacao();
    }

    @Test
    void deveMostrarAMensagemDoTriggerQuandoOSaldoMudouEntreAVerificacaoEAGravacao() {
        ingredienteAtivoNoBanco(1, Unidade.G, "10");
        doThrow(new DataIntegrityViolationException("x",
                new SQLException("Estoque insuficiente (ingrediente 1): saldo 2, solicitado 3", "45000")))
                .when(estoque).registrarMovimentacao(any(), any(), any(), any(), any(), any(), any());

        assertThatThrownBy(() -> servico.registrarPerda(perda(1, "3", "Validade"), estoquista))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Estoque insuficiente (ingrediente 1): saldo 2, solicitado 3");
    }

    // ------------------------------------------------------------- ajuste

    @Test
    void deveRegistrarAjusteDeEntradaMesmoComSaldoZero() {
        ingredienteAtivoNoBanco(1, Unidade.UN, "0");

        servico.registrarAjuste(ajuste(1, "5", "Contagem do inventario", TipoMovimentacao.ENTRADA), estoquista);

        verify(estoque).registrarMovimentacao(eq(1), eq(4), eq(TipoMovimentacao.ENTRADA),
                eq(MotivoMovimentacao.AJUSTE), quantidade.capture(), isNull(), eq("Contagem do inventario"));
        assertThat(quantidade.getValue()).isEqualByComparingTo("5");
    }

    @Test
    void deveRegistrarAjusteDeSaida() {
        ingredienteAtivoNoBanco(1, Unidade.UN, "8");

        servico.registrarAjuste(ajuste(1, "2,5", "Sobra contada a menos", TipoMovimentacao.SAIDA), estoquista);

        verify(estoque).registrarMovimentacao(eq(1), eq(4), eq(TipoMovimentacao.SAIDA),
                eq(MotivoMovimentacao.AJUSTE), quantidade.capture(), isNull(), eq("Sobra contada a menos"));
        assertThat(quantidade.getValue()).isEqualByComparingTo("2.5");
    }

    @Test
    void deveRecusarAjusteDeSaidaComSaldoInsuficiente() {
        ingredienteAtivoNoBanco(1, Unidade.UN, "1");

        assertThatThrownBy(() -> servico.registrarAjuste(ajuste(1, "2", "Correcao", TipoMovimentacao.SAIDA),
                estoquista))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(EstoqueService.MENSAGEM_SALDO_INSUFICIENTE + " Saldo atual: 1 UN.");
        verificarSemMovimentacao();
    }

    @Test
    void deveRecusarAjusteSemSentidoOuSemJustificativa() {
        assertThatThrownBy(() -> servico.registrarAjuste(ajuste(1, "2", "Correcao", null), estoquista))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_SENTIDO);
        assertThatThrownBy(() -> servico.registrarAjuste(ajuste(1, "2", "  ", TipoMovimentacao.ENTRADA), estoquista))
                .hasMessage(EstoqueService.MENSAGEM_JUSTIFICATIVA);
        verifyNoInteractions(estoque);
    }

    @Test
    void deveRecusarAjusteDeIngredienteInativo() {
        when(estoque.buscarIngrediente(1)).thenReturn(Optional.of(linha(1, Unidade.G, "5", "1", false)));

        assertThatThrownBy(() -> servico.registrarAjuste(ajuste(1, "2", "Correcao", TipoMovimentacao.ENTRADA),
                estoquista))
                .hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_INATIVO);
        verificarSemMovimentacao();
    }

    @Test
    void deveMostrarAMensagemDoTriggerAoRegistrarAjuste() {
        ingredienteAtivoNoBanco(1, Unidade.UN, "5");
        doThrow(new DataIntegrityViolationException("x",
                new SQLException("PERDA e AJUSTE exigem justificativa (observacao)", "45000")))
                .when(estoque).registrarMovimentacao(any(), any(), any(), any(), any(), any(), any());

        assertThatThrownBy(() -> servico.registrarAjuste(ajuste(1, "2", "Correcao", TipoMovimentacao.ENTRADA),
                estoquista))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("PERDA e AJUSTE exigem justificativa (observacao)");
    }
}
