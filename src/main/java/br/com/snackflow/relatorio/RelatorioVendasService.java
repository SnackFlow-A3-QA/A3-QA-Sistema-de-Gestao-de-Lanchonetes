package br.com.snackflow.relatorio;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Relatorio de vendas (ADMIN). Periodo com datas inicial e final inclusivas na tela; a consulta usa
 * {@code data_hora >= inicio} e {@code data_hora < fim + 1 dia}. Sem datas, vale o periodo padrao de 30 dias
 * terminando hoje. Periodo invertido e recusado.
 *
 * <p>Venda e o pedido em EM_PREPARO, PRONTO ou ENTREGUE (ABERTO nunca conta); CANCELADO aparece em
 * colunas proprias e fica fora do faturamento. Lucro = faturamento menos o custo das saidas VENDA desses
 * pedidos. Ticket medio = faturamento / pedidos (zero quando nao ha pedidos).
 */
@Service
class RelatorioVendasService {

    static final String MENSAGEM_PERIODO_INVERTIDO = "A data inicial não pode ser maior que a data final.";
    static final int DIAS_DO_PERIODO_PADRAO = 30;
    static final int TAMANHO_DO_RANKING = 10;

    private static final int CASAS = 2;

    private final RelatorioVendasRepository repositorio;
    private final Clock relogio;

    @Autowired
    RelatorioVendasService(RelatorioVendasRepository repositorio) {
        this(repositorio, Clock.systemDefaultZone());
    }

    /** Relogio injetavel para os testes fixarem "hoje". */
    RelatorioVendasService(RelatorioVendasRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    /** Datas nulas assumem o padrao: fim = hoje e inicio = 29 dias antes do fim (30 dias contando os dois). */
    RelatorioVendas gerar(LocalDate inicioInformado, LocalDate fimInformado) {
        LocalDate fim = fimInformado != null ? fimInformado : LocalDate.now(relogio);
        LocalDate inicio = inicioInformado != null ? inicioInformado : fim.minusDays(DIAS_DO_PERIODO_PADRAO - 1L);
        if (inicio.isAfter(fim)) {
            throw new RegraNegocioException(MENSAGEM_PERIODO_INVERTIDO);
        }
        LocalDateTime de = inicio.atStartOfDay();
        LocalDateTime ate = fim.plusDays(1).atStartOfDay();

        TotaisVendas totais = repositorio.totais(de, ate);
        BigDecimal custo = repositorio.custoDasVendas(de, ate).setScale(CASAS, RoundingMode.HALF_UP);
        BigDecimal lucro = totais.faturamento().subtract(custo);
        return new RelatorioVendas(inicio, fim, totais.pedidos(), totais.faturamento(), custo, lucro,
                ticketMedio(totais), totais.cancelados(), totais.valorCancelados(),
                repositorio.porDia(de, ate), repositorio.porFormaDePagamento(de, ate),
                repositorio.ranking(de, ate, TAMANHO_DO_RANKING));
    }

    private static BigDecimal ticketMedio(TotaisVendas totais) {
        if (totais.pedidos() == 0) {
            return BigDecimal.ZERO.setScale(CASAS);
        }
        return totais.faturamento().divide(BigDecimal.valueOf(totais.pedidos()), CASAS, RoundingMode.HALF_UP);
    }
}
