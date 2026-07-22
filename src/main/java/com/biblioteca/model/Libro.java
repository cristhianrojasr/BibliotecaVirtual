package com.biblioteca.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Entidad JPA que representa un título del catálogo. Mapea 1:1 el esquema
 * real de db/schema.sql — hibernate.hbm2ddl.auto=validate exige que cada
 * columna coincida exactamente en nombre, tipo y nulabilidad.
 *
 * autor/editorial usan FetchType.EAGER (no LAZY): la UI siempre necesita
 * mostrar sus nombres en la tabla, fuera de una transacción activa; con LAZY
 * se produciría LazyInitializationException al acceder desde el controlador FXML.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"titulo", "isbn"})
@Entity
@Table(name = "libro")
public class Libro {

    @Setter(AccessLevel.NONE)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_libro")
    private Integer idLibro;

    @Column(name = "isbn", unique = true, length = 20)
    private String isbn;

    @Column(name = "titulo", nullable = false, length = 200)
    private String titulo;

    @Column(name = "subtitulo", length = 200)
    private String subtitulo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "id_autor", nullable = false)
    private Autor autor;

    @Column(name = "fecha_edicion")
    private LocalDate fechaEdicion;

    @Column(name = "area", length = 100)
    private String area;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "id_editorial", nullable = false)
    private Editorial editorial;

    @Column(name = "edicion", length = 50)
    private String edicion;

    @Column(name = "idioma", length = 50)
    private String idioma;

    @Column(name = "paginas")
    private Integer paginas;

    @Column(name = "disponible", nullable = false)
    private boolean disponible = true;
}
