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

/**
 * Entidad JPA que representa una cuenta de acceso al sistema.
 *
 * SRP: esta clase solo modela los datos de un usuario. La lógica de
 * autenticación vive en AutenticacionService; la de administración en UsuarioAdminService.
 *
 * Inmutabilidad parcial: id y fechaCreacion no tienen setter; se asignan
 * en la creación y el ORM los maneja (insertable=false, updatable=false).
 */
@Entity
@Table(name = "usuario")
public class Usuario {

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

    // El valor lo pone el DB (DEFAULT NOW()). JPA no lo inserta ni actualiza.
    @Column(name = "fecha_creacion", nullable = false, insertable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    // ── Constructor protegido requerido por JPA ────────────────────────────

    protected Usuario() {}

    // ── Getters ────────────────────────────────────────────────────────────

    public Integer getIdUsuario()       { return idUsuario; }
    public String  getNombre()          { return nombre; }
    public String  getApellido()        { return apellido; }
    public String  getUsername()        { return username; }
    public String  getPasswordHash()    { return passwordHash; }
    public Rol     getTipoUsuario()     { return tipoUsuario; }
    public String  getCelular()         { return celular; }
    public boolean isActivo()           { return activo; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }

    /** Nombre completo para mostrar en UI (calculado, no almacenado). */
    public String getNombreCompleto()   { return nombre + " " + apellido; }

    // ── Setters (excluye idUsuario y fechaCreacion — inmutables) ──────────

    public void setNombre(String nombre)           { this.nombre = nombre; }
    public void setApellido(String apellido)       { this.apellido = apellido; }
    public void setUsername(String username)       { this.username = username; }
    public void setPasswordHash(String hash)       { this.passwordHash = hash; }
    public void setTipoUsuario(Rol tipoUsuario)    { this.tipoUsuario = tipoUsuario; }
    public void setCelular(String celular)          { this.celular = celular; }
    public void setActivo(boolean activo)           { this.activo = activo; }

    @Override
    public String toString() {
        return username + " [" + tipoUsuario + "]";
    }
}
