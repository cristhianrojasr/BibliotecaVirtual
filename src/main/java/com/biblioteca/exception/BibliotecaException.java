package com.biblioteca.exception;

/**
 * Excepción base de todas las excepciones de negocio del sistema.
 *
 * OCP/DIP: el código que solo necesita reaccionar de forma genérica ante
 * un error de negocio (p.ej. una capa de UI que muestra un mensaje) puede
 * capturar BibliotecaException sin conocer las subclases concretas.
 */
public class BibliotecaException extends RuntimeException {

    public BibliotecaException(String message) {
        super(message);
    }

    public BibliotecaException(String message, Throwable cause) {
        super(message, cause);
    }
}
