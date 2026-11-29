package br.com.snackflow.estoque;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Cadastro de ingredientes por JPA. Saldo e custo sao lidos pela view (EstoqueRepository). */
public interface IngredienteRepository extends JpaRepository<Ingrediente, Integer> {

    /** A comparacao segue a collation do banco (sem diferenciar maiusculas nem acentos), como o indice unico. */
    Optional<Ingrediente> findByNome(String nome);
}
