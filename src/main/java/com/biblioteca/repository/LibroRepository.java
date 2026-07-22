package com.biblioteca.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.biblioteca.model.Libro;

public interface LibroRepository extends JpaRepository<Libro, Integer> {

    boolean existsByIsbn(String isbn);

    boolean existsByIsbnAndIdLibroNot(String isbn, Integer idLibro);

    /** Usado por AutorService para impedir eliminar un autor con libros asociados. */
    long countByAutor_IdAutor(Integer idAutor);

    /** Usado por EditorialService para impedir eliminar una editorial con libros asociados. */
    long countByEditorial_IdEditorial(Integer idEditorial);

    /**
     * Búsqueda avanzada con filtros opcionales combinables.
     * Cada parámetro null se ignora (patrón "OR :param IS NULL").
     * isbn usa igualdad exacta; el resto usa LIKE case-insensitive.
     */
    @Query("""
            SELECT l FROM Libro l
            WHERE (:titulo IS NULL OR LOWER(l.titulo) LIKE LOWER(CONCAT('%', :titulo, '%')))
              AND (:autor IS NULL OR LOWER(l.autor.nombre) LIKE LOWER(CONCAT('%', :autor, '%')))
              AND (:editorial IS NULL OR LOWER(l.editorial.nombre) LIKE LOWER(CONCAT('%', :editorial, '%')))
              AND (:area IS NULL OR LOWER(l.area) LIKE LOWER(CONCAT('%', :area, '%')))
              AND (:isbn IS NULL OR l.isbn = :isbn)
            ORDER BY l.titulo
            """)
    List<Libro> buscarAvanzado(
            @Param("titulo") String titulo,
            @Param("autor") String autor,
            @Param("editorial") String editorial,
            @Param("area") String area,
            @Param("isbn") String isbn);
}
