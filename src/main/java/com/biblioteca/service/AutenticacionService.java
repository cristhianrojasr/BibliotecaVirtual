package com.biblioteca.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.exception.CredencialesInvalidasException;
import com.biblioteca.exception.UsuarioInactivoException;
import com.biblioteca.model.Usuario;
import com.biblioteca.repository.UsuarioRepository;
import com.biblioteca.session.SesionUsuario;
import com.biblioteca.util.PasswordHasher;

/**
 * Servicio de autenticación.
 *
 * SRP: única responsabilidad — validar credenciales. No navega vistas ni gestiona
 * usuarios del sistema (eso es UsuarioAdminService en Fase 5).
 *
 * DIP: depende de UsuarioRepository (interfaz) y SesionUsuario (@Component),
 * nunca de implementaciones concretas.
 *
 * Seguridad OWASP A07: el mensaje de error es genérico para no revelar
 * si el usuario existe en el sistema (previene user-enumeration attacks).
 */
@Service
public class AutenticacionService {

    private static final Logger log = LoggerFactory.getLogger(AutenticacionService.class);

    private final UsuarioRepository usuarioRepository;
    private final SesionUsuario     sesionUsuario;

    // Constructor injection — facilita tests sin Spring context (Fase 12)
    public AutenticacionService(UsuarioRepository usuarioRepository,
                                SesionUsuario sesionUsuario) {
        this.usuarioRepository = usuarioRepository;
        this.sesionUsuario     = sesionUsuario;
    }

    /**
     * Autentica al usuario con username y contraseña en texto plano.
     *
     * Flujo:
     * 1. Busca el usuario — si no existe → CredencialesInvalidasException (msg genérico)
     * 2. Verifica que esté activo — si no → UsuarioInactivoException
     * 3. Verifica la contraseña con BCrypt — si falla → CredencialesInvalidasException
     * 4. Registra la sesión en SesionUsuario singleton
     *
     * @param username    nombre de usuario (case-sensitive)
     * @param passwordPlano contraseña en texto plano ingresada por el usuario
     * @return el usuario autenticado
     * @throws CredencialesInvalidasException si usuario no existe o contraseña incorrecta
     * @throws UsuarioInactivoException       si el usuario está desactivado
     */
    @Transactional(readOnly = true)
    public Usuario autenticar(String username, String passwordPlano) {
        // findByUsername retorna Optional — nunca null
        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(CredencialesInvalidasException::new);

        // Verificar estado antes de BCrypt (BCrypt es lento — evitar carga innecesaria)
        if (!usuario.isActivo()) {
            log.warn("Intento de login con usuario inactivo: {}", username);
            throw new UsuarioInactivoException(username);
        }

        // PasswordHasher.verificar() es llamada estática — no expone la contraseña en logs
        if (!PasswordHasher.verificar(passwordPlano, usuario.getPasswordHash())) {
            log.warn("Credenciales incorrectas para username: {}", username);
            throw new CredencialesInvalidasException();
        }

        sesionUsuario.iniciarSesion(usuario);
        log.info("Login exitoso: {} [{}]", username, usuario.getTipoUsuario());
        return usuario;
    }
}
