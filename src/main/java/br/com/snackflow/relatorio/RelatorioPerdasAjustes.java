package br.com.snackflow.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Perdas e ajustes de um periodo (datas inclusivas). totalPerdas e o valor perdido (quantidade x custo);
 * totalAjustes e o impacto liquido no valor do estoque (entradas menos saidas).
 */
public record RelatorioPerdasAjustes(LocalDate inicio, LocalDate fim, List<PerdaAjuste> perdas,
                                     BigDecimal totalPerdas, List<PerdaAjuste> ajustes, BigDecimal totalAjustes) {
}
