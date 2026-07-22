# Fase 7 — Préstamos y Devoluciones

## Objetivo

Implementar el registro y devolución de préstamos con **transacciones atómicas**, corrigiendo el bug crítico del proyecto legado donde dos conexiones independientes sin transacción podían dejar la base de datos en estado inconsistente.

## Estado

`⬜ Pendiente` — Requiere Fases 4 y 6 completadas.

## Dependencias

| Fase requerida | Por qué |
|---|---|
| Fase 4 — Catálogo de libros | Entidad `Libro` + `LibroRepository` deben existir |
| Fase 6 — Gestión de lectores | Entidad `Lector` + `LectorRepository` deben existir |
| Fase 3 — Shell de ventanas | Las vistas se integran en el sidebar del Prestamista |
| Fase 9 — Auditoría *(si se implementa antes)* | `AuditoriaService` se llama desde `PrestamoService` |

---

## Bug Crítico del Proyecto Legado — Contexto

```java
// ❌ LEGADO (BUG): dos conexiones separadas, SIN transacción
Connection cn  = Conexion.conectar();  // insertar préstamo
Connection cn2 = Conexion.conectar();  // actualizar libro.disponible = false
// Si cn2 falla → préstamo registrado pero libro sigue apareciendo como "disponible"
// El libro queda bloqueado para siempre, invisible para préstamos futuros

// ✅ NUEVO: @Transactional — Hibernate hace rollback automático
@Transactional
public Prestamo registrarPrestamo(Integer idLector, Integer idLibro) {
    // Ambas operaciones en UNA sola transacción ACID
    libro.setDisponible(false);
    prestamoRepository.save(prestamo);
}
```

---

## Principios Aplicados

### SOLID

| Principio | Aplicación en esta fase |
|---|---|
| **SRP** | `PrestamoService` solo gestiona préstamos/devoluciones; validaciones de lector en `LectorService`, de libro en `LibroService` |
| **OCP** | Nuevas reglas de préstamo (ej. límite de libros por lector) se agregan sin modificar el método base |
| **LSP** | `EstadoPrestamo` como enum en lugar de String — los estados no pueden ser otros que los definidos |
| **ISP** | `PrestamoRepository` no hereda métodos innecesarios; solo declara las queries que usa |
| **DIP** | `PrestamoService` depende de interfaces (`PrestamoRepository`, `LibroRepository`) nunca de implementaciones concretas |

### Programación Funcional

- **`Optional<Lector>`** en `LectorRepository.findById()` → forzar manejo explícito del caso "no encontrado"
- **`Optional<Libro>`** en `LibroRepository.findById()` → nunca retornar null
- **Streams** para filtrar préstamos activos: `prestamos.stream().filter(p -> p.getEstado() == EstadoPrestamo.ACTIVO)`
- **Inmutabilidad de estado**: `EstadoPrestamo` es un enum, no puede mutar accidentalmente
- **Lambdas** para mapear DTOs: `prestamos.stream().map(PrestamoMapper::toDto).collect(Collectors.toUnmodifiableList())`

### Escalabilidad

- `@Transactional(isolation = Isolation.READ_COMMITTED)` explícito para préstamos concurrentes
- Separar `RegistrarPrestamoCommand` como record inmutable — facilita auditoría y futura cola de mensajes
- El repositorio usa `@Lock(LockModeType.PESSIMISTIC_WRITE)` en `findByIdForUpdate` para evitar race conditions cuando dos operadores intentan prestar el mismo libro simultáneamente

---

## Archivos a Crear

```
src/main/java/com/biblioteca/
├── model/
│   ├── EstadoPrestamo.java                ← enum: ACTIVO, DEVUELTO
│   └── Prestamo.java                      ← @Entity tabla prestamo
├── repository/
│   └── PrestamoRepository.java            ← JPA queries para préstamos
├── service/
│   └── PrestamoService.java               ← @Service + @Transactional
├── exception/
│   ├── LibroNoDisponibleException.java    ← libro.disponible = false
│   └── LectorInactivoException.java       ← lector.activo = false
├── controller/
│   └── PrestamoController.java            ← @Component Spring
└── view/
    ├── PrestamoPanelFxController.java     ← controlador FXML préstamos
    ├── DevolucionPanelFxController.java   ← controlador FXML devoluciones
    └── fxml/
        ├── prestamo_panel.fxml
        └── devolucion_panel.fxml
```

---

## Detalle de Implementación

### 1. Modelo — `EstadoPrestamo.java`

```java
package com.biblioteca.model;

public enum EstadoPrestamo {
    ACTIVO,
    DEVUELTO;

    /** Verifica si el préstamo puede ser devuelto */
    public boolean esDevolvible() {
        return this == ACTIVO;
    }
}
```

### 2. Entidad JPA — `Prestamo.java`

```java
@Entity
@Table(name = "prestamo")
public class Prestamo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_prestamo")
    private Integer idPrestamo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_lector", nullable = false)
    private Lector lector;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_libro", nullable = false)
    private Libro libro;

    @Column(name = "fecha_prestamo", nullable = false, updatable = false)
    private LocalDateTime fechaPrestamo;

    @Column(name = "fecha_devolucion_real")
    private LocalDateTime fechaDevolucionReal;  // null si estado=ACTIVO

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 10)
    private EstadoPrestamo estado;

    // Getters, setters
    // No incluir setters en campos updatable=false (fechaPrestamo)
}
```

**Buena práctica:** `fechaPrestamo` no tiene setter — se asigna solo en construcción. `fechaDevolucionReal` es nullable y se asigna al registrar devolución.

### 3. Repositorio — `PrestamoRepository.java`

```java
public interface PrestamoRepository extends JpaRepository<Prestamo, Integer> {

    // Buscar préstamos activos de un lector
    List<Prestamo> findByLector_IdLectorAndEstado(Integer idLector, EstadoPrestamo estado);

    // Buscar préstamo activo de un libro específico (para validar devolución)
    Optional<Prestamo> findByLibro_IdLibroAndEstado(Integer idLibro, EstadoPrestamo estado);

    // Bloqueo pesimista para evitar race condition en préstamos concurrentes
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Libro l WHERE l.idLibro = :id")
    Optional<Libro> findLibroForUpdate(@Param("id") Integer id);

    // Conteo de préstamos activos totales (para dashboard)
    long countByEstado(EstadoPrestamo estado);

    // Préstamos por lector (todos los estados) ordenados por fecha desc
    List<Prestamo> findByLector_IdLectorOrderByFechaPrestamDesc(Integer idLector);
}
```

### 4. Excepciones de Dominio

```java
// LibroNoDisponibleException.java
public class LibroNoDisponibleException extends RuntimeException {
    public LibroNoDisponibleException(String isbn) {
        super("El libro con ISBN '" + isbn + "' no está disponible para préstamo.");
    }
}

// LectorInactivoException.java
public class LectorInactivoException extends RuntimeException {
    public LectorInactivoException(String dni) {
        super("El lector con DNI '" + dni + "' está inactivo y no puede tomar préstamos.");
    }
}
```

### 5. Servicio — `PrestamoService.java`

```java
@Service
@Transactional(readOnly = true)
public class PrestamoService {

    private final PrestamoRepository prestamoRepository;
    private final LibroRepository libroRepository;
    private final LectorRepository lectorRepository;
    // AuditoriaService inyectado con @Lazy para evitar dependencia circular (ver DT-09)
    @Lazy
    private final AuditoriaService auditoriaService;

    // Constructor injection (no @Autowired en campo — buena práctica SOLID DIP)
    public PrestamoService(PrestamoRepository prestamoRepository,
                           LibroRepository libroRepository,
                           LectorRepository lectorRepository,
                           @Lazy AuditoriaService auditoriaService) {
        this.prestamoRepository = prestamoRepository;
        this.libroRepository    = libroRepository;
        this.lectorRepository   = lectorRepository;
        this.auditoriaService   = auditoriaService;
    }

    /**
     * Registra un préstamo de forma atómica.
     * Corrige bug crítico del proyecto legado: ambas operaciones en una sola transacción.
     *
     * @throws LibroNoDisponibleException si el libro ya está prestado
     * @throws LectorInactivoException    si el lector está desactivado
     */
    @Transactional
    public Prestamo registrarPrestamo(Integer idLector, Integer idLibro) {
        Libro libro   = libroRepository.findById(idLibro)
                .orElseThrow(() -> new EntityNotFoundException("Libro no encontrado: " + idLibro));
        Lector lector = lectorRepository.findById(idLector)
                .orElseThrow(() -> new EntityNotFoundException("Lector no encontrado: " + idLector));

        validarDisponibilidadLibro(libro);
        validarLectorActivo(lector);

        libro.setDisponible(false);           // 1ª operación
        libroRepository.save(libro);

        Prestamo prestamo = new Prestamo();
        prestamo.setLector(lector);
        prestamo.setLibro(libro);
        prestamo.setFechaPrestamo(LocalDateTime.now());
        prestamo.setEstado(EstadoPrestamo.ACTIVO);

        Prestamo guardado = prestamoRepository.save(prestamo);  // 2ª operación — misma TX

        auditoriaService.registrar(AccionAuditoria.REGISTRAR_PRESTAMO,
                "Libro: " + libro.getTitulo() + " | Lector: " + lector.getDni());

        return guardado;
    }

    /**
     * Registra la devolución de un préstamo de forma atómica.
     *
     * @throws EntityNotFoundException si no hay préstamo activo para ese libro
     */
    @Transactional
    public Prestamo registrarDevolucion(Integer idLibro) {
        Libro libro = libroRepository.findById(idLibro)
                .orElseThrow(() -> new EntityNotFoundException("Libro no encontrado: " + idLibro));

        Prestamo prestamo = prestamoRepository
                .findByLibro_IdLibroAndEstado(idLibro, EstadoPrestamo.ACTIVO)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No existe préstamo activo para el libro: " + libro.getTitulo()));

        prestamo.setEstado(EstadoPrestamo.DEVUELTO);
        prestamo.setFechaDevolucionReal(LocalDateTime.now());
        libro.setDisponible(true);

        libroRepository.save(libro);
        Prestamo devuelto = prestamoRepository.save(prestamo);

        auditoriaService.registrar(AccionAuditoria.REGISTRAR_DEVOLUCION,
                "Libro: " + libro.getTitulo() + " | Lector: " + prestamo.getLector().getDni());

        return devuelto;
    }

    /** Obtiene todos los préstamos activos (para lista en UI del Prestamista) */
    public List<Prestamo> obtenerPrestamosActivos() {
        return prestamoRepository.findAll().stream()
                .filter(p -> p.getEstado() == EstadoPrestamo.ACTIVO)
                .collect(Collectors.toUnmodifiableList());
    }

    // ── Validaciones privadas (SRP: extrae reglas de negocio) ───────────────────

    private void validarDisponibilidadLibro(Libro libro) {
        if (!libro.isDisponible()) {
            throw new LibroNoDisponibleException(libro.getIsbn());
        }
    }

    private void validarLectorActivo(Lector lector) {
        if (!lector.isActivo()) {
            throw new LectorInactivoException(lector.getDni());
        }
    }
}
```

### 6. Controlador Spring — `PrestamoController.java`

```java
@Component
public class PrestamoController {

    private final PrestamoService prestamoService;
    private final LibroService libroService;
    private final LectorService lectorService;

    public PrestamoController(PrestamoService prestamoService,
                              LibroService libroService,
                              LectorService lectorService) {
        this.prestamoService = prestamoService;
        this.libroService    = libroService;
        this.lectorService   = lectorService;
    }

    /** Retorna libros disponibles para selección en combobox */
    public List<Libro> listarLibrosDisponibles() {
        return libroService.buscarDisponibles();
    }

    /** Retorna lectores activos para selección en combobox */
    public List<Lector> listarLectoresActivos() {
        return lectorService.buscarActivos();
    }

    public Prestamo registrarPrestamo(Integer idLector, Integer idLibro) {
        return prestamoService.registrarPrestamo(idLector, idLibro);
    }

    public Prestamo registrarDevolucion(Integer idLibro) {
        return prestamoService.registrarDevolucion(idLibro);
    }

    public List<Prestamo> obtenerPrestamosActivos() {
        return prestamoService.obtenerPrestamosActivos();
    }
}
```

### 7. Vista FXML — `prestamo_panel.fxml` (estructura)

```xml
<!-- Layout: VBox principal -->
<!-- Sección superior: ComboBox Lector + ComboBox Libro + Botón Registrar -->
<!-- Sección inferior: TableView préstamos activos -->
<!-- Columnas tabla: ID | Lector (DNI + nombre) | Libro (título) | Fecha préstamo | Estado -->
```

**Controlador FXML `PrestamoPanelFxController.java`:**

```java
public class PrestamoPanelFxController implements Initializable {

    @Autowired private PrestamoController prestamoController;

    @FXML private ComboBox<Lector> comboLector;
    @FXML private ComboBox<Libro>  comboLibro;
    @FXML private TableView<Prestamo> tablaPrestamos;
    @FXML private Label lblMensaje;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        cargarLectoresActivos();
        cargarLibrosDisponibles();
        configurarTabla();
        cargarPrestamosActivos();
    }

    @FXML
    private void onRegistrarPrestamo(ActionEvent event) {
        Optional.ofNullable(comboLector.getValue())
                .flatMap(lector -> Optional.ofNullable(comboLibro.getValue())
                        .map(libro -> prestamoController.registrarPrestamo(
                                lector.getIdLector(), libro.getIdLibro())))
                .ifPresentOrElse(
                        prestamo -> mostrarExito("Préstamo registrado correctamente."),
                        () -> mostrarError("Seleccione un lector y un libro.")
                );
    }

    private void cargarLibrosDisponibles() {
        comboLibro.setItems(FXCollections.observableArrayList(
                prestamoController.listarLibrosDisponibles()));
    }

    private void cargarLectoresActivos() {
        comboLector.setItems(FXCollections.observableArrayList(
                prestamoController.listarLectoresActivos()));
    }

    // métodos configurarTabla(), cargarPrestamosActivos(), mostrarExito(), mostrarError()
}
```

### 8. Vista FXML — `devolucion_panel.fxml` (estructura)

```xml
<!-- Sección: TextField búsqueda por título/ISBN de libro prestado -->
<!-- TableView: préstamos activos (filtra mientras escribe) -->
<!-- Botón: Registrar Devolución (habilitado solo cuando hay fila seleccionada) -->
```

---

## Patrones y Buenas Prácticas

| Patrón | Dónde | Beneficio |
|---|---|---|
| `@Transactional` atómico | `PrestamoService.registrarPrestamo/registrarDevolucion` | Elimina bug crítico del legado — rollback automático |
| `Optional` en repos | `findByLibro_IdLibroAndEstado` | Sin nulls, manejo explícito del caso "no encontrado" |
| Validaciones privadas | `validarDisponibilidadLibro`, `validarLectorActivo` | SRP — cada validación tiene una sola razón de cambio |
| Constructor injection | Todos los `@Service`, `@Component` | Inmutabilidad de dependencias, fácil de testear con Mockito |
| `Collectors.toUnmodifiableList()` | `obtenerPrestamosActivos()` | Devuelve lista inmutable — el caller no puede modificarla |
| Excepciones de dominio | `LibroNoDisponibleException`, `LectorInactivoException` | Mensajes de error precisos sin exponer detalles técnicos |
| `@Lock(PESSIMISTIC_WRITE)` | `findLibroForUpdate` | Evita race condition cuando dos operadores prestan el mismo libro simultáneamente |

---

## Deudas Técnicas Relevantes

> No hay DTs de alta prioridad exclusivas de esta fase, pero aplican:

- **DT-09** — `AuditoriaService` se inyecta con `@Lazy` en `PrestamoService` para evitar dependencia circular. Evaluar refactorizar a `ApplicationEventPublisher` en una iteración futura.
- **DT-08** — Control de multas **NO incluido**. Si se necesita en el futuro: nuevo campo `fecha_devolucion_estimada` en `prestamo` + `MultaService` que calcule `(LocalDate.now() - fechaDevolucionEstimada).getDays() * tarifaDiaria`.

---

## Criterios de Verificación

```
[ ] Registrar préstamo con lector activo y libro disponible → estado ACTIVO, libro.disponible=false
[ ] Registrar préstamo de libro no disponible → LibroNoDisponibleException, mensaje claro en UI
[ ] Registrar préstamo con lector inactivo → LectorInactivoException, mensaje claro en UI
[ ] Registrar devolución → estado DEVUELTO, libro.disponible=true, fecha_devolucion_real asignada
[ ] Simular fallo entre las dos operaciones → Hibernate hace rollback, BD no queda inconsistente
[ ] Tabla de préstamos activos se recarga tras cada operación exitosa
[ ] Test unitario: PrestamoServiceTest con MockitoExtension (ver Fase 12)
```

**Comandos de validación:**
```sql
-- Verificar estado en BD
SELECT p.id_prestamo, l.titulo, lec.dni, p.estado, p.fecha_prestamo
FROM prestamo p
JOIN libro l ON p.id_libro = l.id_libro
JOIN lector lec ON p.id_lector = lec.id_lector
ORDER BY p.fecha_prestamo DESC
LIMIT 10;

-- Verificar disponibilidad
SELECT titulo, disponible FROM libro WHERE id_libro = <ID>;
```
