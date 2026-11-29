package br.com.snackflow.relatorio;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Movimentacao de motivo PERDA ou AJUSTE (tipo e motivo vem do banco como texto). */
public record PerdaAjuste(Integer id, LocalDateTime dataHora, String ingrediente, String unidade, String tipo,
                          String motivo, BigDecimal quantidade, BigDecimal custoUnitario, String justificativa,
                          String responsavel) {
}
