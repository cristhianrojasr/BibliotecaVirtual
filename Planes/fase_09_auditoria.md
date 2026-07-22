# Fase 9 — Auditoría de Acciones

## Objetivo

Implementar un registro **inmutable** de todas las acciones críticas del sistema. Solo visible para el Administrador. Las entradas de auditoría no pueden modificarse ni eliminarse una vez creadas — garantizado tanto a nivel de base de datos (`updatable=false`) como a nivel de acceso (sin endpoint de update/delete).

## Estado

`⬜ Pendiente` — Requiere Fase 2 completada (para `SesionUsuario`). Se integra gradualmente en las demás fases a medida que sus servicios se implementan.

## Dependencias

| Fase requerida | Por qué |
|---|---|
| Fase 2 — Autenticación | `SesionUsuario` provee el usuario que genera la acción |
| Fase 3 — Shell de ventanas | El panel de auditoría se agrega al sidebar del Admin |

> **Estrategia de integración progresiva:** `AuditoriaService` se puede crear en Fase 9, pero los servicios de las fases anteriores (PrestamoService, LibroService, etc.) llaman a `AuditoriaService.registrar()` cuando estén disponibles. No es necesario tener todos los servicios para crear `AuditoriaService`.

---

## Principios Aplicados

### SOLID

| Principio | Aplicación en esta fase |
|---|---|
| **SRP** | `AuditoriaService` solo registra eventos; no valida, no consulta otros datos |
| **OCP** | Agregar una nueva `AccionAuditoria` al enum no modifica `AuditoriaService.registrar()` |
| **LSP** | `Auditoria` es una entidad de solo escritura/lectura — nunca de actualización; el tipo garantiza esto |
| **DIP** | Los servicios que llaman a `AuditoriaService` dependen de su interfaz, no de la implementación |

### Programación Funcional

- **Inmutabilidad** como principio central: todos los campos de `Auditoria` son `@Column(updatable=false)` — imposible actualizar por ORM
- **`Optional<Usuario>`**: el campo `usuario` en `Auditoria` puede ser null (acciones del sistema o LOGIN_FALLIDO con usuario no encontrado) — manejado con `Optional.ofNullable(sesion.getUsuarioActual())`
- **Streams** en el panel para filtrar la tabla en memoria: `auditoria.stream().filter(filtroCompuesto)`
- **`record`** `FiltroAuditoria` como parámetro de búsqueda — inmutable, sin setters

### Escalabilidad

- `@Lazy` en la inyección de `AuditoriaService` en servicios que se crean antes que él — evita dependencia circular sin restructurar la arquitectura
- En el futuro, `AuditoriaService.registrar()` puede refactorizarse para usar `ApplicationEventPublisher` (ver DT-09) — la firma pública no cambia
- El panel de auditoría usa paginación (`Pageable`) desde el inicio — la tabla de auditoría puede crecer indefinidamente

---

## Archivos a Crear

```
src/main/java/com/biblioteca/
├── model/
│   ├── Auditoria.java                     ← @Entity, todos los campos updatable=false
│   └── AccionAuditoria.java               ← enum con todas las acciones auditadas
├── repository/
│   └── AuditoriaRepository.java           ← queries de consulta + filtros
├── service/
│   └── AuditoriaService.java              ← @Service, registrar() + consultar()
├── controller/
│   └── AuditoriaController.java           ← @Component Spring (solo Admin)
└── view/
    ├── AuditoriaPanelFxController.java    ← controlador FXML
    └── fxml/
        └── auditoria_panel.fxml
```

---

## Detalle de Implementación

### 1. Enum — `AccionAuditoria.java`

```java
package com.biblioteca.model;

public enum AccionAuditoria {
    // Autenticación
    LOGIN_EXITOSO,
    LOGIN_FALLIDO,

    // Usuarios del sistema
    CREAR_USUARIO,
    MODIFICAR_USUARIO,
    DESACTIVAR_USUARIO,
    CAMBIAR_PASSWORD,

    // Catálogo
    CREAR_LIBRO,
    MODIFICAR_LIBRO,
    ELIMINAR_LIBRO,
    CREAR_AUTOR,
    MODIFICAR_AUTOR,
    ELIMINAR_AUTOR,
    CREAR_EDITORIAL,
    MODIFICAR_EDITORIAL,
    ELIMINAR_EDITORIAL,

    // Lectores
    REGISTRAR_LECTOR,
    MODIFICAR_LECTOR,
    DESACTIVAR_LECTOR,

    // Préstamos
    REGISTRAR_PRESTAMO,
    REGISTRAR_DEVOLUCION;

    // OCP: agregar nuevas acciones aquí sin tocar AuditoriaService
}
```

### 2. Entidad JPA — `Auditoria.java`

```java
@Entity
@Table(name = "auditoria")
public class Auditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_auditoria", updatable = false)
    private Long idAuditoria;

    @Enumerated(EnumType.STRING)
    @Column(name = "accion", nullable = false, updatable = false, length = 30)
    private AccionAuditoria accion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario", updatable = false)
    private Usuario usuario;   // nullable: LOGIN_FALLIDO con usuario desconocido

    @Column(name = "detalle", updatable = false, length = 500)
    private String detalle;    // ej. "Libro: Quijote | Lector: 12345678"

    @Column(name = "fecha_hora", nullable = false, updatable = false)
    private LocalDateTime fechaHora;

    @Column(name = "ip_origen", updatable = false, length = 45)
    private String ipOrigen;   // opcional, para futura extensión

    // Solo getters — sin setters para campos updatable=false
    // El constructor con todos los campos garantiza que se asignan en creación

    /** Constructor de fábrica estático — inmutabilidad en construcción */
    public static Auditoria crear(AccionAuditoria accion,
                                   Usuario usuario,
                                   String detalle) {
        Auditoria a = new Auditoria();
        a.accion    = accion;
        a.usuario   = usuario;
        a.detalle   = detalle;
        a.fechaHora = LocalDateTime.now();
        return a;
    }
}
```

**Por qué constructor de fábrica estático:**
- El campo `fechaHora` siempre es `LocalDateTime.now()` al momento de creación — no tiene sentido pasarlo como parámetro
- No hay setters para los campos `updatable=false` → imposible modificar accidentalmente

### 3. Repositorio — `AuditoriaRepository.java`

```java
public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {

    // Consulta con filtros opcionales (JPQL)
    @Query("""
        SELECT a FROM Auditoria a
        WHERE (:accion   IS NULL OR a.accion   = :accion)
          AND (:username IS NULL OR a.usuario.username = :username)
          AND (:desde    IS NULL OR a.fechaHora >= :desde)
          AND (:hasta    IS NULL OR a.fechaHora <= :hasta)
        ORDER BY a.fechaHora DESC
        """)
    Page<Auditoria> buscarConFiltros(
            @Param("accion")   AccionAuditoria accion,
            @Param("username") String username,
            @Param("desde")    LocalDateTime desde,
            @Param("hasta")    LocalDateTime hasta,
            Pageable pageable
    );
}
```

### 4. Servicio — `AuditoriaService.java`

```java
@Service
@Transactional(readOnly = true)
public class AuditoriaService {

    private final AuditoriaRepository auditoriaRepository;
    private final SesionUsuario       sesionUsuario;

    public AuditoriaService(AuditoriaRepository auditoriaRepository,
                            SesionUsuario sesionUsuario) {
        this.auditoriaRepository = auditoriaRepository;
        this.sesionUsuario       = sesionUsuario;
    }

    /**
     * Registra una acción auditable.
     * Se llama DESPUÉS de la operación exitosa en el servicio correspondiente.
     * Nunca debe lanzar excepción — si falla el registro, no debe revertir la operación original.
     *
     * @param accion  tipo de acción (enum)
     * @param detalle descripción contextual de la operación
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(AccionAuditoria accion, String detalle) {
        try {
            Usuario usuarioActual = Optional.ofNullable(sesionUsuario.getUsuarioActual())
                    .orElse(null);  // null en LOGIN_FALLIDO cuando el username no existe

            Auditoria entrada = Auditoria.crear(accion, usuarioActual, detalle);
            auditoriaRepository.save(entrada);
        } catch (Exception e) {
            // Log del error pero NO re-lanzar — la auditoría nunca debe cancelar la operación original
            log.error("Error al registrar auditoría [{}]: {}", accion, e.getMessage());
        }
    }

    /**
     * Consulta el historial de auditoría con filtros opcionales y paginación.
     */
    public Page<Auditoria> consultar(AccionAuditoria accion,
                                      String username,
                                      LocalDateTime desde,
                                      LocalDateTime hasta,
                                      int pagina,
                                      int tamano) {
        Pageable pageable = PageRequest.of(pagina, tamano, Sort.by("fechaHora").descending());
        return auditoriaRepository.buscarConFiltros(accion, username, desde, hasta, pageable);
    }
}
```

**Nota técnica — `Propagation.REQUIRES_NEW`:**
Si `registrar()` se llama desde un método `@Transactional` (ej. `PrestamoService.registrarPrestamo`), usa una transacción separada. Así, si la auditoría falla, **no** hace rollback del préstamo original.

### 5. Inyección con `@Lazy` — DT-09

Los servicios que usan `AuditoriaService` (ej. `PrestamoService`, `LibroService`) deben inyectarlo con `@Lazy` para evitar dependencia circular:

```java
// En PrestamoService.java, LibroService.java, etc.
@Lazy
private final AuditoriaService auditoriaService;

public PrestamoService(..., @Lazy AuditoriaService auditoriaService) {
    this.auditoriaService = auditoriaService;
}
```

### 6. Controlador Spring — `AuditoriaController.java`

```java
@Component
public class AuditoriaController {

    private final AuditoriaService auditoriaService;

    public AuditoriaController(AuditoriaService auditoriaService) {
        this.auditoriaService = auditoriaService;
    }

    public Page<Auditoria> consultar(AccionAuditoria accion,
                                      String username,
                                      LocalDateTime desde,
                                      LocalDateTime hasta,
                                      int pagina) {
        return auditoriaService.consultar(accion, username, desde, hasta, pagina, 50);
    }

    public List<AccionAuditoria> listarAcciones() {
        return List.of(AccionAuditoria.values());
    }
}
```

### 7. Vista FXML — `auditoria_panel.fxml` (estructura)

```xml
<!-- Barra de filtros superior -->
<!--   ComboBox acción | TextField username | DatePicker desde | DatePicker hasta | Botón Filtrar | Botón Limpiar -->

<!-- TableView read-only (sin botones de edición) -->
<!--   Columnas: Fecha/Hora | Usuario | Acción | Detalle -->

<!-- Paginación inferior (JavaFX Pagination control) -->
<!--   "Mostrando X-Y de Z registros" -->
```

**Controlador FXML `AuditoriaPanelFxController.java`:**

```java
public class AuditoriaPanelFxController implements Initializable {

    @Autowired private AuditoriaController auditoriaController;

    @FXML private ComboBox<AccionAuditoria> comboAccion;
    @FXML private TextField                 txtUsername;
    @FXML private DatePicker                dateDesde;
    @FXML private DatePicker                dateHasta;
    @FXML private TableView<Auditoria>      tablaAuditoria;
    @FXML private Pagination                paginacion;
    @FXML private Label                     lblTotal;

    private int paginaActual = 0;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        comboAccion.setItems(FXCollections.observableArrayList(
                Stream.concat(
                        Stream.of((AccionAuditoria) null),   // opción "Todas"
                        Arrays.stream(AccionAuditoria.values())
                ).collect(Collectors.toList())
        ));
        configurarTabla();
        cargarPagina(0);
        paginacion.currentPageIndexProperty().addListener((obs, old, val) -> cargarPagina(val.intValue()));
    }

    @FXML
    private void onFiltrar(ActionEvent e) {
        paginaActual = 0;
        cargarPagina(0);
    }

    private void cargarPagina(int pagina) {
        LocalDateTime desde = Optional.ofNullable(dateDesde.getValue())
                .map(LocalDate::atStartOfDay).orElse(null);
        LocalDateTime hasta = Optional.ofNullable(dateHasta.getValue())
                .map(d -> d.atTime(LocalTime.MAX)).orElse(null);

        Page<Auditoria> resultado = auditoriaController.consultar(
                comboAccion.getValue(), txtUsername.getText().trim(),
                desde, hasta, pagina);

        tablaAuditoria.setItems(FXCollections.observableArrayList(resultado.getContent()));
        paginacion.setPageCount(resultado.getTotalPages());
        lblTotal.setText("Total: " + resultado.getTotalElements() + " registros");
    }

    // Sin botones de edición/eliminación — tabla es estrictamente read-only
}
```

---

## Patrones y Buenas Prácticas

| Patrón | Dónde | Beneficio |
|---|---|---|
| `@Column(updatable=false)` en todos los campos | `Auditoria.java` | Hibernate no puede generar UPDATE — inmutabilidad a nivel ORM |
| Constructor de fábrica `Auditoria.crear()` | Entidad | Centraliza la lógica de creación, asigna `fechaHora` automáticamente |
| `Propagation.REQUIRES_NEW` | `AuditoriaService.registrar()` | Transacción separada — fallo en auditoría no revierte la operación original |
| `try-catch` silencioso en `registrar()` | `AuditoriaService` | La auditoría nunca cancela la operación de negocio |
| `@Lazy` en inyección de `AuditoriaService` | Servicios consumidores | Evita dependencia circular en el contexto Spring |
| `Page<Auditoria>` con `Pageable` | Consultas | Soporte de paginación desde el inicio — la tabla no carga toda la BD |
| `Optional.ofNullable` | `sesionUsuario.getUsuarioActual()` | Manejo seguro cuando el usuario de sesión puede ser null |

---

## Deudas Técnicas Relevantes

### DT-09 — `@Lazy` vs `ApplicationEventPublisher`

**Situación actual:** `AuditoriaService` se inyecta con `@Lazy` en los servicios que lo consumen para evitar dependencias circulares. Funciona, pero puede ocultar errores de configuración en tiempo de inicio.

**Alternativa futura (más limpia):**
```java
// En lugar de llamar AuditoriaService directamente:
applicationEventPublisher.publishEvent(new AuditoriaEvent(accion, detalle));

// AuditoriaService escucha:
@EventListener
@Async
public void onAuditoria(AuditoriaEvent event) {
    registrar(event.getAccion(), event.getDetalle());
}
```
Con eventos: desacoplamiento total, `@Async` para auditoría no bloqueante, sin `@Lazy`. Evaluar en iteración futura si aparecen problemas de ciclos.

---

## Criterios de Verificación

```
[ ] Registrar préstamo → aparece entrada REGISTRAR_PRESTAMO en tabla de auditoría
[ ] Login exitoso → entrada LOGIN_EXITOSO con username
[ ] Login fallido → entrada LOGIN_FALLIDO (usuario puede ser null si username no existe)
[ ] Ejecutar UPDATE en tabla auditoria vía SQL directo → Hibernate lanza error (updatable=false)
[ ] Filtro por acción → tabla muestra solo ese tipo de acción
[ ] Filtro por username → tabla muestra solo acciones de ese usuario
[ ] Filtro por rango de fechas → funciona correctamente
[ ] Paginación → navegar entre páginas sin re-cargar la página completa
[ ] Panel de auditoría NO aparece en el sidebar del Prestamista
[ ] Fallo en registrar auditoría → operación original NO se revierte (transacción separada)
```

**Comandos de validación:**
```sql
-- Ver últimas 20 entradas de auditoría
SELECT a.id_auditoria, a.accion, u.username, a.detalle, a.fecha_hora
FROM auditoria a
LEFT JOIN usuario u ON a.id_usuario = u.id_usuario
ORDER BY a.fecha_hora DESC
LIMIT 20;

-- Intentar UPDATE (debe fallar por trigger o lógica de app)
-- En Hibernate: updatable=false previene el SQL UPDATE automáticamente
```
