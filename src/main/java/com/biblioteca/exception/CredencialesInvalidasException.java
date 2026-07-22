package com.biblioteca.exception;

/**
 * Excepción lanzada cuando las credenciales de login son incorrectas.
 *
 * OWASP A07 — Identification and Authentication Failures:
 * El mensaje es GENÉRICO a propósito. No indica si el usuario existe
 * o si fue la contraseña la que falló. Esto impide ataques de enumeración
 * de usuarios (user enumeration attacks).
 */
public class CredencialesInvalidasException extends BibliotecaException {

    public CredencialesInvalidasException() {
        super("Credenciales inválidas. Verifique usuario y contraseña.");
    }
}
