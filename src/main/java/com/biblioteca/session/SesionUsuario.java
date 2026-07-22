package com.biblioteca.session;

import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.biblioteca.model.Usuario;

/**
 * Componente singleton que almacena el estado de la sesión activa.
 *
 * SRP: solo gestiona quién está autenticado. No autentica, no navega.
 * Reemplaza el antipatrón del proyecto legado: public static String user.
 *
 * El scope de Spring para @Component es singleton — hay exactamente
 * una instancia por contexto, por lo que actúa como estado compartido seguro
 * para una aplicación de escritorio de un solo usuario.
 */
@Component
public class SesionUsuario {

    private Usuario usuarioActual;   // null = sin sesión activa

    /**
     * Inicia sesión con el usuario autenticado.
     *
     * @throws NullPointerException si se intenta iniciar sesión con null
     */
    public void iniciarSesion(Usuario usuario) {
        this.usuarioActual = Objects.requireNonNull(usuario, "El usuario no puede ser null");
    }

    /** Cierra la sesión actual. Idempotente: llamarlo sin sesión activa no falla. */
    public void cerrarSesion() {
        this.usuarioActual = null;
    }

    /**
     * Retorna el usuario activo como Optional.
     * Vacío si no hay sesión activa.
     */
    public Optional<Usuario> getUsuarioActual() {
        return Optional.ofNullable(usuarioActual);
    }

    /** @return true si hay un usuario autenticado actualmente */
    public boolean haySesionActiva() {
        return usuarioActual != null;
    }

    /**
     * Username del usuario activo, o "SISTEMA" si no hay sesión.
     * Útil para auditoría — nunca lanza NullPointerException.
     */
    public String getUsernameActual() {
        return getUsuarioActual()
                .map(Usuario::getUsername)
                .orElse("SISTEMA");
    }
}
