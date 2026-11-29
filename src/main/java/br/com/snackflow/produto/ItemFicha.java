package br.com.snackflow.produto;

import java.math.BigDecimal;

/** Linha da ficha tecnica: quantidade do ingrediente consumida por unidade vendida. */
public record ItemFicha(Integer idIngrediente, String nome, String unidade, BigDecimal quantidade,
                        boolean ingredienteAtivo) {
}
