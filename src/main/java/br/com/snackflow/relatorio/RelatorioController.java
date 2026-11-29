package br.com.snackflow.relatorio;

import br.com.snackflow.common.RegraNegocioException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Tela do relatorio de vendas: somente {@code GET /relatorios} (perfil ADMIN, herdado de Tela.RELATORIOS).
 * Nao mapeia curinga: {@code /relatorios/estoque} e outro controller, independente. O Controller so traduz
 * HTTP (le as datas e mostra o resultado ou a mensagem); as regras ficam no Service.
 */
@Controller
class RelatorioController {

    static final String MENSAGEM_DATA_INVALIDA = "Informe uma data válida.";

    private static final String TELA = "relatorio/vendas";

    private final RelatorioVendasService servico;

    RelatorioController(RelatorioVendasService servico) {
        this.servico = servico;
    }

    @GetMapping("/relatorios")
    String vendas(@RequestParam(value = "inicio", required = false) String inicio,
                  @RequestParam(value = "fim", required = false) String fim, Model modelo) {
        try {
            RelatorioVendas relatorio = servico.gerar(lerData(inicio), lerData(fim));
            modelo.addAttribute("relatorio", relatorio);
            modelo.addAttribute("inicio", relatorio.inicio());
            modelo.addAttribute("fim", relatorio.fim());
        } catch (RegraNegocioException erro) {
            modelo.addAttribute("erro", erro.getMessage());
            modelo.addAttribute("inicio", inicio == null ? "" : inicio);
            modelo.addAttribute("fim", fim == null ? "" : fim);
        }
        return TELA;
    }

    /** Em branco vale "nao informada" (o Service aplica o periodo padrao); texto que nao e data e recusado. */
    private static LocalDate lerData(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(texto.trim());
        } catch (DateTimeParseException erro) {
            throw new RegraNegocioException(MENSAGEM_DATA_INVALIDA, erro);
        }
    }
}
