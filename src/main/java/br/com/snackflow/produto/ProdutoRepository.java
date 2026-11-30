package br.com.snackflow.produto;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acesso ao cadastro de produtos. A comparacao do nome segue a collation do banco
 * (utf8mb4_0900_ai_ci: nao diferencia maiusculas nem acentos), a mesma do indice uk_produtos_nome.
 */
public interface ProdutoRepository extends JpaRepository<Produto, Integer> {

    boolean existsByNome(String nome);

    /** Duplicidade na edicao: ignora o proprio produto. */
    boolean existsByNomeAndIdNot(String nome, Integer id);
}
