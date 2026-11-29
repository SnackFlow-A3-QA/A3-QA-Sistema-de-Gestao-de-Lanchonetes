package br.com.snackflow.estoque;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Linha do extrato imutavel (movimentacoes_estoque). tipo e motivo vem do banco como texto. */
public record MovimentacaoExtrato(Integer id, LocalDateTime dataHora, String ingrediente, Unidade unidade,
                                  String tipo, String motivo, BigDecimal quantidade, BigDecimal custoUnitario,
                                  String observacao, String responsavel, Integer idPedido) {
}
