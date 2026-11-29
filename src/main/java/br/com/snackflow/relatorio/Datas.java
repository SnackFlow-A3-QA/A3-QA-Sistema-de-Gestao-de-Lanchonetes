package br.com.snackflow.relatorio;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Formatacao de datas para a tela (dia/mes/ano), sem depender de utilitarios do Thymeleaf. */
final class Datas {

    private static final DateTimeFormatter DIA_MES_ANO = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Datas() {
    }

    static String formatar(LocalDate data) {
        return DIA_MES_ANO.format(data);
    }
}
