package com.biblioteca.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Utilidad para hashear y verificar contraseñas con BCrypt.
 *
 * Nunca almacena contraseñas en texto plano.
 * El factor de costo 12 provee un balance adecuado entre seguridad y rendimiento.
 */
public final class PasswordHasher {

    private static final int COST_FACTOR = 12;

    private PasswordHasher() {
        // Clase utilitaria — no instanciar
    }

    /**
     * Genera el hash BCrypt de una contraseña en texto plano.
     *
     * @param plaintext contraseña en texto plano
     * @return hash BCrypt listo para almacenar en BD
     */
    public static String hashear(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("La contraseña no puede estar vacía");
        }
        return BCrypt.hashpw(plaintext, BCrypt.gensalt(COST_FACTOR));
    }

    /**
     * Verifica si una contraseña en texto plano coincide con un hash almacenado.
     *
     * @param plaintext contraseña ingresada por el usuario
     * @param hash      hash almacenado en BD
     * @return true si la contraseña es correcta
     */
    public static boolean verificar(String plaintext, String hash) {
        if (plaintext == null || hash == null) {
            return false;
        }
        return BCrypt.checkpw(plaintext, hash);
    }
}
