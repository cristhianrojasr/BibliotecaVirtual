# Fase 10 — Dashboard con Estadísticas

## Objetivo

Implementar un panel de métricas visuales con tarjetas de contadores, gráfico de barras de préstamos por mes (últimos 6 meses) y tablas con top 5 de libros más prestados y lectores más activos. Solo accesible para el Administrador.

## Estado

`⬜ Pendiente` — Requiere Fases 4, 6 y 7 completadas (Libro, Lector y Prestamo en BD).

## Dependencias

| Fase requerida | Por qué |
|---|---|
| Fase 4 — Catálogo de libros | Contadores de libros totales/disponibles/prestados |
| Fase 6 — Gestión de lectores | Contador de lectores totales/activos |
| Fase 7 — Préstamos | Contadores de préstamos activos; datos para gráfico y tops |
| Fase 3 — Shell de ventanas | Panel integrado en sidebar del Admin |

---

## Principios Aplicados

### SOLID

| Principio | Aplicación en esta fase |
|---|---|
| **SRP** | `EstadisticaService` solo calcula métricas; no modifica ningún dato del sistema |
| **OCP** | Nuevas métricas se agregan como nuevos métodos en `EstadisticaService` sin modificar los existentes |
| **ISP** | `EstadisticaService` expone únicamente operaciones de lectura; el controlador no hereda métodos de escritura |
| **DIP** | `DashboardController` depende de la interfaz `EstadisticaService`, no de la implementación |

### Programación Funcional

- **`record`** `EstadisticasGenerales` — contenedor inmutable para las 6 métricas del panel superior
- **`record`** `LibroTop` y **`record`** `LectorTop` — proyecciones inmutables para los rankings
- **Streams** con `Collectors.toUnmodifiableList()` para listas de resultados
- **`Map<String, Long>`** para el gráfico de barras (clave = "mes/año", valor = conteo) — procesado con streams desde la query JPQL

### Escalabilidad

- Todas las queries usan `JPQL` con `GROUP BY` + `COUNT` — ejecutadas en BD, no en memoria Java
- **DT-13**: Las queries de estadísticas son candidatas a `@Cacheable` (Spring Cache + Caffeine) si el volumen crece. La implementación actual no usa caché, pero la firma de los métodos es compatible para agregar `@Cacheable("estadisticas")` sin cambiar el caller
- El gráfico limita a últimos N meses (configurable) — no carga todo el historial

---

## Archivos a Crear

```
src/main/java/com/biblioteca/
├── service/
│   └── EstadisticaService.java             ← @Service, readOnly=true, métricas JPQL
├── controller/
│   └── DashboardController.java            ← @Component Spring (solo Admin)
└── view/
    ├── DashboardPanelFxController.java     ← controlador FXML
    └── fxml/
        └── dashboard_panel.fxml
```

---

## Detalle de Implementación

### 1. Records de Proyección — DTOs Inmutables

```java
// Dentro de EstadisticaService (o en paquete model/dto/)

/** Métricas generales del sistema */
public record EstadisticasGenerales(
        long totalLibros,
        long librosDisponibles,
        long librosPrestados,
        long totalLectores,
        long lectoresActivos,
        long prestamosActivos
) {}

/** Top libro por cantidad de préstamos */
public record LibroTop(
        String titulo,
        String autor,
        long totalPrestamos
) {}

/** Top lector por cantidad de préstamos */
public record LectorTop(
        String nombreCompleto,
        String dni,
        long totalPrestamos
) {}

/** Punto del gráfico: mes + año + cantidad de préstamos */
public record PrestamoPorMes(
        int anio,
        int mes,
        long cantidad
) {
    /** Etiqueta para mostrar en el eje X del gráfico */
    public String etiqueta() {
        return Month.of(mes).getDisplayName(TextStyle.SHORT, new Locale("es", "PE"))
               + " " + anio;
    }
}
```

### 2. Repositorios — Queries Adicionales

**En `LibroRepository.java`** (agregar):
```java
// Total de libros
long countBy();

// Libros disponibles
long countByDisponibleTrue();

// Top 5 libros más prestados
@Query("""
    SELECT new com.biblioteca.service.EstadisticaService$LibroTop(
        l.titulo, a.nombre, COUNT(p.idPrestamo)
    )
    FROM Prestamo p
    JOIN p.libro l
    JOIN l.autor a
    GROUP BY l.titulo, a.nombre
    ORDER BY COUNT(p.idPrestamo) DESC
    """)
List<LibroTop> findTop5MasPrestados(Pageable pageable);
```

**En `LectorRepository.java`** (agregar):
```java
long countBy();
long countByActivoTrue();

// Top 5 lectores más activos
@Query("""
    SELECT new com.biblioteca.service.EstadisticaService$LectorTop(
        CONCAT(lec.nombre, ' ', lec.apellido), lec.dni, COUNT(p.idPrestamo)
    )
    FROM Prestamo p
    JOIN p.lector lec
    GROUP BY lec.nombre, lec.apellido, lec.dni
    ORDER BY COUNT(p.idPrestamo) DESC
    """)
List<LectorTop> findTop5MasActivos(Pageable pageable);
```

**En `PrestamoRepository.java`** (agregar):
```java
long countByEstado(EstadoPrestamo estado);

// Préstamos agrupados por mes/año para el gráfico
@Query("""
    SELECT new com.biblioteca.service.EstadisticaService$PrestamoPorMes(
        YEAR(p.fechaPrestamo), MONTH(p.fechaPrestamo), COUNT(p.idPrestamo)
    )
    FROM Prestamo p
    WHERE p.fechaPrestamo >= :desde
    GROUP BY YEAR(p.fechaPrestamo), MONTH(p.fechaPrestamo)
    ORDER BY YEAR(p.fechaPrestamo), MONTH(p.fechaPrestamo)
    """)
List<PrestamoPorMes> findPrestamosPorMes(@Param("desde") LocalDateTime desde);
```

### 3. Servicio — `EstadisticaService.java`

```java
@Service
@Transactional(readOnly = true)
public class EstadisticaService {

    private final LibroRepository    libroRepository;
    private final LectorRepository   lectorRepository;
    private final PrestamoRepository prestamoRepository;

    public EstadisticaService(LibroRepository libroRepository,
                               LectorRepository lectorRepository,
                               PrestamoRepository prestamoRepository) {
        this.libroRepository    = libroRepository;
        this.lectorRepository   = lectorRepository;
        this.prestamoRepository = prestamoRepository;
    }

    /**
     * Retorna las 6 métricas del panel superior del dashboard.
     * Compatible con @Cacheable (DT-13) — agregar sin cambiar esta firma.
     */
    public EstadisticasGenerales obtenerEstadisticasGenerales() {
        return new EstadisticasGenerales(
                libroRepository.countBy(),
                libroRepository.countByDisponibleTrue(),
                libroRepository.countByDisponibleFalse(),
                lectorRepository.countBy(),
                lectorRepository.countByActivoTrue(),
                prestamoRepository.countByEstado(EstadoPrestamo.ACTIVO)
        );
    }

    /**
     * Top 5 libros con más préstamos históricos.
     */
    public List<LibroTop> obtenerTop5LibrosMasPrestados() {
        Pageable top5 = PageRequest.of(0, 5);
        return libroRepository.findTop5MasPrestados(top5);
    }

    /**
     * Top 5 lectores con más préstamos históricos.
     */
    public List<LectorTop> obtenerTop5LectoresMasActivos() {
        Pageable top5 = PageRequest.of(0, 5);
        return lectorRepository.findTop5MasActivos(top5);
    }

    /**
     * Datos para el gráfico de barras: préstamos de los últimos N meses.
     *
     * @param meses número de meses hacia atrás (ej. 6)
     * @return lista ordenada de PrestamoPorMes, rellenando con 0 los meses sin datos
     */
    public List<PrestamoPorMes> obtenerPrestamosPorMes(int meses) {
        LocalDateTime desde = LocalDateTime.now().minusMonths(meses).withDayOfMonth(1);
        List<PrestamoPorMes> datosBd = prestamoRepository.findPrestamosPorMes(desde);

        // Construir mapa de resultados para lookup O(1)
        Map<String, Long> mapaDatos = datosBd.stream()
                .collect(Collectors.toMap(
                        p -> p.anio() + "-" + p.mes(),
                        PrestamoPorMes::cantidad
                ));

        // Generar todos los meses del rango, rellenando con 0 los que no tienen datos
        return IntStream.rangeClosed(1, meses)
                .mapToObj(i -> LocalDate.now().minusMonths(meses - i))
                .map(fecha -> new PrestamoPorMes(
                        fecha.getYear(),
                        fecha.getMonthValue(),
                        mapaDatos.getOrDefault(fecha.getYear() + "-" + fecha.getMonthValue(), 0L)
                ))
                .collect(Collectors.toUnmodifiableList());
    }
}
```

**Patrón clave en `obtenerPrestamosPorMes`:**
- La query JPQL solo retorna meses con datos
- `IntStream.rangeClosed` genera todos los meses del rango
- `mapaDatos.getOrDefault(...)` rellena con `0L` los meses sin préstamos
- Resultado: gráfico siempre muestra N barras, incluso si algunos meses están vacíos

### 4. Controlador Spring — `DashboardController.java`

```java
@Component
public class DashboardController {

    private final EstadisticaService estadisticaService;

    public DashboardController(EstadisticaService estadisticaService) {
        this.estadisticaService = estadisticaService;
    }

    public EstadisticaService.EstadisticasGenerales obtenerMetricas() {
        return estadisticaService.obtenerEstadisticasGenerales();
    }

    public List<EstadisticaService.LibroTop> obtenerTopLibros() {
        return estadisticaService.obtenerTop5LibrosMasPrestados();
    }

    public List<EstadisticaService.LectorTop> obtenerTopLectores() {
        return estadisticaService.obtenerTop5LectoresMasActivos();
    }

    public List<EstadisticaService.PrestamoPorMes> obtenerDatosGrafico(int meses) {
        return estadisticaService.obtenerPrestamosPorMes(meses);
    }
}
```

### 5. Controlador FXML — `DashboardPanelFxController.java`

```java
public class DashboardPanelFxController implements Initializable {

    @Autowired private DashboardController dashboardController;

    // ── Tarjetas de métricas ──────────────────────────────────────────────────
    @FXML private Label lblTotalLibros;
    @FXML private Label lblLibrosDisponibles;
    @FXML private Label lblLibrosPrestados;
    @FXML private Label lblTotalLectores;
    @FXML private Label lblLectoresActivos;
    @FXML private Label lblPrestamosActivos;

    // ── Gráfico ───────────────────────────────────────────────────────────────
    @FXML private BarChart<String, Number>      graficoPrestamosMes;
    @FXML private CategoryAxis                  ejeX;
    @FXML private NumberAxis                    ejeY;

    // ── Tablas de ranking ─────────────────────────────────────────────────────
    @FXML private TableView<EstadisticaService.LibroTop>   tablaTopLibros;
    @FXML private TableView<EstadisticaService.LectorTop>  tablaTopLectores;

    // ── Botón de refresco ─────────────────────────────────────────────────────
    @FXML private Button btnRefrescar;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        cargarDashboard();
    }

    @FXML
    private void onRefrescar(ActionEvent event) {
        cargarDashboard();
    }

    private void cargarDashboard() {
        cargarMetricas();
        cargarGrafico();
        cargarTopLibros();
        cargarTopLectores();
    }

    private void cargarMetricas() {
        EstadisticaService.EstadisticasGenerales m = dashboardController.obtenerMetricas();
        lblTotalLibros.setText(String.valueOf(m.totalLibros()));
        lblLibrosDisponibles.setText(String.valueOf(m.librosDisponibles()));
        lblLibrosPrestados.setText(String.valueOf(m.librosPrestados()));
        lblTotalLectores.setText(String.valueOf(m.totalLectores()));
        lblLectoresActivos.setText(String.valueOf(m.lectoresActivos()));
        lblPrestamosActivos.setText(String.valueOf(m.prestamosActivos()));
    }

    private void cargarGrafico() {
        List<EstadisticaService.PrestamoPorMes> datos = dashboardController.obtenerDatosGrafico(6);

        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.setName("Préstamos por mes");

        datos.stream()
             .map(p -> new XYChart.Data<String, Number>(p.etiqueta(), p.cantidad()))
             .forEach(serie.getData()::add);

        graficoPrestamosMes.getData().setAll(serie);
    }

    private void cargarTopLibros() {
        tablaTopLibros.setItems(FXCollections.observableArrayList(
                dashboardController.obtenerTopLibros()));
    }

    private void cargarTopLectores() {
        tablaTopLectores.setItems(FXCollections.observableArrayList(
                dashboardController.obtenerTopLectores()));
    }
}
```

### 6. Vista FXML — `dashboard_panel.fxml` (estructura)

```xml
<!-- ScrollPane raíz para dashboards con mucho contenido -->
<!-- Fila 1: 6 tarjetas de métricas (HBox o GridPane) -->
<!--   Cada tarjeta: VBox con Label grande (número) + Label pequeño (descripción) -->
<!-- Fila 2: BarChart (ocupa 100% del ancho) — préstamos por mes -->
<!-- Fila 3: HBox con dos TableView al 50% cada uno -->
<!--   Tabla izquierda: Top 5 libros más prestados (Título | Autor | Préstamos) -->
<!--   Tabla derecha: Top 5 lectores más activos (Nombre | DNI | Préstamos) -->
<!-- Botón "Refrescar" en esquina superior derecha -->
```

---

## Patrones y Buenas Prácticas

| Patrón | Dónde | Beneficio |
|---|---|---|
| `record` para DTOs | `EstadisticasGenerales`, `LibroTop`, `LectorTop`, `PrestamoPorMes` | Inmutabilidad, sin boilerplate, tipo seguro |
| `IntStream` + `mapToObj` | `obtenerPrestamosPorMes` | Genera rango de fechas de forma declarativa |
| `mapaDatos.getOrDefault` | `obtenerPrestamosPorMes` | Rellena meses vacíos con 0 sin bucle imperativo |
| JPQL con `GROUP BY` + `COUNT` | Queries en repos | Lógica de agregación en BD, no en Java |
| `PageRequest.of(0, 5)` | Queries top-5 | Paginación limita resultados en BD, no en memoria |
| `@Transactional(readOnly = true)` | `EstadisticaService` completo | PostgreSQL optimiza lecturas; sin locks de escritura |
| Streams para poblar `BarChart` | `cargarGrafico()` | Código declarativo, sin bucle for manual |

---

## Deudas Técnicas Relevantes

### DT-13 — `EstadisticaService` sin caché

**Situación actual:** Cada acceso al dashboard ejecuta 6+ queries a BD simultáneamente.

**Solución futura con Spring Cache + Caffeine:**
```xml
<!-- pom.xml -->
<dependency>
    <groupId>com.github.ben-manes.caffeine</groupId>
    <artifactId>caffeine</artifactId>
</dependency>
```

```java
// En EstadisticaService — agregar sin cambiar la firma:
@Cacheable(value = "estadisticas", key = "'generales'")
public EstadisticasGenerales obtenerEstadisticasGenerales() { ... }

// Invalidar caché al registrar préstamo/devolución en PrestamoService:
@CacheEvict(value = "estadisticas", allEntries = true)
@Transactional
public Prestamo registrarPrestamo(...) { ... }
```

La firma de los métodos es idéntica — el caller no necesita cambios.

---

## Criterios de Verificación

```
[ ] Panel carga correctamente con 6 tarjetas de métricas con valores reales de BD
[ ] totalLibros = conteo real de tabla libro
[ ] librosDisponibles + librosPrestados = totalLibros
[ ] BarChart muestra exactamente 6 barras (meses con datos y meses vacíos con barra en 0)
[ ] Tabla top libros muestra hasta 5 registros ordenados de mayor a menor préstamos
[ ] Tabla top lectores idem
[ ] Botón "Refrescar" recarga todos los datos desde BD
[ ] Panel NO aparece en sidebar del Prestamista
[ ] Registrar un nuevo préstamo → refrescar dashboard → contador de préstamos activos +1
```

**Comandos de validación:**
```sql
-- Verificar top libros manualmente
SELECT l.titulo, a.nombre AS autor, COUNT(p.id_prestamo) AS total
FROM prestamo p
JOIN libro l ON p.id_libro = l.id_libro
JOIN autor a ON l.id_autor = a.id_autor
GROUP BY l.titulo, a.nombre
ORDER BY total DESC
LIMIT 5;

-- Verificar préstamos por mes
SELECT EXTRACT(YEAR FROM fecha_prestamo) AS anio,
       EXTRACT(MONTH FROM fecha_prestamo) AS mes,
       COUNT(*) AS cantidad
FROM prestamo
GROUP BY anio, mes
ORDER BY anio, mes;
```
