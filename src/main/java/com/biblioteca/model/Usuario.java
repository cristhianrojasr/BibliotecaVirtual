package com.biblioteca.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Entidad JPA que representa una cuenta de acceso al sistema.
 *
 * SRP: esta clase solo modela los datos de un usuario. La lógica de
 * autenticación vive en AutenticacionService; la de administración en UsuarioAdminService.
 *
 * Inmutabilidad parcial: idUsuario y fechaCreacion tienen @Setter(NONE) —
 * son asignados por el ORM y nunca deben modificarse desde código de aplicación.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)   // requerido por JPA
@ToString(of = {"username", "tipoUsuario"})
@Entity
@Table(name = "usuario")
public class Usuario {

    @Setter(AccessLevel.NONE)   // el ORM lo asigna; la aplicación nunca lo escribe
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Integer idUsuario;

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "apellido", nullable = false, length = 100)
    private String apellido;

    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_usuario", nullable = false, length = 20)
    private Rol tipoUsuario;

    @Column(name = "celular", length = 20)
    private String celular;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;

    @Setter(AccessLevel.NONE)   // DEFAULT NOW() en BD; JPA no inserta ni actualiza
    @Column(name = "fecha_creacion", nullable = false, insertable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    /** Nombre completo calculado para mostrar en UI — no está en la BD. */
    public String getNombreCompleto() {
        return nombre + " " + apellido;
    }
}
