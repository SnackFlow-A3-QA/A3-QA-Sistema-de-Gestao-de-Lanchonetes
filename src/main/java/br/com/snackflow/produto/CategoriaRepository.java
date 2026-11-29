package br.com.snackflow.produto;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acesso as categorias do cardapio (somente consulta). */
public interface CategoriaRepository extends JpaRepository<Categoria, Integer> {
}
