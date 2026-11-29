package br.com.snackflow.relatorio;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Relatorio de estoque (ADMIN): sugestao de reposicao e perdas e ajustes de um periodo.
 *
 * <p>Periodo: datas inclusivas na tela; a consulta usa data_hora &lt; fim + 1 dia. Sem datas, vale o
 * padrao de 30 dias terminando hoje (hoje e os 29 dias anteriores). Periodo invertido e rejeitado.
 */
@Service
class RelatorioEstoqueService {

    static final String MENSAGEM_PERIODO_INVERTIDO = "A data inicial não pode ser posterior à data final.";
    static final int DIAS_PADRAO = 30;

    private static final String MOTIVO_PERDA = "PERDA";
    private static final String TIPO_ENTRADA = "ENTRADA";

    private final RelatorioEstoqueRepository repositorio;
    private final Clock relogio;

    @Autowired
    RelatorioEstoqueService(RelatorioEstoqueRepository repositorio) {
        this(repositorio, Clock.systemDefaultZone());
    }

    RelatorioEstoqueService(RelatorioEstoqueRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    /** Sugestao = maior valor entre 0 e (2 x minimo - saldo), para ativos com saldo menor que o minimo. */
    List<ReposicaoSugerida> sugerirReposicao() {
        return repositorio.listarAbaixoDoMinimo().stream()
                .map(i -> new ReposicaoSugerida(i.id(), i.nome(), i.unidade(), i.saldo(), i.estoqueMinimo(),
                        sugestao(i.estoqueMinimo(), i.saldo())))
                .toList();
    }

    RelatorioPerdasAjustes perdasEAjustes(LocalDate inicio, LocalDate fim) {
        LocalDate fimEfetivo = fim != null ? fim : LocalDate.now(relogio);
        LocalDate inicioEfetivo = inicio != null ? inicio : fimEfetivo.minusDays(DIAS_PADRAO - 1L);
        if (inicioEfetivo.isAfter(fimEfetivo)) {
            throw new RegraNegocioException(MENSAGEM_PERIODO_INVERTIDO);
        }

        List<PerdaAjuste> todas = repositorio.buscarPerdasEAjustes(inicioEfetivo.atStartOfDay(),
                fimEfetivo.plusDays(1).atStartOfDay());
        List<PerdaAjuste> perdas = todas.stream().filter(m -> MOTIVO_PERDA.equals(m.motivo())).toList();
        List<PerdaAjuste> ajustes = todas.stream().filter(m -> !MOTIVO_PERDA.equals(m.motivo())).toList();

        return new RelatorioPerdasAjustes(inicioEfetivo, fimEfetivo, perdas, total(perdas, false), ajustes,
                total(ajustes, true));
    }

    private static BigDecimal sugestao(BigDecimal minimo, BigDecimal saldo) {
        BigDecimal valor = minimo.multiply(BigDecimal.TWO).subtract(saldo);
        return valor.signum() < 0 ? BigDecimal.ZERO : valor;
    }

    /** Soma de quantidade x custo; com sinal (entrada positiva, saida negativa) so nos ajustes. */
    private static BigDecimal total(List<PerdaAjuste> movimentos, boolean comSinal) {
        BigDecimal soma = BigDecimal.ZERO;
        for (PerdaAjuste m : movimentos) {
            BigDecimal custo = m.custoUnitario() == null ? BigDecimal.ZERO : m.custoUnitario();
            BigDecimal valor = m.quantidade().multiply(custo);
            soma = comSinal && !TIPO_ENTRADA.equals(m.tipo()) ? soma.subtract(valor) : soma.add(valor);
        }
        return soma.setScale(2, RoundingMode.HALF_UP);
    }
}
