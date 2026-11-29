package br.com.snackflow.produto;

import br.com.snackflow.common.RegraNegocioException;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Telas de produtos (/produtos, perfil ADMIN definido em Tela.PRODUTOS): lista, cadastro, edicao,
 * ficha tecnica e opcoes. O Controller so traduz HTTP; as regras ficam nos Services.
 */
@Controller
@RequestMapping("/produtos")
class ProdutoController {

    static final String OK_CADASTRADO = "Produto cadastrado. Monte a receita para poder vendê-lo.";
    static final String OK_ATUALIZADO = "Produto atualizado.";
    static final String OK_INATIVADO = "Produto inativado. O histórico de vendas foi preservado.";
    static final String OK_REATIVADO = "Produto reativado.";
    static final String OK_ITEM_SALVO = "Ingrediente salvo na receita.";
    static final String OK_ITEM_REMOVIDO = "Ingrediente removido da receita.";
    static final String OK_OPCAO_CRIADA = "Opção cadastrada.";
    static final String OK_OPCAO_INATIVADA = "Opção inativada.";
    static final String OK_OPCAO_REATIVADA = "Opção reativada.";
    static final String OK_PRECO_APLICADO = "Preço atualizado para R$ ";

    private static final String TELA_LISTA = "produto/lista";
    private static final String TELA_FORM = "produto/form";
    private static final String TELA_FICHA = "produto/ficha";
    private static final String TELA_OPCOES = "produto/opcoes";
    private static final String TELA_SIMULADOR = "produto/simulador";
    private static final String REDIRECT_LISTA = "redirect:/produtos";
    private static final String FORM_FICHA = "fichaForm";
    private static final String FORM_OPCAO = "opcaoForm";
    private static final String FORM_SIMULADOR = "simuladorForm";

    private final ProdutoService servico;
    private final ProdutoFichaService fichaServico;
    private final ProdutoSimuladorService simuladorServico;

    ProdutoController(ProdutoService servico, ProdutoFichaService fichaServico, ProdutoSimuladorService simuladorServico) {
        this.servico = servico;
        this.fichaServico = fichaServico;
        this.simuladorServico = simuladorServico;
    }

    // ---------- lista e cadastro ----------

    @GetMapping
    String listar(Model modelo) {
        modelo.addAttribute("produtos", servico.listar());
        return TELA_LISTA;
    }

    @GetMapping("/novo")
    String novo(Model modelo) {
        modelo.addAttribute("form", new ProdutoForm());
        prepararFormulario(modelo, false, "/produtos/novo");
        return TELA_FORM;
    }

    @PostMapping("/novo")
    String cadastrar(@Valid @ModelAttribute("form") ProdutoForm form, BindingResult erros, Model modelo,
                     RedirectAttributes flash) {
        if (erros.hasErrors()) {
            prepararFormulario(modelo, false, "/produtos/novo");
            return TELA_FORM;
        }
        Integer id;
        try {
            id = servico.cadastrar(form);
        } catch (RegraNegocioException erro) {
            modelo.addAttribute("erro", erro.getMessage());
            prepararFormulario(modelo, false, "/produtos/novo");
            return TELA_FORM;
        }
        flash.addFlashAttribute("ok", OK_CADASTRADO);
        return redirecionarParaFicha(id);
    }

    // ---------- edicao e situacao ----------

    @GetMapping("/{id}/editar")
    String editar(@PathVariable("id") Integer id, Model modelo) {
        modelo.addAttribute("form", servico.formularioDe(id));
        prepararFormulario(modelo, true, "/produtos/" + id + "/editar");
        return TELA_FORM;
    }

    @PostMapping("/{id}/editar")
    String atualizar(@PathVariable("id") Integer id, @Valid @ModelAttribute("form") ProdutoForm form,
                     BindingResult erros, Model modelo, RedirectAttributes flash) {
        String acao = "/produtos/" + id + "/editar";
        if (erros.hasErrors()) {
            prepararFormulario(modelo, true, acao);
            return TELA_FORM;
        }
        try {
            servico.atualizar(id, form);
        } catch (RegraNegocioException erro) {
            modelo.addAttribute("erro", erro.getMessage());
            prepararFormulario(modelo, true, acao);
            return TELA_FORM;
        }
        flash.addFlashAttribute("ok", OK_ATUALIZADO);
        return REDIRECT_LISTA;
    }

    @PostMapping("/{id}/inativar")
    String inativar(@PathVariable("id") Integer id, RedirectAttributes flash) {
        return alterarSituacao(id, false, flash, OK_INATIVADO);
    }

    @PostMapping("/{id}/ativar")
    String ativar(@PathVariable("id") Integer id, RedirectAttributes flash) {
        return alterarSituacao(id, true, flash, OK_REATIVADO);
    }

    // ---------- ficha tecnica ----------

    @GetMapping("/{id}/ficha")
    String ficha(@PathVariable("id") Integer id, Model modelo) {
        return telaFicha(id, modelo);
    }

    @PostMapping("/{id}/ficha/itens")
    String salvarItem(@PathVariable("id") Integer id, @Valid @ModelAttribute(FORM_FICHA) FichaForm form,
                      BindingResult erros, Model modelo, RedirectAttributes flash) {
        if (erros.hasErrors()) {
            return telaFicha(id, modelo);
        }
        try {
            fichaServico.salvarItem(id, form);
        } catch (RegraNegocioException erro) {
            modelo.addAttribute("erro", erro.getMessage());
            return telaFicha(id, modelo);
        }
        flash.addFlashAttribute("ok", OK_ITEM_SALVO);
        return redirecionarParaFicha(id);
    }

    @PostMapping("/{id}/ficha/itens/{idIngrediente}/remover")
    String removerItem(@PathVariable("id") Integer id, @PathVariable("idIngrediente") Integer idIngrediente,
                       RedirectAttributes flash) {
        try {
            fichaServico.removerItem(id, idIngrediente);
            flash.addFlashAttribute("ok", OK_ITEM_REMOVIDO);
        } catch (RegraNegocioException erro) {
            flash.addFlashAttribute("erro", erro.getMessage());
        }
        return redirecionarParaFicha(id);
    }

    // ---------- opcoes ----------

    @GetMapping("/{id}/opcoes")
    String opcoes(@PathVariable("id") Integer id, Model modelo) {
        return telaOpcoes(id, modelo);
    }

    @PostMapping("/{id}/opcoes")
    String adicionarOpcao(@PathVariable("id") Integer id, @Valid @ModelAttribute(FORM_OPCAO) OpcaoForm form,
                          BindingResult erros, Model modelo, RedirectAttributes flash) {
        if (erros.hasErrors()) {
            return telaOpcoes(id, modelo);
        }
        try {
            fichaServico.adicionarOpcao(id, form);
        } catch (RegraNegocioException erro) {
            modelo.addAttribute("erro", erro.getMessage());
            return telaOpcoes(id, modelo);
        }
        flash.addFlashAttribute("ok", OK_OPCAO_CRIADA);
        return redirecionarParaOpcoes(id);
    }

    @PostMapping("/{id}/opcoes/{idOpcao}/inativar")
    String inativarOpcao(@PathVariable("id") Integer id, @PathVariable("idOpcao") Integer idOpcao,
                         RedirectAttributes flash) {
        return alterarSituacaoDaOpcao(id, idOpcao, false, flash, OK_OPCAO_INATIVADA);
    }

    @PostMapping("/{id}/opcoes/{idOpcao}/ativar")
    String ativarOpcao(@PathVariable("id") Integer id, @PathVariable("idOpcao") Integer idOpcao,
                       RedirectAttributes flash) {
        return alterarSituacaoDaOpcao(id, idOpcao, true, flash, OK_OPCAO_REATIVADA);
    }

    // ---------- simulador de preco ----------

    @GetMapping("/{id}/simulador")
    String simulador(@PathVariable("id") Integer id, Model modelo) {
        return telaSimulador(id, modelo);
    }

    @PostMapping("/{id}/simulador")
    String simular(@PathVariable("id") Integer id, @Valid @ModelAttribute(FORM_SIMULADOR) SimuladorForm form,
                   BindingResult erros, Model modelo) {
        if (!erros.hasErrors()) {
            try {
                modelo.addAttribute("simulacao", simuladorServico.simular(id, form.getMargem()));
            } catch (RegraNegocioException erro) {
                modelo.addAttribute("erro", erro.getMessage());
            }
        }
        return telaSimulador(id, modelo);
    }

    @PostMapping("/{id}/simulador/aplicar")
    String aplicarPreco(@PathVariable("id") Integer id, @ModelAttribute(FORM_SIMULADOR) SimuladorForm form,
                        RedirectAttributes flash) {
        try {
            BigDecimal novoPreco = simuladorServico.aplicar(id, form.getMargem());
            flash.addFlashAttribute("ok", OK_PRECO_APLICADO + Numeros.formatar(novoPreco, 2) + ".");
        } catch (RegraNegocioException erro) {
            flash.addFlashAttribute("erro", erro.getMessage());
        }
        return "redirect:/produtos/" + id + "/simulador";
    }

    // ---------- apoio ----------

    private String alterarSituacao(Integer id, boolean ativo, RedirectAttributes flash, String mensagemOk) {
        try {
            servico.alterarSituacao(id, ativo);
            flash.addFlashAttribute("ok", mensagemOk);
        } catch (RegraNegocioException erro) {
            flash.addFlashAttribute("erro", erro.getMessage());
        }
        return REDIRECT_LISTA;
    }

    private String alterarSituacaoDaOpcao(Integer id, Integer idOpcao, boolean ativo, RedirectAttributes flash,
                                          String mensagemOk) {
        try {
            fichaServico.alterarSituacaoOpcao(id, idOpcao, ativo);
            flash.addFlashAttribute("ok", mensagemOk);
        } catch (RegraNegocioException erro) {
            flash.addFlashAttribute("erro", erro.getMessage());
        }
        return redirecionarParaOpcoes(id);
    }

    private String telaFicha(Integer id, Model modelo) {
        modelo.addAttribute("produto", servico.detalhe(id));
        modelo.addAttribute("receita", fichaServico.receita(id));
        modelo.addAttribute("ingredientes", fichaServico.ingredientesParaSelecao());
        if (!modelo.containsAttribute(FORM_FICHA)) {
            modelo.addAttribute(FORM_FICHA, new FichaForm());
        }
        return TELA_FICHA;
    }

    private String telaOpcoes(Integer id, Model modelo) {
        modelo.addAttribute("produto", servico.detalhe(id));
        modelo.addAttribute("opcoes", fichaServico.opcoes(id));
        modelo.addAttribute("ingredientes", fichaServico.ingredientesParaSelecao());
        modelo.addAttribute("tipos", tiposDeOpcao());
        if (!modelo.containsAttribute(FORM_OPCAO)) {
            modelo.addAttribute(FORM_OPCAO, new OpcaoForm());
        }
        return TELA_OPCOES;
    }

    private String telaSimulador(Integer id, Model modelo) {
        modelo.addAttribute("produto", servico.detalhe(id));
        if (!modelo.containsAttribute(FORM_SIMULADOR)) {
            modelo.addAttribute(FORM_SIMULADOR, new SimuladorForm());
        }
        return TELA_SIMULADOR;
    }

    private void prepararFormulario(Model modelo, boolean edicao, String acao) {
        modelo.addAttribute("edicao", edicao);
        modelo.addAttribute("acao", acao);
        modelo.addAttribute("categorias", servico.categoriasParaSelecao());
    }

    private Map<String, String> tiposDeOpcao() {
        Map<String, String> tipos = new LinkedHashMap<>();
        tipos.put(OpcaoProduto.TIPO_ADICIONAL, "Adicional (acrescenta um ingrediente)");
        tipos.put(OpcaoProduto.TIPO_REMOVER, "Remover (tira um ingrediente da receita)");
        return tipos;
    }

    private String redirecionarParaFicha(Integer id) {
        return "redirect:/produtos/" + id + "/ficha";
    }

    private String redirecionarParaOpcoes(Integer id) {
        return "redirect:/produtos/" + id + "/opcoes";
    }
}
