package br.com.snackflow.estoque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.common.ErrosDoBanco;
import br.com.snackflow.common.RegraNegocioException;
import br.com.snackflow.funcionario.Funcionario;
import br.com.snackflow.funcionario.FuncionarioRepository;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Estoque com o MySQL real (triggers de movimentacoes_estoque e view). Cada teste cria o proprio
 * funcionario e os proprios ingredientes com nomes unicos e e desfeito ao final (@Transactional):
 * movimentacoes nao podem ser apagadas, entao o rollback e a unica limpeza. Nao chama a procedure.
 * Nao depende dos dados de exemplo nem conta registros globais.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class EstoqueIntegracaoTest {

    @Autowired
    private EstoqueService servico;

    @Autowired
    private EstoqueRepository estoque;

    @Autowired
    private IngredienteRepository ingredientes;

    @Autowired
    private FuncionarioRepository funcionarios;

    private UsuarioLogado usuario;
    private String sufixo;
    private int contador;

    @BeforeEach
    void preparar() {
        sufixo = String.valueOf(System.nanoTime());
        Funcionario funcionario = funcionarios.saveAndFlush(
                new Funcionario("Estoquista " + sufixo, "Estoquista", Perfil.ESTOQUE, "it-est-" + sufixo, "hash"));
        usuario = UsuarioLogado.de(funcionario);
    }

    // ------------------------------------------------------------------ apoio

    private IngredienteForm formIngrediente(String nome, Unidade unidade, String minimo) {
        IngredienteForm form = new IngredienteForm();
        form.setNome(nome);
        form.setUnidade(unidade);
        form.setEstoqueMinimo(minimo);
        return form;
    }

    private String nomeUnico() {
        contador++;
        return "item-" + sufixo + "-" + contador;
    }

    private Integer criarIngrediente(Unidade unidade, String minimo) {
        String nome = nomeUnico();
        servico.cadastrarIngrediente(formIngrediente(nome, unidade, minimo));
        return ingredientes.findByNome(nome).orElseThrow().getId();
    }

    private void comprar(Integer id, String quantidade, UnidadeCompra unidade, String custo) {
        CompraForm form = new CompraForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidade);
        form.setUnidadeCompra(unidade);
        form.setCustoUnitario(custo);
        servico.registrarCompra(form, usuario);
    }

    private void perder(Integer id, String quantidade, String justificativa) {
        MovimentacaoForm form = new MovimentacaoForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidade);
        form.setJustificativa(justificativa);
        servico.registrarPerda(form, usuario);
    }

    private void ajustar(Integer id, String quantidade, String justificativa, TipoMovimentacao tipo) {
        AjusteForm form = new AjusteForm();
        form.setIdIngrediente(id);
        form.setQuantidade(quantidade);
        form.setJustificativa(justificativa);
        form.setTipo(tipo);
        servico.registrarAjuste(form, usuario);
    }

    private IngredienteEstoque estadoDe(Integer id) {
        return estoque.buscarIngrediente(id).orElseThrow();
    }

    private LinhaEstoque linhaDe(Integer id) {
        return servico.listar().stream().filter(l -> l.id().equals(id)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------- custo e conversao

    @Test
    void deveCalcularOCustoMedioPonderadoDeDuasCompras() {
        Integer id = criarIngrediente(Unidade.G, "10");

        comprar(id, "50", UnidadeCompra.BASE, "4,00");
        comprar(id, "50", UnidadeCompra.BASE, "5,00");

        IngredienteEstoque estado = estadoDe(id);
        assertThat(estado.saldo()).isEqualByComparingTo("100");
        assertThat(estado.custoAtual()).isEqualByComparingTo("4.5000");
    }

    @Test
    void deveConverterCompraEmQuilogramaEGravarOCustoPorGrama() {
        Integer id = criarIngrediente(Unidade.G, "10");

        comprar(id, "2", UnidadeCompra.KG, "25,90");

        IngredienteEstoque estado = estadoDe(id);
        assertThat(estado.saldo()).isEqualByComparingTo("2000");
        assertThat(estado.custoAtual()).isEqualByComparingTo("0.0259");
        assertThat(servico.extrato(id)).singleElement().satisfies(mov -> {
            assertThat(mov.tipo()).isEqualTo("ENTRADA");
            assertThat(mov.motivo()).isEqualTo("COMPRA");
            assertThat(mov.quantidade()).isEqualByComparingTo("2000");
            assertThat(mov.custoUnitario()).isEqualByComparingTo("0.0259");
        });
    }

    @Test
    void deveConverterCompraEmLitroParaMililitros() {
        Integer id = criarIngrediente(Unidade.ML, "10");

        comprar(id, "1,5", UnidadeCompra.L, "8");

        IngredienteEstoque estado = estadoDe(id);
        assertThat(estado.saldo()).isEqualByComparingTo("1500");
        assertThat(estado.custoAtual()).isEqualByComparingTo("0.0080");
    }

    @Test
    void deveRecusarQuilogramaParaIngredienteEmUnidadeSemAlterarOSaldo() {
        Integer id = criarIngrediente(Unidade.UN, "10");

        assertThatThrownBy(() -> comprar(id, "1", UnidadeCompra.KG, "5"))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_UNIDADE_COMPRA);

        assertThat(estadoDe(id).saldo()).isEqualByComparingTo("0");
    }

    // ------------------------------------------------------- perda e ajuste

    @Test
    void deveRegistrarPerdaReduzindoOSaldoEMantendoOCustoMedio() {
        Integer id = criarIngrediente(Unidade.UN, "1");
        comprar(id, "10", UnidadeCompra.BASE, "3,00");

        perder(id, "4", "Validade vencida");

        IngredienteEstoque estado = estadoDe(id);
        assertThat(estado.saldo()).isEqualByComparingTo("6");
        assertThat(estado.custoAtual()).isEqualByComparingTo("3.0000");
        assertThat(servico.extrato(id).get(0)).satisfies(mov -> {
            assertThat(mov.tipo()).isEqualTo("SAIDA");
            assertThat(mov.motivo()).isEqualTo("PERDA");
            assertThat(mov.observacao()).isEqualTo("Validade vencida");
            assertThat(mov.responsavel()).isEqualTo("Estoquista " + sufixo);
            assertThat(mov.custoUnitario()).isEqualByComparingTo("3.0000");
        });
    }

    @Test
    void deveRecusarPerdaMaiorQueOSaldoComMensagemClaraSemAlterarOSaldo() {
        Integer id = criarIngrediente(Unidade.G, "1");
        comprar(id, "2", UnidadeCompra.BASE, "1");

        assertThatThrownBy(() -> perder(id, "3", "Queda"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(EstoqueService.MENSAGEM_SALDO_INSUFICIENTE + " Saldo atual: 2 G.");

        assertThat(estadoDe(id).saldo()).isEqualByComparingTo("2");
    }

    @Test
    void deveRegistrarAjusteDeEntradaEDeSaidaComJustificativa() {
        Integer id = criarIngrediente(Unidade.UN, "1");

        ajustar(id, "10", "Contagem do inventario", TipoMovimentacao.ENTRADA);
        ajustar(id, "4", "Sobra contada a menos", TipoMovimentacao.SAIDA);

        assertThat(estadoDe(id).saldo()).isEqualByComparingTo("6");
        List<MovimentacaoExtrato> extrato = servico.extrato(id);
        assertThat(extrato).extracting(MovimentacaoExtrato::motivo).containsExactly("AJUSTE", "AJUSTE");
        assertThat(extrato).extracting(MovimentacaoExtrato::tipo).containsExactly("SAIDA", "ENTRADA");
    }

    // ------------------------------------------------- trigger como barreira final

    @Test
    void deveBarrarSaldoInsuficienteNoTriggerMesmoSemAVerificacaoDoService() {
        Integer id = criarIngrediente(Unidade.G, "1");
        comprar(id, "2", UnidadeCompra.BASE, "1");

        assertThatThrownBy(() -> estoque.registrarMovimentacao(id, usuario.getId(), TipoMovimentacao.SAIDA,
                MotivoMovimentacao.PERDA, new BigDecimal("5"), null, "Teste"))
                .isInstanceOf(DataAccessException.class)
                .satisfies(erro -> assertThat(ErrosDoBanco.converter((DataAccessException) erro).getMessage())
                        .startsWith("Estoque insuficiente"));

        assertThat(estadoDe(id).saldo()).isEqualByComparingTo("2");
    }

    @Test
    void deveBarrarAjusteSemJustificativaNoTrigger() {
        Integer id = criarIngrediente(Unidade.UN, "1");

        assertThatThrownBy(() -> estoque.registrarMovimentacao(id, usuario.getId(), TipoMovimentacao.ENTRADA,
                MotivoMovimentacao.AJUSTE, BigDecimal.ONE, null, null))
                .isInstanceOf(DataAccessException.class)
                .satisfies(erro -> assertThat(ErrosDoBanco.converter((DataAccessException) erro).getMessage())
                        .isEqualTo("PERDA e AJUSTE exigem justificativa (observacao)"));
    }

    @Test
    void deveBarrarCompraSemCustoNoTrigger() {
        Integer id = criarIngrediente(Unidade.UN, "1");

        assertThatThrownBy(() -> estoque.registrarMovimentacao(id, usuario.getId(), TipoMovimentacao.ENTRADA,
                MotivoMovimentacao.COMPRA, BigDecimal.ONE, null, null))
                .isInstanceOf(DataAccessException.class)
                .satisfies(erro -> assertThat(ErrosDoBanco.converter((DataAccessException) erro).getMessage())
                        .isEqualTo("COMPRA exige o custo_unitario (preco pago por unidade base)"));
    }

    // --------------------------------------------------------------- extrato

    @Test
    void deveMostrarOExtratoDoMaisRecenteAoMaisAntigo() {
        Integer id = criarIngrediente(Unidade.UN, "1");

        comprar(id, "10", UnidadeCompra.BASE, "2");
        perder(id, "1", "Queda");
        ajustar(id, "2", "Contagem", TipoMovimentacao.ENTRADA);

        assertThat(servico.extrato(id)).extracting(MovimentacaoExtrato::motivo)
                .containsExactly("AJUSTE", "PERDA", "COMPRA");
    }

    @Test
    void deveFiltrarOExtratoPorIngrediente() {
        Integer primeiro = criarIngrediente(Unidade.UN, "1");
        Integer segundo = criarIngrediente(Unidade.UN, "1");
        comprar(primeiro, "10", UnidadeCompra.BASE, "2");
        comprar(segundo, "7", UnidadeCompra.BASE, "2");

        assertThat(servico.extrato(primeiro)).hasSize(1)
                .allSatisfy(mov -> assertThat(mov.quantidade()).isEqualByComparingTo("10"));
        assertThat(servico.extrato(segundo)).hasSize(1)
                .allSatisfy(mov -> assertThat(mov.quantidade()).isEqualByComparingTo("7"));
    }

    @Test
    void deveIncluirAsMovimentacoesRecentesNoExtratoSemFiltro() {
        Integer id = criarIngrediente(Unidade.UN, "1");
        ajustar(id, "3", "marca-" + sufixo, TipoMovimentacao.ENTRADA);

        assertThat(servico.extrato(null)).anyMatch(mov -> ("marca-" + sufixo).equals(mov.observacao()));
    }

    @Test
    void deveLimitarOExtratoAosDuzentosRegistrosMaisRecentes() {
        Integer id = criarIngrediente(Unidade.UN, "1");
        for (int i = 1; i <= 205; i++) {
            estoque.registrarMovimentacao(id, usuario.getId(), TipoMovimentacao.ENTRADA, MotivoMovimentacao.AJUSTE,
                    BigDecimal.ONE, null, "mov-" + i);
        }

        List<MovimentacaoExtrato> extrato = servico.extrato(id);

        assertThat(extrato).hasSize(EstoqueRepository.LIMITE_EXTRATO);
        assertThat(extrato.get(0).observacao()).isEqualTo("mov-205");
        assertThat(extrato.get(extrato.size() - 1).observacao()).isEqualTo("mov-6");
    }

    // ------------------------------------------------- cadastro de ingredientes

    @Test
    void deveCadastrarEditarEInativarIngrediente() {
        Integer id = criarIngrediente(Unidade.G, "10");
        assertThat(linhaDe(id).situacao()).isEqualTo(SituacaoEstoque.SEM_ESTOQUE);
        assertThat(linhaDe(id).ativo()).isTrue();

        servico.atualizarIngrediente(id, formIngrediente(nomeUnico(), Unidade.G, "12,5"));
        assertThat(servico.formularioDe(id).getEstoqueMinimo()).isEqualTo("12.5");

        servico.alterarSituacao(id, false);
        assertThat(linhaDe(id).ativo()).isFalse();
        assertThat(servico.opcoesDeIngredientes()).doesNotContainKey(id);

        servico.alterarSituacao(id, true);
        assertThat(servico.opcoesDeIngredientes()).containsKey(id);
    }

    @Test
    void deveMudarASituacaoConformeOSaldoEOMinimo() {
        Integer id = criarIngrediente(Unidade.UN, "10");

        comprar(id, "5", UnidadeCompra.BASE, "1");
        assertThat(linhaDe(id).situacao()).isEqualTo(SituacaoEstoque.ESTOQUE_BAIXO);

        comprar(id, "5", UnidadeCompra.BASE, "1");
        assertThat(linhaDe(id).situacao()).isEqualTo(SituacaoEstoque.NORMAL);

        perder(id, "10", "Descarte total");
        assertThat(linhaDe(id).situacao()).isEqualTo(SituacaoEstoque.SEM_ESTOQUE);
    }

    @Test
    void deveRecusarNomeDuplicadoIgnorandoMaiusculas() {
        String nome = "molho-" + sufixo;
        servico.cadastrarIngrediente(formIngrediente(nome, Unidade.ML, "1"));

        assertThatThrownBy(() -> servico.cadastrarIngrediente(formIngrediente(nome.toUpperCase(), Unidade.ML, "1")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_NOME_DUPLICADO);
    }

    @Test
    void deveRecusarTrocarAUnidadeSomenteDepoisDeMovimentar() {
        Integer id = criarIngrediente(Unidade.G, "10");
        String nome = servico.formularioDe(id).getNome();

        servico.atualizarIngrediente(id, formIngrediente(nome, Unidade.ML, "10"));
        assertThat(servico.formularioDe(id).getUnidade()).isEqualTo(Unidade.ML);

        comprar(id, "5", UnidadeCompra.BASE, "1");
        assertThatThrownBy(() -> servico.atualizarIngrediente(id, formIngrediente(nome, Unidade.G, "10")))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_UNIDADE_BLOQUEADA);
    }

    @Test
    void deveRecusarMovimentacaoDeIngredienteInativo() {
        Integer id = criarIngrediente(Unidade.UN, "10");
        servico.alterarSituacao(id, false);

        assertThatThrownBy(() -> comprar(id, "5", UnidadeCompra.BASE, "1"))
                .isInstanceOf(RegraNegocioException.class).hasMessage(EstoqueService.MENSAGEM_INGREDIENTE_INATIVO);
        assertThat(servico.extrato(id)).isEmpty();
    }
}
