package com.biblioteca.exception;

/**
 * Excepción lanzada cuando los datos ingresados no cumplen una regla de
 * validación de negocio (campos obligatorios vacíos, valores fuera de
 * dominio) antes de intentar persistir.
 */
public class ValidacionException extends BibliotecaException {

    public ValidacionException(String message) {
        super(message);
    }
}
