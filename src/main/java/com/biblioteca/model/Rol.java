package com.biblioteca.model;

/**
 * Roles del sistema.
 *
 * Se almacena como STRING en la columna tipo_usuario de la tabla usuario.
 * OCP: agregar un rol nuevo es solo agregar un valor al enum y registrar
 * su vista en PrincipalViewFactory — sin modificar código existente.
 */
public enum Rol {
    ADMINISTRADOR,
    PRESTAMISTA
}
