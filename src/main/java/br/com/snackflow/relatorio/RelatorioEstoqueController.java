package br.com.snackflow.relatorio;

import br.com.snackflow.common.RegraNegocioException;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Relatorio de estoque (GET /relatorios/estoque). O acesso ADMIN vem de Tela.RELATORIOS, que cobre
 * /relatorios e tudo abaixo. So traduz HTTP; independente do relatorio de vendas.
 */
@Controller
@RequestMapping("/relatorios/estoque")
class RelatorioEstoqueController {

    private static final String TELA = "relatorio/estoque";

    private final RelatorioEstoqueService servico;

    RelatorioEstoqueController(RelatorioEstoqueService servico) {
        this.servico = servico;
    }

    @GetMapping
    String exibir(@RequestParam(name = "inicio", required = false)
                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                  @RequestParam(name = "fim", required = false)
                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim, Model modelo) {
        modelo.addAttribute("reposicao", servico.sugerirReposicao());
        try {
            RelatorioPerdasAjustes relatorio = servico.perdasEAjustes(inicio, fim);
            modelo.addAttribute("relatorio", relatorio);
            modelo.addAttribute("inicio", relatorio.inicio());
            modelo.addAttribute("fim", relatorio.fim());
        } catch (RegraNegocioException erro) {
            modelo.addAttribute("erro", erro.getMessage());
            modelo.addAttribute("inicio", inicio);
            modelo.addAttribute("fim", fim);
        }
        return TELA;
    }
}
