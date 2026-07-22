package com.biblioteca.exception;

/**
 * Excepción lanzada cuando se intenta crear o actualizar una entidad del
 * catálogo (Autor, Editorial, Libro) violando una restricción de unicidad
 * de negocio (nombre de autor/editorial repetido, ISBN repetido).
 */
public class EntidadDuplicadaException extends BibliotecaException {

    public EntidadDuplicadaException(String message) {
        super(message);
    }
}
