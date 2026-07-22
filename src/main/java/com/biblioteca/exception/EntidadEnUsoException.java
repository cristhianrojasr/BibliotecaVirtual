package com.biblioteca.exception;

/**
 * Excepción lanzada al intentar eliminar una entidad del catálogo que
 * todavía está referenciada por otras (autor/editorial con libros asociados,
 * libro no disponible — indicio de que participa en un préstamo).
 */
public class EntidadEnUsoException extends BibliotecaException {

    public EntidadEnUsoException(String message) {
        super(message);
    }
}
