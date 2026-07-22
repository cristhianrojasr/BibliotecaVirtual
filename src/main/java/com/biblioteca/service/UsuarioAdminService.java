package com.biblioteca.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.exception.EntidadDuplicadaException;
import com.biblioteca.exception.ValidacionException;
import com.biblioteca.model.Rol;
import com.biblioteca.model.Usuario;
import com.biblioteca.repository.UsuarioRepository;
import com.biblioteca.session.SesionUsuario;
import com.biblioteca.util.PasswordHasher;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio de administración de usuarios del sistema.
 *
 * Reglas de negocio clave:
 *  - El username es inmutable tras la creación (credencial de login).
 *  - No se permite desactivar al usuario de la sesión actual.
 *  - No se permite desactivar (ni degradar de rol) al último ADMINISTRADOR activo.
 *  - No existe eliminación física — solo soft delete vía el flag "activo".
 */
@Slf4j
@RequiredArgsConstructor
@Service
@Transactional
public class UsuarioAdminService {

    private static final int LONGITUD_MINIMA_PASSWORD = 8;

    private final UsuarioRepository usuarioRepository;
    private final SesionUsuario sesionUsuario;

    @Transactional(readOnly = true)
    public List<Usuario> listarTodos() {
        return usuarioRepository.findAll();
    }

    /** Crea un usuario nuevo. Requiere password en texto plano (se hashea aquí). */
    public Usuario crear(Usuario usuario, String passwordPlano) {
        validarDatosBasicos(usuario);
        if (usuarioRepository.existsByUsernameIgnoreCase(usuario.getUsername())) {
            throw new EntidadDuplicadaException(
                    "Ya existe un usuario con el username '" + usuario.getUsername() + "'.");
        }
        validarPassword(passwordPlano);

        usuario.setUsername(usuario.getUsername().trim());
        usuario.setPasswordHash(PasswordHasher.hashear(passwordPlano));
        usuario.setActivo(true);

        Usuario guardado = usuarioRepository.save(usuario);
        log.info("Usuario creado: id={}, username={}", guardado.getIdUsuario(), guardado.getUsername());
        return guardado;
    }

    /** Edita nombre/apellido/rol/celular de un usuario existente. El username nunca se modifica aquí. */
    public Usuario editar(Integer idUsuario, String nombre, String apellido, Rol tipoUsuario, String celular) {
        Usuario existente = obtenerOFallar(idUsuario);

        if (nombre == null || nombre.isBlank()) {
            throw new ValidacionException("El nombre es obligatorio.");
        }
        if (apellido == null || apellido.isBlank()) {
            throw new ValidacionException("El apellido es obligatorio.");
        }
        if (tipoUsuario == null) {
            throw new ValidacionException("El rol es obligatorio.");
        }
        if (tipoUsuario != Rol.ADMINISTRADOR && esUltimoAdminActivo(existente)) {
            throw new ValidacionException(
                    "No se puede cambiar el rol: es el último administrador activo del sistema.");
        }

        existente.setNombre(nombre.trim());
        existente.setApellido(apellido.trim());
        existente.setTipoUsuario(tipoUsuario);
        existente.setCelular((celular == null || celular.isBlank()) ? null : celular.trim());

        Usuario guardado = usuarioRepository.save(existente);
        log.info("Usuario editado: id={}, username={}", guardado.getIdUsuario(), guardado.getUsername());
        return guardado;
    }

    /** Cambia la contraseña de un usuario existente (usado por el diálogo modal). */
    public void cambiarPassword(Integer idUsuario, String nuevaPasswordPlano) {
        Usuario existente = obtenerOFallar(idUsuario);
        validarPassword(nuevaPasswordPlano);
        existente.setPasswordHash(PasswordHasher.hashear(nuevaPasswordPlano));
        usuarioRepository.save(existente);
        log.info("Password actualizado para usuario: id={}, username={}", idUsuario, existente.getUsername());
    }

    /** Desactiva un usuario (soft delete). No permite desactivar la sesión actual ni al último admin activo. */
    public void desactivar(Integer idUsuario) {
        Usuario existente = obtenerOFallar(idUsuario);

        if (esUsuarioActual(existente)) {
            throw new ValidacionException("No puede desactivar su propio usuario mientras tiene la sesión activa.");
        }
        if (esUltimoAdminActivo(existente)) {
            throw new ValidacionException("No se puede desactivar: es el último administrador activo del sistema.");
        }

        existente.setActivo(false);
        usuarioRepository.save(existente);
        log.info("Usuario desactivado: id={}, username={}", idUsuario, existente.getUsername());
    }

    /** Reactiva un usuario previamente desactivado. */
    public void activar(Integer idUsuario) {
        Usuario existente = obtenerOFallar(idUsuario);
        existente.setActivo(true);
        usuarioRepository.save(existente);
        log.info("Usuario activado: id={}, username={}", idUsuario, existente.getUsername());
    }

    // ── Predicados de protección ───────────────────────────────────────────

    private boolean esUsuarioActual(Usuario usuario) {
        return sesionUsuario.getUsuarioActual()
                .map(actual -> actual.getIdUsuario().equals(usuario.getIdUsuario()))
                .orElse(false);
    }

    /** true si este usuario es actualmente ADMINISTRADOR activo y es el único que queda. */
    private boolean esUltimoAdminActivo(Usuario usuario) {
        if (!usuario.isActivo() || usuario.getTipoUsuario() != Rol.ADMINISTRADOR) {
            return false;
        }
        return usuarioRepository.countByTipoUsuarioAndActivoTrue(Rol.ADMINISTRADOR) <= 1;
    }

    // ── Validaciones ────────────────────────────────────────────────────────

    private void validarDatosBasicos(Usuario usuario) {
        if (usuario.getNombre() == null || usuario.getNombre().isBlank()) {
            throw new ValidacionException("El nombre es obligatorio.");
        }
        if (usuario.getApellido() == null || usuario.getApellido().isBlank()) {
            throw new ValidacionException("El apellido es obligatorio.");
        }
        if (usuario.getUsername() == null || usuario.getUsername().isBlank()) {
            throw new ValidacionException("El username es obligatorio.");
        }
        if (usuario.getTipoUsuario() == null) {
            throw new ValidacionException("El rol es obligatorio.");
        }
    }

    private void validarPassword(String passwordPlano) {
        if (passwordPlano == null || passwordPlano.length() < LONGITUD_MINIMA_PASSWORD) {
            throw new ValidacionException(
                    "La contraseña debe tener al menos " + LONGITUD_MINIMA_PASSWORD + " caracteres.");
        }
    }

    private Usuario obtenerOFallar(Integer idUsuario) {
        return usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new ValidacionException("El usuario indicado no existe."));
    }
}
