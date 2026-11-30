package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.snackflow.common.RegraNegocioException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ProdutoServiceTest {

    @Mock
    private ProdutoRepository repositorio;

    @Mock
    private CategoriaRepository categorias;

    @Mock
    private ProdutoCustoRepository custos;

    @InjectMocks
    private ProdutoService servico;

    private ProdutoForm form(String nome, String descricao, Integer idCategoria, String preco) {
        ProdutoForm form = new ProdutoForm();
        form.setNome(nome);
        form.setDescricao(descricao);
        form.setIdCategoria(idCategoria);
        form.setPreco(preco);
        return form;
    }

    private Produto produto(int id, String nome, BigDecimal preco) {
        Produto produto = new Produto(nome, "descricao", 1, preco);
        ReflectionTestUtils.setField(produto, "id", id);
        return produto;
    }

    /** Categoria 1 existe, nenhum nome repetido e a gravacao devolve o proprio produto com id 7. */
    private void prepararCadastroValido() {
        when(categorias.existsById(1)).thenReturn(true);
        when(repositorio.existsByNome(anyString())).thenReturn(false);
        when(repositorio.saveAndFlush(any(Produto.class))).thenAnswer(chamada -> {
            Produto gravado = chamada.getArgument(0);
            ReflectionTestUtils.setField(gravado, "id", 7);
            return gravado;
        });
    }

    // ---------- listagem e categorias ----------

    @Test
    void deveListarProdutosDaView() {
        ProdutoLinha linha = new ProdutoLinha(1, "item", "Lanches", new BigDecimal("10.00"), true,
                new BigDecimal("4.00"), new BigDecimal("6.00"), new BigDecimal("60.0"), false, 2);
        when(custos.listar()).thenReturn(List.of(linha));

        assertThat(servico.listar()).containsExactly(linha);
    }

    @Test
    void deveListarProdutosVazioSemErro() {
        when(custos.listar()).thenReturn(List.of());

        assertThat(servico.listar()).isEmpty();
    }

    @Test
    void deveMontarCategoriasParaSelecaoNaOrdemRecebida() {
        when(categorias.findAll(any(Sort.class)))
                .thenReturn(List.of(new Categoria(2, "Bebidas"), new Categoria(1, "Lanches")));

        assertThat(servico.categoriasParaSelecao()).containsExactly(entry(2, "Bebidas"), entry(1, "Lanches"));
    }

    @Test
    void deveDetalharProdutoDaView() {
        ProdutoLinha linha = new ProdutoLinha(7, "item", "Lanches", new BigDecimal("10.00"), true,
                new BigDecimal("4.00"), new BigDecimal("6.00"), new BigDecimal("60.0"), false, 2);
        when(custos.buscar(7)).thenReturn(Optional.of(linha));

        assertThat(servico.detalhe(7)).isEqualTo(linha);
    }

    @Test
    void deveRecusarDetalheDeProdutoInexistente() {
        when(custos.buscar(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.detalhe(99))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);
    }

    // ---------- formulario de edicao ----------

    @Test
    void deveMontarFormularioDeEdicaoComPrecoEmVirgula() {
        Produto existente = produto(7, "X-Burger", new BigDecimal("25.9"));
        when(repositorio.findById(7)).thenReturn(Optional.of(existente));

        ProdutoForm resultado = servico.formularioDe(7);

        assertThat(resultado.getNome()).isEqualTo("X-Burger");
        assertThat(resultado.getDescricao()).isEqualTo("descricao");
        assertThat(resultado.getIdCategoria()).isEqualTo(1);
        assertThat(resultado.getPreco()).isEqualTo("25,90");
    }

    @Test
    void deveRecusarFormularioDeProdutoInexistente() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.formularioDe(99))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);
    }

    // ---------- cadastro: sucesso ----------

    @Test
    void deveCadastrarNormalizandoNomeDescricaoEPreco() {
        prepararCadastroValido();

        Integer id = servico.cadastrar(form("  X   Burger  ", "  Pão e carne ", 1, " 25,9 "));

        ArgumentCaptor<Produto> captor = ArgumentCaptor.forClass(Produto.class);
        verify(repositorio).saveAndFlush(captor.capture());
        Produto gravado = captor.getValue();
        assertThat(id).isEqualTo(7);
        assertThat(gravado.getNome()).isEqualTo("X Burger");
        assertThat(gravado.getDescricao()).isEqualTo("Pão e carne");
        assertThat(gravado.getIdCategoria()).isEqualTo(1);
        assertThat(gravado.getPreco()).isEqualByComparingTo("25.90");
        assertThat(gravado.getPreco().scale()).isEqualTo(2);
        assertThat(gravado.isAtivo()).isTrue();
    }

    @Test
    void deveGravarDescricaoEmBrancoComoNula() {
        prepararCadastroValido();

        servico.cadastrar(form("Suco", "   ", 1, "8"));

        ArgumentCaptor<Produto> captor = ArgumentCaptor.forClass(Produto.class);
        verify(repositorio).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getDescricao()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"25.9,25.90", "'25,9',25.90", "0,0.00", "99999999.99,99999999.99"})
    void deveAceitarPrecoNaoNegativoComPontoOuVirgula(String digitado, String esperado) {
        prepararCadastroValido();

        servico.cadastrar(form("Item", null, 1, digitado));

        ArgumentCaptor<Produto> captor = ArgumentCaptor.forClass(Produto.class);
        verify(repositorio).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getPreco()).isEqualByComparingTo(esperado);
    }

    // ---------- cadastro: falhas de regra ----------

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", delimiter = '|', value = {
            "NULL|" + ProdutoService.MENSAGEM_PRECO_OBRIGATORIO,
            "   |" + ProdutoService.MENSAGEM_PRECO_OBRIGATORIO,
            "abc|" + ProdutoService.MENSAGEM_PRECO_INVALIDO,
            "1.234,56|" + ProdutoService.MENSAGEM_PRECO_INVALIDO,
            "-1|" + ProdutoService.MENSAGEM_PRECO_NEGATIVO,
            "-0,01|" + ProdutoService.MENSAGEM_PRECO_NEGATIVO,
            "10,999|" + ProdutoService.MENSAGEM_PRECO_CASAS,
            "123456789|" + ProdutoService.MENSAGEM_PRECO_ALTO})
    void deveRejeitarPrecoInvalido(String preco, String mensagem) {
        assertThatThrownBy(() -> servico.cadastrar(form("Item", null, 1, preco)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(mensagem);

        verifyNoInteractions(repositorio, categorias);
    }

    @Test
    void deveRejeitarPrecoNegativo() {
        assertThatThrownBy(() -> servico.cadastrar(form("Item", null, 1, "-1")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O preço não pode ser negativo.");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {"NULL", "'   '"})
    void deveRejeitarNomeEmBranco(String nome) {
        assertThatThrownBy(() -> servico.cadastrar(form(nome, null, 1, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_OBRIGATORIO);

        verifyNoInteractions(repositorio, categorias);
    }

    @Test
    void deveRejeitarCadastroSemCategoria() {
        assertThatThrownBy(() -> servico.cadastrar(form("Item", null, null, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_CATEGORIA_OBRIGATORIA);

        verifyNoInteractions(repositorio, categorias);
    }

    @Test
    void deveRejeitarCategoriaInexistente() {
        when(categorias.existsById(5)).thenReturn(false);

        assertThatThrownBy(() -> servico.cadastrar(form("Item", null, 5, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_CATEGORIA_INEXISTENTE);

        verify(repositorio, never()).saveAndFlush(any(Produto.class));
    }

    @Test
    void deveRejeitarNomeDuplicadoNoCadastro() {
        when(categorias.existsById(1)).thenReturn(true);
        when(repositorio.existsByNome("X-Burger")).thenReturn(true);

        assertThatThrownBy(() -> servico.cadastrar(form("X-Burger", null, 1, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_DUPLICADO);

        verify(repositorio, never()).saveAndFlush(any(Produto.class));
    }

    // ---------- cadastro: corrida no indice unico ----------

    @Test
    void deveConverterDuplicateKeyExceptionEmRegraDeNegocio() {
        when(categorias.existsById(1)).thenReturn(true);
        when(repositorio.existsByNome("X-Burger")).thenReturn(false);
        DuplicateKeyException corrida = new DuplicateKeyException("detalhe tecnico do driver");
        when(repositorio.saveAndFlush(any(Produto.class))).thenThrow(corrida);

        assertThatThrownBy(() -> servico.cadastrar(form("X-Burger", null, 1, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_DUPLICADO)
                .hasCause(corrida);
    }

    @Test
    void deveConverterViolacaoDeUnicidadeDoDriverEmRegraDeNegocio() {
        when(categorias.existsById(1)).thenReturn(true);
        when(repositorio.existsByNome("X-Burger")).thenReturn(false);
        when(repositorio.saveAndFlush(any(Produto.class))).thenThrow(
                new DataIntegrityViolationException("erro", new SQLException("Duplicate entry", "23000", 1062)));

        assertThatThrownBy(() -> servico.cadastrar(form("X-Burger", null, 1, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_DUPLICADO);
    }

    @Test
    void deveRepassarOutraViolacaoDeIntegridade() {
        when(categorias.existsById(1)).thenReturn(true);
        when(repositorio.existsByNome("X-Burger")).thenReturn(false);
        DataIntegrityViolationException outra = new DataIntegrityViolationException("erro",
                new SQLException("Cannot add or update a child row", "23000", 1452));
        when(repositorio.saveAndFlush(any(Produto.class))).thenThrow(outra);

        assertThatThrownBy(() -> servico.cadastrar(form("X-Burger", null, 1, "10"))).isSameAs(outra);
    }

    // ---------- edicao ----------

    @Test
    void deveAtualizarOsDadosDoProduto() {
        Produto existente = produto(7, "Antigo", new BigDecimal("10.00"));
        when(repositorio.findById(7)).thenReturn(Optional.of(existente));
        when(categorias.existsById(2)).thenReturn(true);
        when(repositorio.existsByNomeAndIdNot("Novo Nome", 7)).thenReturn(false);
        when(repositorio.saveAndFlush(any(Produto.class))).thenAnswer(chamada -> chamada.getArgument(0));

        servico.atualizar(7, form(" Novo  Nome ", "", 2, "12,5"));

        assertThat(existente.getNome()).isEqualTo("Novo Nome");
        assertThat(existente.getDescricao()).isNull();
        assertThat(existente.getIdCategoria()).isEqualTo(2);
        assertThat(existente.getPreco()).isEqualByComparingTo("12.50");
        verify(repositorio).saveAndFlush(existente);
    }

    @Test
    void deveRecusarEdicaoDeProdutoInexistente() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.atualizar(99, form("Item", null, 1, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);

        verify(repositorio, never()).saveAndFlush(any(Produto.class));
    }

    @Test
    void deveRecusarEdicaoComNomeDeOutroProduto() {
        when(repositorio.findById(7)).thenReturn(Optional.of(produto(7, "Antigo", new BigDecimal("10.00"))));
        when(categorias.existsById(1)).thenReturn(true);
        when(repositorio.existsByNomeAndIdNot("Suco", 7)).thenReturn(true);

        assertThatThrownBy(() -> servico.atualizar(7, form("Suco", null, 1, "10")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NOME_DUPLICADO);

        verify(repositorio, never()).saveAndFlush(any(Produto.class));
    }

    @Test
    void deveRecusarEdicaoComPrecoNegativo() {
        when(repositorio.findById(7)).thenReturn(Optional.of(produto(7, "Antigo", new BigDecimal("10.00"))));

        assertThatThrownBy(() -> servico.atualizar(7, form("Antigo", null, 1, "-2")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_PRECO_NEGATIVO);

        verify(repositorio, never()).saveAndFlush(any(Produto.class));
    }

    // ---------- inativar e reativar ----------

    @Test
    void deveInativarSemExcluirOProduto() {
        Produto existente = produto(7, "Item", new BigDecimal("10.00"));
        when(repositorio.findById(7)).thenReturn(Optional.of(existente));
        when(repositorio.saveAndFlush(any(Produto.class))).thenAnswer(chamada -> chamada.getArgument(0));

        servico.alterarSituacao(7, false);

        assertThat(existente.isAtivo()).isFalse();
        verify(repositorio).saveAndFlush(existente);
        verify(repositorio, never()).delete(any(Produto.class));
        verify(repositorio, never()).deleteById(any(Integer.class));
    }

    @Test
    void deveReativarProdutoInativo() {
        Produto existente = produto(7, "Item", new BigDecimal("10.00"));
        existente.setAtivo(false);
        when(repositorio.findById(7)).thenReturn(Optional.of(existente));
        when(repositorio.saveAndFlush(any(Produto.class))).thenAnswer(chamada -> chamada.getArgument(0));

        servico.alterarSituacao(7, true);

        assertThat(existente.isAtivo()).isTrue();
    }

    @Test
    void deveRecusarMudarSituacaoDeProdutoInexistente() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.alterarSituacao(99, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage(ProdutoService.MENSAGEM_NAO_ENCONTRADO);

        verify(repositorio, never()).saveAndFlush(any(Produto.class));
    }
}
