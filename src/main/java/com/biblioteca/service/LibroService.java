package com.biblioteca.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.exception.EntidadDuplicadaException;
import com.biblioteca.exception.EntidadEnUsoException;
import com.biblioteca.exception.ValidacionException;
import com.biblioteca.model.Libro;
import com.biblioteca.repository.LibroRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@Service
@Transactional
public class LibroService {

    private final LibroRepository libroRepository;

    @Transactional(readOnly = true)
    public List<Libro> listarTodos() {
        return libroRepository.findAll();
    }

    /**
     * Búsqueda avanzada. Los filtros vacíos ("" o solo espacios) se normalizan
     * a null antes de pasarlos a la query, para que el patrón "(:param IS NULL OR ...)"
     * los ignore correctamente.
     */
    @Transactional(readOnly = true)
    public List<Libro> buscar(String titulo, String autor, String editorial, String area, String isbn) {
        return libroRepository.buscarAvanzado(
                nullIfBlank(titulo), nullIfBlank(autor), nullIfBlank(editorial),
                nullIfBlank(area), nullIfBlank(isbn));
    }

    public Libro guardar(Libro libro) {
        validar(libro);
        if (libro.getIsbn() != null) {
            boolean duplicado = (libro.getIdLibro() == null)
                    ? libroRepository.existsByIsbn(libro.getIsbn())
                    : libroRepository.existsByIsbnAndIdLibroNot(libro.getIsbn(), libro.getIdLibro());
            if (duplicado) {
                throw new EntidadDuplicadaException(
                        "Ya existe un libro con el ISBN '" + libro.getIsbn() + "'.");
            }
        }
        Libro guardado = libroRepository.save(libro);
        log.info("Libro guardado: {}", guardado);
        return guardado;
    }

    public void eliminar(Integer idLibro) {
        Libro libro = libroRepository.findById(idLibro)
                .orElseThrow(() -> new ValidacionException("El libro indicado no existe."));
        if (!libro.isDisponible()) {
            throw new EntidadEnUsoException(
                    "No se puede eliminar el libro: no está disponible (posiblemente en préstamo).");
        }
        libroRepository.deleteById(idLibro);
        log.info("Libro eliminado: id={}", idLibro);
    }

    private void validar(Libro libro) {
        if (libro.getTitulo() == null || libro.getTitulo().isBlank()) {
            throw new ValidacionException("El título del libro es obligatorio.");
        }
        if (libro.getAutor() == null) {
            throw new ValidacionException("Debe seleccionar un autor.");
        }
        if (libro.getEditorial() == null) {
            throw new ValidacionException("Debe seleccionar una editorial.");
        }
        if (libro.getPaginas() != null && libro.getPaginas() < 0) {
            throw new ValidacionException("El número de páginas no puede ser negativo.");
        }
    }

    /** Normaliza strings vacíos/blancos a null para que los filtros opcionales de JPQL los ignoren. */
    private static String nullIfBlank(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor.trim();
    }
}
