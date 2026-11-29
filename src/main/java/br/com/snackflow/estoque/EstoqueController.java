package br.com.snackflow.estoque;

import br.com.snackflow.common.RegraNegocioException;
import br.com.snackflow.funcionario.UsuarioLogado;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Telas de estoque (/estoque, perfis ESTOQUE e ADMIN definidos em Tela.ESTOQUE_TELA). So traduz HTTP. */
@Controller
@RequestMapping("/estoque")
class EstoqueController {

    static final String MODO_COMPRA = "compra";
    static final String MODO_PERDA = "perda";
    static final String MODO_AJUSTE = "ajuste";

    private static final String TELA_LISTA = "estoque/lista";
    private static final String TELA_INGREDIENTE = "estoque/ingrediente-form";
    private static final String TELA_MOVIMENTACAO = "estoque/movimentacao-form";
    private static final String REDIRECT_LISTA = "redirect:/estoque";
    private static final String FORM = "form";
    private static final String OK = "ok";
    private static final String ERRO = "erro";
    private static final String PARAM_INGREDIENTE = "ingrediente";

    private final EstoqueService servico;

    EstoqueController(EstoqueService servico) {
        this.servico = servico;
    }

    // ------------------------------------------------------------------ lista

    @GetMapping
    String listar(@RequestParam(name = PARAM_INGREDIENTE, required = false) Integer ingrediente, Model modelo) {
        modelo.addAttribute("ingredientes", servico.listar());
        modelo.addAttribute("extrato", servico.extrato(ingrediente));
        modelo.addAttribute("filtro", ingrediente);
        modelo.addAttribute("limiteExtrato", EstoqueRepository.LIMITE_EXTRATO);
        return TELA_LISTA;
    }

    // ------------------------------------------------------------ ingredientes

    @GetMapping("/ingredientes/novo")
    String novoIngrediente(Model modelo) {
        modelo.addAttribute(FORM, new IngredienteForm());
        prepararIngrediente(modelo, false, "/estoque/ingredientes/novo");
        return TELA_INGREDIENTE;
    }

    @PostMapping("/ingredientes/novo")
    String cadastrarIngrediente(@Valid @ModelAttribute(FORM) IngredienteForm form, BindingResult erros,
                                Model modelo, RedirectAttributes flash) {
        String acao = "/estoque/ingredientes/novo";
        if (!erros.hasErrors()) {
            try {
                servico.cadastrarIngrediente(form);
                flash.addFlashAttribute(OK, "Ingrediente cadastrado.");
                return REDIRECT_LISTA;
            } catch (RegraNegocioException erro) {
                modelo.addAttribute(ERRO, erro.getMessage());
            }
        }
        prepararIngrediente(modelo, false, acao);
        return TELA_INGREDIENTE;
    }

    @GetMapping("/ingredientes/{id}/editar")
    String editarIngrediente(@PathVariable("id") Integer id, Model modelo) {
        modelo.addAttribute(FORM, servico.formularioDe(id));
        prepararIngrediente(modelo, true, "/estoque/ingredientes/" + id + "/editar");
        return TELA_INGREDIENTE;
    }

    @PostMapping("/ingredientes/{id}/editar")
    String atualizarIngrediente(@PathVariable("id") Integer id, @Valid @ModelAttribute(FORM) IngredienteForm form,
                                BindingResult erros, Model modelo, RedirectAttributes flash) {
        String acao = "/estoque/ingredientes/" + id + "/editar";
        if (!erros.hasErrors()) {
            try {
                servico.atualizarIngrediente(id, form);
                flash.addFlashAttribute(OK, "Ingrediente atualizado.");
                return REDIRECT_LISTA;
            } catch (RegraNegocioException erro) {
                modelo.addAttribute(ERRO, erro.getMessage());
            }
        }
        prepararIngrediente(modelo, true, acao);
        return TELA_INGREDIENTE;
    }

    @PostMapping("/ingredientes/{id}/inativar")
    String inativarIngrediente(@PathVariable("id") Integer id, RedirectAttributes flash) {
        return alterarSituacao(id, false, flash, "Ingrediente inativado.");
    }

    @PostMapping("/ingredientes/{id}/ativar")
    String ativarIngrediente(@PathVariable("id") Integer id, RedirectAttributes flash) {
        return alterarSituacao(id, true, flash, "Ingrediente reativado.");
    }

    private String alterarSituacao(Integer id, boolean ativo, RedirectAttributes flash, String mensagemOk) {
        try {
            servico.alterarSituacao(id, ativo);
            flash.addFlashAttribute(OK, mensagemOk);
        } catch (RegraNegocioException erro) {
            flash.addFlashAttribute(ERRO, erro.getMessage());
        }
        return REDIRECT_LISTA;
    }

    // ------------------------------------------------------------ movimentacoes

    @GetMapping("/compra")
    String novaCompra(@RequestParam(name = PARAM_INGREDIENTE, required = false) Integer ingrediente, Model modelo) {
        CompraForm form = new CompraForm();
        form.setIdIngrediente(ingrediente);
        modelo.addAttribute(FORM, form);
        prepararMovimentacao(modelo, MODO_COMPRA);
        return TELA_MOVIMENTACAO;
    }

    @PostMapping("/compra")
    String registrarCompra(@Valid @ModelAttribute(FORM) CompraForm form, BindingResult erros,
                           @AuthenticationPrincipal UsuarioLogado usuario, Model modelo, RedirectAttributes flash) {
        return processar(erros, () -> servico.registrarCompra(form, usuario), MODO_COMPRA, modelo, flash,
                "Compra registrada.");
    }

    @GetMapping("/perda")
    String novaPerda(@RequestParam(name = PARAM_INGREDIENTE, required = false) Integer ingrediente, Model modelo) {
        MovimentacaoForm form = new MovimentacaoForm();
        form.setIdIngrediente(ingrediente);
        modelo.addAttribute(FORM, form);
        prepararMovimentacao(modelo, MODO_PERDA);
        return TELA_MOVIMENTACAO;
    }

    @PostMapping("/perda")
    String registrarPerda(@Valid @ModelAttribute(FORM) MovimentacaoForm form, BindingResult erros,
                          @AuthenticationPrincipal UsuarioLogado usuario, Model modelo, RedirectAttributes flash) {
        return processar(erros, () -> servico.registrarPerda(form, usuario), MODO_PERDA, modelo, flash,
                "Perda registrada.");
    }

    @GetMapping("/ajuste")
    String novoAjuste(@RequestParam(name = PARAM_INGREDIENTE, required = false) Integer ingrediente, Model modelo) {
        AjusteForm form = new AjusteForm();
        form.setIdIngrediente(ingrediente);
        modelo.addAttribute(FORM, form);
        prepararMovimentacao(modelo, MODO_AJUSTE);
        return TELA_MOVIMENTACAO;
    }

    @PostMapping("/ajuste")
    String registrarAjuste(@Valid @ModelAttribute(FORM) AjusteForm form, BindingResult erros,
                           @AuthenticationPrincipal UsuarioLogado usuario, Model modelo, RedirectAttributes flash) {
        return processar(erros, () -> servico.registrarAjuste(form, usuario), MODO_AJUSTE, modelo, flash,
                "Ajuste registrado.");
    }

    private String processar(BindingResult erros, Runnable operacao, String modo, Model modelo,
                             RedirectAttributes flash, String mensagemOk) {
        if (!erros.hasErrors()) {
            try {
                operacao.run();
                flash.addFlashAttribute(OK, mensagemOk);
                return REDIRECT_LISTA;
            } catch (RegraNegocioException erro) {
                modelo.addAttribute(ERRO, erro.getMessage());
            }
        }
        prepararMovimentacao(modelo, modo);
        return TELA_MOVIMENTACAO;
    }

    // ------------------------------------------------------------------- apoio

    private void prepararIngrediente(Model modelo, boolean edicao, String acao) {
        Map<Unidade, String> unidades = new LinkedHashMap<>();
        for (Unidade unidade : Unidade.values()) {
            unidades.put(unidade, unidade.getDescricao());
        }
        modelo.addAttribute("edicao", edicao);
        modelo.addAttribute("acao", acao);
        modelo.addAttribute("unidades", unidades);
    }

    private void prepararMovimentacao(Model modelo, String modo) {
        Map<UnidadeCompra, String> unidadesCompra = new LinkedHashMap<>();
        for (UnidadeCompra unidade : UnidadeCompra.values()) {
            unidadesCompra.put(unidade, unidade.getDescricao());
        }
        Map<TipoMovimentacao, String> sentidos = new LinkedHashMap<>();
        for (TipoMovimentacao tipo : TipoMovimentacao.values()) {
            sentidos.put(tipo, tipo.getDescricao());
        }
        modelo.addAttribute("modo", modo);
        modelo.addAttribute("acao", "/estoque/" + modo);
        modelo.addAttribute("titulo", switch (modo) {
            case MODO_COMPRA -> "Lançar compra";
            case MODO_PERDA -> "Registrar perda";
            default -> "Registrar ajuste";
        });
        modelo.addAttribute("ingredientes", servico.opcoesDeIngredientes());
        modelo.addAttribute("unidadesCompra", unidadesCompra);
        modelo.addAttribute("sentidos", sentidos);
    }
}
