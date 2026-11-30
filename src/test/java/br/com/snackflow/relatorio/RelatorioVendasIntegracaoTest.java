package br.com.snackflow.relatorio;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.snackflow.TestcontainersConfiguration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relatorio de vendas com o MySQL real (Testcontainers), contra pedidos criados pelo proprio teste.
 *
 * <p>Isolamento: cada teste usa um periodo proprio, num ano passado que nenhum outro dado ocupa, entao
 * os totais do periodo sao so os pedidos do teste. Tudo roda em {@code @Transactional} e e desfeito ao
 * final (pedidos nao podem ser apagados, mas o rollback os descarta). Os status sao alterados com UPDATE
 * direto em pedidos, que dispara os mesmos triggers da procedure sp_alterar_status_pedido (baixa de
 * estoque VENDA, devolucao no cancelamento); a procedure em si nao e chamada porque ela faz COMMIT e
 * quebraria o rollback do teste. Nao usa dados do script de exemplo.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RelatorioVendasIntegracaoTest {

    @Autowired
    private RelatorioVendasService servico;

    @Autowired
    private JdbcTemplate jdbc;

    private String sufixo;
    private LocalDate dia1;
    private LocalDate dia2;
    private Integer funcionario;
    private Integer ingrediente;
    private Integer produtoA;
    private Integer produtoB;

    @BeforeEach
    void prepararDados() {
        long unico = System.nanoTime();
        sufixo = "-" + unico;
        dia1 = LocalDate.of(2001, 1, 1).plusDays(unico % 3000);
        dia2 = dia1.plusDays(1);
        jdbc.update("INSERT INTO funcionarios (nome, cargo, perfil, login, senha_hash) VALUES (?, 'teste', 'ADMIN', ?, 'hash')",
                "func-rel" + sufixo, "func-rel" + sufixo);
        funcionario = ultimoId();
        jdbc.update("INSERT INTO categorias (nome) VALUES (?)", "cat-rel" + sufixo);
        Integer categoria = ultimoId();
        jdbc.update("INSERT INTO ingredientes (nome, unidade, estoque_minimo, saldo_atual, custo_atual) "
                + "VALUES (?, 'G', 0, 100000, 2.0000)", "ing-rel" + sufixo);
        ingrediente = ultimoId();
        produtoA = criarProduto("prod-a" + sufixo, categoria, "10.00", "3");
        produtoB = criarProduto("prod-b" + sufixo, categoria, "15.00", "1");
    }

    // ---------- apoio ----------

    private Integer ultimoId() {
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    /** Produto com receita de um ingrediente: custo da unidade = quantidade x 2,00. */
    private Integer criarProduto(String nome, Integer categoria, String preco, String quantidadeNaReceita) {
        jdbc.update("INSERT INTO produtos (nome, id_categoria, preco) VALUES (?, ?, ?)", nome, categoria, preco);
        Integer id = ultimoId();
        jdbc.update("INSERT INTO produto_ingredientes (id_produto, id_ingrediente, quantidade) VALUES (?, ?, ?)",
                id, ingrediente, quantidadeNaReceita);
        return id;
    }

    private Integer criarPedido(LocalDateTime dataHora, Integer produto, int quantidade) {
        jdbc.update("INSERT INTO pedidos (id_funcionario, data_hora) VALUES (?, ?)", funcionario, dataHora);
        Integer pedido = ultimoId();
        jdbc.update("INSERT INTO itens_pedido (id_pedido, id_produto, quantidade) VALUES (?, ?, ?)", pedido, produto,
                quantidade);
        return pedido;
    }

    private void mudarStatus(Integer pedido, String status, String formaPagamento) {
        jdbc.update("UPDATE pedidos SET status = ?, forma_pagamento = COALESCE(?, forma_pagamento) "
                + "WHERE id_pedido = ?", status, formaPagamento, pedido);
    }

    private Integer pedidoEm(LocalDateTime dataHora, Integer produto, int quantidade, String forma, String... status) {
        Integer pedido = criarPedido(dataHora, produto, quantidade);
        for (int i = 0; i < status.length; i++) {
            mudarStatus(pedido, status[i], i == 0 ? forma : null);
        }
        return pedido;
    }

    private LocalDateTime em(LocalDate dia, int hora) {
        return dia.atTime(hora, 0);
    }

    // ---------- cenarios ----------

    @Test
    void deveCalcularOPeriodoComPedidosEmTodosOsStatus() {
        pedidoEm(em(dia1, 10), produtoA, 2, "PIX", "EM_PREPARO", "PRONTO", "ENTREGUE");
        pedidoEm(em(dia1, 11), produtoA, 1, "DINHEIRO", "EM_PREPARO");
        pedidoEm(em(dia2, 12), produtoB, 1, "PIX", "EM_PREPARO", "PRONTO");
        pedidoEm(em(dia2, 13), produtoA, 1, null);
        pedidoEm(em(dia1, 14), produtoA, 1, "PIX", "EM_PREPARO", "CANCELADO");
        pedidoEm(em(dia2, 15), produtoB, 1, null, "CANCELADO");

        RelatorioVendas relatorio = servico.gerar(dia1, dia2);

        assertThat(relatorio.inicio()).isEqualTo(dia1);
        assertThat(relatorio.fim()).isEqualTo(dia2);
        assertThat(relatorio.pedidos()).isEqualTo(3);
        assertThat(relatorio.faturamento()).isEqualByComparingTo("45.00");
        assertThat(relatorio.custo()).isEqualByComparingTo("20.00");
        assertThat(relatorio.lucro()).isEqualByComparingTo("25.00");
        assertThat(relatorio.ticketMedio()).isEqualByComparingTo("15.00");
        assertThat(relatorio.cancelados()).isEqualTo(2);
        assertThat(relatorio.valorCancelados()).isEqualByComparingTo("25.00");
        assertThat(relatorio.vazio()).isFalse();
    }

    @Test
    void deveSepararPorDiaComOsCanceladosEmColunaPropria() {
        pedidoEm(em(dia1, 10), produtoA, 2, "PIX", "EM_PREPARO", "PRONTO", "ENTREGUE");
        pedidoEm(em(dia1, 11), produtoA, 1, "DINHEIRO", "EM_PREPARO");
        pedidoEm(em(dia1, 14), produtoA, 1, "PIX", "EM_PREPARO", "CANCELADO");
        pedidoEm(em(dia2, 12), produtoB, 1, "PIX", "EM_PREPARO", "PRONTO");
        pedidoEm(em(dia2, 13), produtoA, 1, null);
        pedidoEm(em(dia2, 15), produtoB, 1, null, "CANCELADO");

        RelatorioVendas relatorio = servico.gerar(dia1, dia2);

        assertThat(relatorio.porDia()).hasSize(2);
        VendaPorDia primeiro = relatorio.porDia().get(0);
        assertThat(primeiro.dia()).isEqualTo(dia1);
        assertThat(primeiro.pedidos()).isEqualTo(2);
        assertThat(primeiro.faturamento()).isEqualByComparingTo("30.00");
        assertThat(primeiro.cancelados()).isEqualTo(1);
        assertThat(primeiro.valorCancelados()).isEqualByComparingTo("10.00");
        VendaPorDia segundo = relatorio.porDia().get(1);
        assertThat(segundo.dia()).isEqualTo(dia2);
        assertThat(segundo.pedidos()).isEqualTo(1);
        assertThat(segundo.faturamento()).isEqualByComparingTo("15.00");
        assertThat(segundo.cancelados()).isEqualTo(1);
        assertThat(segundo.valorCancelados()).isEqualByComparingTo("15.00");
    }

    @Test
    void deveAgruparPorFormaDePagamentoSoComOsPedidosQueContam() {
        pedidoEm(em(dia1, 10), produtoA, 2, "PIX", "EM_PREPARO", "PRONTO", "ENTREGUE");
        pedidoEm(em(dia1, 11), produtoA, 1, "DINHEIRO", "EM_PREPARO");
        pedidoEm(em(dia2, 12), produtoB, 1, "PIX", "EM_PREPARO", "PRONTO");
        pedidoEm(em(dia1, 14), produtoA, 1, "CREDITO", "EM_PREPARO", "CANCELADO");

        RelatorioVendas relatorio = servico.gerar(dia1, dia2);

        assertThat(relatorio.porForma()).hasSize(2);
        assertThat(relatorio.porForma().get(0).forma()).isEqualTo("PIX");
        assertThat(relatorio.porForma().get(0).pedidos()).isEqualTo(2);
        assertThat(relatorio.porForma().get(0).faturamento()).isEqualByComparingTo("35.00");
        assertThat(relatorio.porForma().get(1).forma()).isEqualTo("DINHEIRO");
        assertThat(relatorio.porForma().get(1).pedidos()).isEqualTo(1);
        assertThat(relatorio.porForma().get(1).faturamento()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveMontarORankingPorUnidadesSemContarCancelados() {
        pedidoEm(em(dia1, 10), produtoA, 2, "PIX", "EM_PREPARO", "PRONTO", "ENTREGUE");
        pedidoEm(em(dia1, 11), produtoA, 1, "DINHEIRO", "EM_PREPARO");
        pedidoEm(em(dia2, 12), produtoB, 1, "PIX", "EM_PREPARO", "PRONTO");
        pedidoEm(em(dia1, 14), produtoB, 5, "PIX", "EM_PREPARO", "CANCELADO");
        pedidoEm(em(dia2, 13), produtoB, 4, null);

        RelatorioVendas relatorio = servico.gerar(dia1, dia2);

        assertThat(relatorio.ranking()).hasSize(2);
        assertThat(relatorio.ranking().get(0).idProduto()).isEqualTo(produtoA);
        assertThat(relatorio.ranking().get(0).nome()).isEqualTo("prod-a" + sufixo);
        assertThat(relatorio.ranking().get(0).unidades()).isEqualTo(3);
        assertThat(relatorio.ranking().get(0).valor()).isEqualByComparingTo("30.00");
        assertThat(relatorio.ranking().get(1).idProduto()).isEqualTo(produtoB);
        assertThat(relatorio.ranking().get(1).unidades()).isEqualTo(1);
        assertThat(relatorio.ranking().get(1).valor()).isEqualByComparingTo("15.00");
    }

    @Test
    void deveIncluirOFimInclusivoEExcluirOQueEstaForaDoPeriodo() {
        pedidoEm(dia1.minusDays(1).atTime(LocalTime.of(23, 59, 59)), produtoA, 1, "PIX", "EM_PREPARO");
        pedidoEm(dia1.atStartOfDay(), produtoA, 1, "PIX", "EM_PREPARO");
        pedidoEm(dia1.atTime(LocalTime.of(23, 59, 59)), produtoA, 1, "PIX", "EM_PREPARO");
        pedidoEm(dia2.atStartOfDay(), produtoA, 1, "PIX", "EM_PREPARO");

        RelatorioVendas relatorio = servico.gerar(dia1, dia1);

        assertThat(relatorio.pedidos()).isEqualTo(2);
        assertThat(relatorio.faturamento()).isEqualByComparingTo("20.00");
        assertThat(relatorio.custo()).isEqualByComparingTo("12.00");
        assertThat(relatorio.lucro()).isEqualByComparingTo("8.00");
    }

    @Test
    void deveNaoContarPedidoAbertoEMostrarSoOsCanceladosQuandoNaoHaVendas() {
        pedidoEm(em(dia1, 10), produtoA, 1, null);
        pedidoEm(em(dia1, 11), produtoA, 1, null, "CANCELADO");

        RelatorioVendas relatorio = servico.gerar(dia1, dia1);

        assertThat(relatorio.pedidos()).isZero();
        assertThat(relatorio.faturamento()).isEqualByComparingTo("0.00");
        assertThat(relatorio.custo()).isEqualByComparingTo("0.00");
        assertThat(relatorio.lucro()).isEqualByComparingTo("0.00");
        assertThat(relatorio.ticketMedio()).isEqualByComparingTo("0.00");
        assertThat(relatorio.cancelados()).isEqualTo(1);
        assertThat(relatorio.valorCancelados()).isEqualByComparingTo("10.00");
        assertThat(relatorio.vazio()).isFalse();
        assertThat(relatorio.porForma()).isEmpty();
        assertThat(relatorio.ranking()).isEmpty();
        assertThat(relatorio.porDia()).hasSize(1);
        assertThat(relatorio.porDia().get(0).pedidos()).isZero();
        assertThat(relatorio.porDia().get(0).cancelados()).isEqualTo(1);
    }

    @Test
    void deveMostrarPeriodoSemMovimentoComoVazioSemErro() {
        RelatorioVendas relatorio = servico.gerar(dia1, dia2);

        assertThat(relatorio.vazio()).isTrue();
        assertThat(relatorio.pedidos()).isZero();
        assertThat(relatorio.faturamento()).isEqualByComparingTo("0.00");
        assertThat(relatorio.lucro()).isEqualByComparingTo("0.00");
        assertThat(relatorio.ticketMedio()).isEqualByComparingTo("0.00");
        assertThat(relatorio.porDia()).isEmpty();
        assertThat(relatorio.porForma()).isEmpty();
        assertThat(relatorio.ranking()).isEmpty();
    }

    @Test
    void deveUsarOCustoDaBaixaDeEstoqueNoMomentoDaVenda() {
        pedidoEm(em(dia1, 10), produtoA, 1, "PIX", "EM_PREPARO");
        jdbc.update("UPDATE ingredientes SET custo_atual = 5.0000 WHERE id_ingrediente = ?", ingrediente);
        pedidoEm(em(dia1, 11), produtoA, 1, "PIX", "EM_PREPARO");

        RelatorioVendas relatorio = servico.gerar(dia1, dia1);

        // primeira venda: 3 x 2,00 = 6,00; segunda: 3 x 5,00 = 15,00 (o custo gravado na saida VENDA)
        assertThat(relatorio.custo()).isEqualByComparingTo("21.00");
        assertThat(relatorio.lucro()).isEqualByComparingTo("-1.00");
    }
}
