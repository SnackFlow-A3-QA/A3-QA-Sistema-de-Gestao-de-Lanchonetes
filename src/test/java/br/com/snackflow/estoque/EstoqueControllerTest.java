package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.snackflow.common.RegraNegocioException;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

@ExtendWith(MockitoExtension.class)
class EstoqueControllerTest {

    private static final String TELA_LISTA = "estoque/lista";
    private static final String TELA_INGREDIENTE = "estoque/ingrediente-form";
    private static final String TELA_MOVIMENTACAO = "estoque/movimentacao-form";
    private static final String REDIRECT_LISTA = "redirect:/estoque";

    @Mock
    private EstoqueService servico;

    @InjectMocks
    private EstoqueController controller;

    private final UsuarioLogado estoquista = new UsuarioLogado(4, "Julia", "julia.estoque", "hash", Perfil.ESTOQUE,
            true);

    private boolean temChaves(Object mapa, Object... chaves) {
        Map<?, ?> conteudo = (Map<?, ?>) mapa;
        return java.util.Arrays.stream(chaves).allMatch(conteudo::containsKey);
    }

    private BindingResult semErros(Object alvo) {
        return new BeanPropertyBindingResult(alvo, "form");
    }

    private BindingResult comErros(Object alvo) {
        BindingResult erros = new BeanPropertyBindingResult(alvo, "form");
        erros.reject("invalido");
        return erros;
    }

    // ------------------------------------------------------------------ lista

    @Test
    void deveListarSaldosEExtratoComFiltro() {
        when(servico.listar()).thenReturn(List.of());
        when(servico.extrato(5)).thenReturn(List.of());
        Model modelo = new ExtendedModelMap();

        assertThat(controller.listar(5, modelo)).isEqualTo(TELA_LISTA);
        assertThat(modelo.getAttribute("ingredientes")).isEqualTo(List.of());
        assertThat(modelo.getAttribute("extrato")).isEqualTo(List.of());
        assertThat(modelo.getAttribute("filtro")).isEqualTo(5);
        assertThat(modelo.getAttribute("limiteExtrato")).isEqualTo(200);
    }

    @Test
    void deveListarSemFiltro() {
        when(servico.listar()).thenReturn(List.of());
        when(servico.extrato(null)).thenReturn(List.of());
        Model modelo = new ExtendedModelMap();

        assertThat(controller.listar(null, modelo)).isEqualTo(TELA_LISTA);
        assertThat(modelo.getAttribute("filtro")).isNull();
    }

    // ------------------------------------------------------------ ingredientes

    @Test
    void deveExibirFormularioDeNovoIngrediente() {
        Model modelo = new ExtendedModelMap();

        assertThat(controller.novoIngrediente(modelo)).isEqualTo(TELA_INGREDIENTE);
        assertThat(modelo.getAttribute("form")).isInstanceOf(IngredienteForm.class);
        assertThat(modelo.getAttribute("edicao")).isEqualTo(false);
        assertThat(modelo.getAttribute("acao")).isEqualTo("/estoque/ingredientes/novo");
        assertThat(temChaves(modelo.getAttribute("unidades"), Unidade.UN, Unidade.G, Unidade.ML)).isTrue();
    }

    @Test
    void deveCadastrarIngredienteERedirecionarComMensagem() {
        IngredienteForm form = new IngredienteForm();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String tela = controller.cadastrarIngrediente(form, semErros(form), new ExtendedModelMap(), flash);

        assertThat(tela).isEqualTo(REDIRECT_LISTA);
        assertThat(flash.getFlashAttributes().get("ok")).isEqualTo("Ingrediente cadastrado.");
        verify(servico).cadastrarIngrediente(form);
    }

    @Test
    void deveVoltarAoFormularioQuandoOCadastroTemErrosDeFormato() {
        IngredienteForm form = new IngredienteForm();
        Model modelo = new ExtendedModelMap();

        String tela = controller.cadastrarIngrediente(form, comErros(form), modelo, new RedirectAttributesModelMap());

        assertThat(tela).isEqualTo(TELA_INGREDIENTE);
        assertThat(modelo.getAttribute("acao")).isEqualTo("/estoque/ingredientes/novo");
        verify(servico, never()).cadastrarIngrediente(form);
    }

    @Test
    void deveMostrarOErroDeRegraAoCadastrarIngrediente() {
        IngredienteForm form = new IngredienteForm();
        doThrow(new RegraNegocioException("Já existe um ingrediente com este nome.")).when(servico)
                .cadastrarIngrediente(form);
        Model modelo = new ExtendedModelMap();

        String tela = controller.cadastrarIngrediente(form, semErros(form), modelo, new RedirectAttributesModelMap());

        assertThat(tela).isEqualTo(TELA_INGREDIENTE);
        assertThat(modelo.getAttribute("erro")).isEqualTo("Já existe um ingrediente com este nome.");
    }

    @Test
    void deveExibirFormularioDeEdicaoPreenchido() {
        IngredienteForm form = new IngredienteForm();
        when(servico.formularioDe(5)).thenReturn(form);
        Model modelo = new ExtendedModelMap();

        assertThat(controller.editarIngrediente(5, modelo)).isEqualTo(TELA_INGREDIENTE);
        assertThat(modelo.getAttribute("form")).isSameAs(form);
        assertThat(modelo.getAttribute("edicao")).isEqualTo(true);
        assertThat(modelo.getAttribute("acao")).isEqualTo("/estoque/ingredientes/5/editar");
    }

    @Test
    void deveAtualizarIngredienteERedirecionar() {
        IngredienteForm form = new IngredienteForm();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String tela = controller.atualizarIngrediente(5, form, semErros(form), new ExtendedModelMap(), flash);

        assertThat(tela).isEqualTo(REDIRECT_LISTA);
        assertThat(flash.getFlashAttributes().get("ok")).isEqualTo("Ingrediente atualizado.");
        verify(servico).atualizarIngrediente(5, form);
    }

    @Test
    void deveVoltarAoFormularioQuandoAEdicaoTemErrosDeFormato() {
        IngredienteForm form = new IngredienteForm();
        Model modelo = new ExtendedModelMap();

        String tela = controller.atualizarIngrediente(5, form, comErros(form), modelo,
                new RedirectAttributesModelMap());

        assertThat(tela).isEqualTo(TELA_INGREDIENTE);
        assertThat(modelo.getAttribute("edicao")).isEqualTo(true);
        assertThat(modelo.getAttribute("acao")).isEqualTo("/estoque/ingredientes/5/editar");
    }

    @Test
    void deveMostrarOErroDeRegraAoAtualizarIngrediente() {
        IngredienteForm form = new IngredienteForm();
        doThrow(new RegraNegocioException("A unidade não pode ser alterada.")).when(servico)
                .atualizarIngrediente(5, form);
        Model modelo = new ExtendedModelMap();

        String tela = controller.atualizarIngrediente(5, form, semErros(form), modelo,
                new RedirectAttributesModelMap());

        assertThat(tela).isEqualTo(TELA_INGREDIENTE);
        assertThat(modelo.getAttribute("erro")).isEqualTo("A unidade não pode ser alterada.");
    }

    @Test
    void deveInativarEReativarIngrediente() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        assertThat(controller.inativarIngrediente(5, flash)).isEqualTo(REDIRECT_LISTA);
        assertThat(flash.getFlashAttributes().get("ok")).isEqualTo("Ingrediente inativado.");
        verify(servico).alterarSituacao(5, false);

        RedirectAttributesModelMap outro = new RedirectAttributesModelMap();
        assertThat(controller.ativarIngrediente(5, outro)).isEqualTo(REDIRECT_LISTA);
        assertThat(outro.getFlashAttributes().get("ok")).isEqualTo("Ingrediente reativado.");
        verify(servico).alterarSituacao(5, true);
    }

    @Test
    void deveMostrarOErroQuandoAAlteracaoDeSituacaoFalha() {
        doThrow(new RegraNegocioException("Ingrediente não encontrado.")).when(servico).alterarSituacao(99, false);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        assertThat(controller.inativarIngrediente(99, flash)).isEqualTo(REDIRECT_LISTA);
        assertThat(flash.getFlashAttributes().get("erro")).isEqualTo("Ingrediente não encontrado.");
        assertThat(flash.getFlashAttributes().get("ok")).isNull();
    }

    // ------------------------------------------------------------ movimentacoes

    @Test
    void deveExibirFormulariosDeMovimentacaoComOIngredientePreSelecionado() {
        Model compra = new ExtendedModelMap();
        assertThat(controller.novaCompra(7, compra)).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(((CompraForm) compra.getAttribute("form")).getIdIngrediente()).isEqualTo(7);
        assertThat(compra.getAttribute("modo")).isEqualTo("compra");
        assertThat(compra.getAttribute("acao")).isEqualTo("/estoque/compra");
        assertThat(compra.getAttribute("titulo")).isEqualTo("Lançar compra");
        assertThat(temChaves(compra.getAttribute("unidadesCompra"), UnidadeCompra.BASE, UnidadeCompra.KG,
                UnidadeCompra.L)).isTrue();

        Model perda = new ExtendedModelMap();
        assertThat(controller.novaPerda(null, perda)).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(((MovimentacaoForm) perda.getAttribute("form")).getIdIngrediente()).isNull();
        assertThat(perda.getAttribute("titulo")).isEqualTo("Registrar perda");

        Model ajuste = new ExtendedModelMap();
        assertThat(controller.novoAjuste(3, ajuste)).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(ajuste.getAttribute("form")).isInstanceOf(AjusteForm.class);
        assertThat(ajuste.getAttribute("titulo")).isEqualTo("Registrar ajuste");
        assertThat(temChaves(ajuste.getAttribute("sentidos"), TipoMovimentacao.ENTRADA, TipoMovimentacao.SAIDA))
                .isTrue();
    }

    @Test
    void deveRegistrarCompraERedirecionar() {
        CompraForm form = new CompraForm();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String tela = controller.registrarCompra(form, semErros(form), estoquista, new ExtendedModelMap(), flash);

        assertThat(tela).isEqualTo(REDIRECT_LISTA);
        assertThat(flash.getFlashAttributes().get("ok")).isEqualTo("Compra registrada.");
        verify(servico).registrarCompra(form, estoquista);
    }

    @Test
    void deveVoltarAoFormularioDeCompraComErrosDeFormato() {
        CompraForm form = new CompraForm();
        Model modelo = new ExtendedModelMap();

        String tela = controller.registrarCompra(form, comErros(form), estoquista, modelo,
                new RedirectAttributesModelMap());

        assertThat(tela).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(modelo.getAttribute("modo")).isEqualTo("compra");
        verify(servico, never()).registrarCompra(form, estoquista);
    }

    @Test
    void deveMostrarOErroDeRegraAoRegistrarCompra() {
        CompraForm form = new CompraForm();
        doThrow(new RegraNegocioException("Informe o custo.")).when(servico).registrarCompra(form, estoquista);
        Model modelo = new ExtendedModelMap();

        String tela = controller.registrarCompra(form, semErros(form), estoquista, modelo,
                new RedirectAttributesModelMap());

        assertThat(tela).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(modelo.getAttribute("erro")).isEqualTo("Informe o custo.");
    }

    @Test
    void deveRegistrarPerdaERedirecionar() {
        MovimentacaoForm form = new MovimentacaoForm();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String tela = controller.registrarPerda(form, semErros(form), estoquista, new ExtendedModelMap(), flash);

        assertThat(tela).isEqualTo(REDIRECT_LISTA);
        assertThat(flash.getFlashAttributes().get("ok")).isEqualTo("Perda registrada.");
        verify(servico).registrarPerda(form, estoquista);
    }

    @Test
    void deveMostrarOErroDeRegraEOsErrosDeFormatoDaPerda() {
        MovimentacaoForm form = new MovimentacaoForm();
        doThrow(new RegraNegocioException("Saldo insuficiente para esta saída.")).when(servico)
                .registrarPerda(form, estoquista);
        Model modelo = new ExtendedModelMap();

        assertThat(controller.registrarPerda(form, semErros(form), estoquista, modelo,
                new RedirectAttributesModelMap())).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(modelo.getAttribute("erro")).isEqualTo("Saldo insuficiente para esta saída.");

        Model outro = new ExtendedModelMap();
        assertThat(controller.registrarPerda(form, comErros(form), estoquista, outro,
                new RedirectAttributesModelMap())).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(outro.getAttribute("modo")).isEqualTo("perda");
        assertThat(outro.getAttribute("erro")).isNull();
    }

    @Test
    void deveRegistrarAjusteERedirecionar() {
        AjusteForm form = new AjusteForm();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String tela = controller.registrarAjuste(form, semErros(form), estoquista, new ExtendedModelMap(), flash);

        assertThat(tela).isEqualTo(REDIRECT_LISTA);
        assertThat(flash.getFlashAttributes().get("ok")).isEqualTo("Ajuste registrado.");
        verify(servico).registrarAjuste(form, estoquista);
    }

    @Test
    void deveMostrarOErroDeRegraEOsErrosDeFormatoDoAjuste() {
        AjusteForm form = new AjusteForm();
        doThrow(new RegraNegocioException("Selecione o sentido do ajuste.")).when(servico)
                .registrarAjuste(form, estoquista);
        Model modelo = new ExtendedModelMap();

        assertThat(controller.registrarAjuste(form, semErros(form), estoquista, modelo,
                new RedirectAttributesModelMap())).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(modelo.getAttribute("erro")).isEqualTo("Selecione o sentido do ajuste.");

        Model outro = new ExtendedModelMap();
        assertThat(controller.registrarAjuste(form, comErros(form), estoquista, outro,
                new RedirectAttributesModelMap())).isEqualTo(TELA_MOVIMENTACAO);
        assertThat(outro.getAttribute("modo")).isEqualTo("ajuste");
    }
}
