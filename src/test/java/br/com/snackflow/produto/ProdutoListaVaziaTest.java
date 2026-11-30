package br.com.snackflow.produto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.snackflow.TestcontainersConfiguration;
import br.com.snackflow.funcionario.Perfil;
import br.com.snackflow.funcionario.UsuarioLogado;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Estado vazio da lista de produtos. O banco de teste e compartilhado e nunca esta vazio, entao o Service
 * e simulado: o teste verifica so o que a tela mostra quando nao ha nenhum produto.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ProdutoListaVaziaTest {

    @Autowired
    private WebApplicationContext contexto;

    @MockitoBean
    private ProdutoService servico;

    private MockMvc mvc;

    @BeforeEach
    void configurar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void deveMostrarEstadoVazioQuandoNaoHaProdutos() throws Exception {
        when(servico.listar()).thenReturn(List.of());
        UsuarioLogado admin = new UsuarioLogado(1, "Carlos Silva", "admin", "hash", Perfil.ADMIN, true);

        String pagina = mvc.perform(get("/produtos").with(user(admin))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(pagina).contains("Nenhum produto cadastrado", "Cadastre o primeiro produto do cardápio.",
                "Novo produto").doesNotContain("<table");
    }
}
