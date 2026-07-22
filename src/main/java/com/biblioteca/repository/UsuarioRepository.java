package com.biblioteca.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.model.Rol;
import com.biblioteca.model.Usuario;

/**
 * Repositorio JPA para la entidad Usuario.
 *
 * ISP: expone únicamente las operaciones necesarias para autenticación
 * y administración básica. Operaciones de gestión avanzada van en
 * UsuarioAdminService (Fase 5).
 *
 * DIP: los servicios dependen de esta interfaz, nunca de la implementación
 * concreta que genera Spring Data JPA en tiempo de ejecución.
 */
public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    /**
     * Busca un usuario por username exacto (case-sensitive).
     * Retorna Optional — el caller decide qué hacer si no existe.
     */
    Optional<Usuario> findByUsername(String username);

    /**
     * Verifica si existe un username (ignorando mayúsculas/minúsculas).
     * Usado en UsuarioAdminService para validar unicidad al crear usuarios.
     */
    boolean existsByUsernameIgnoreCase(String username);

    /**
     * Cuenta los administradores activos.
     * Crítico para la restricción: no se puede desactivar al último ADMINISTRADOR activo.
     * Se usa en UsuarioAdminService (Fase 5).
     */
    long countByTipoUsuarioAndActivoTrue(Rol tipoUsuario);
}
