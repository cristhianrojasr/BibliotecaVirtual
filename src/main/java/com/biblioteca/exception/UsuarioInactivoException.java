package com.biblioteca.exception;

/**
 * Excepción lanzada cuando el usuario existe y la contraseña es correcta,
 * pero la cuenta está desactivada (activo = false).
 *
 * A diferencia de CredencialesInvalidasException, esta excepción SÍ indica
 * que el usuario existe — intencionalmente, para dar un mensaje útil al
 * operador que intenta acceder con una cuenta desactivada.
 */
public class UsuarioInactivoException extends BibliotecaException {

    public UsuarioInactivoException(String username) {
        super("El usuario '" + username + "' está desactivado. Contacte al administrador.");
    }
}
