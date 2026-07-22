# Fase 8 — Historial de Préstamos por Lector

## Objetivo

Implementar un panel de consulta de historial completo de préstamos filtrado por DNI del lector. Accesible desde ambas shells (Administrador y Prestamista). Incluye tarjeta resumen del lector y tabla filtrable por estado y rango de fechas.

## Estado

`⬜ Pendiente` — Requiere Fases 6 y 7 completadas.

## Dependencias

| Fase requerida | Por qué |
|---|---|
| Fase 6 — Gestión de lectores | Entidad `Lector` + `LectorRepository` deben existir |
| Fase 7 — Préstamos | Entidad `Prestamo` + `PrestamoRepository` deben existir |
| Fase 3 — Shell de ventanas | El panel se integra en sidebar de Admin y Prestamista |

---

## Principios Aplicados

### SOLID

| Principio | Aplicación en esta fase |
|---|---|
| **SRP** | `HistorialService` solo consulta historial; no modifica préstamos ni lectores |
| **OCP** | Nuevos filtros (ej. rango de páginas, área del libro) se agregan sin modificar `obtenerHistorialPorDni` |
| **ISP** | `HistorialService` expone solo operaciones de lectura — no hereda métodos de escritura |
| **DIP** | `HistorialController` depende de la interfaz `HistorialService`, no de su implementación |

### Programación Funcional

- **`Optional<Lector>`** en búsqueda por DNI — manejo explícito del caso "lector no existe"
- **Streams con predicados combinados** para filtrar por estado + rango de fechas:
  ```java
  prestamos.stream()
      .filter(estadoFilter)
      .filter(fechaFilter)
      .collect(Collectors.toUnmodifiableList())
  ```
- **Predicados componibles** (`Predicate<Prestamo>`) — los filtros de estado y fecha se componen con `.and()`
- **`Collectors.groupingBy`** para calcular contadores (activos/devueltos) sin bucles
- **Binding de JavaFX**: `filteredList.setPredicate(...)` — el filtrado de la tabla es reactivo, sin re-consultar BD

### Escalabilidad

- `HistorialService` es `@Transactional(readOnly = true)` — PostgreSQL puede optimizar queries de solo lectura
- El panel carga el historial una sola vez; el filtrado por estado/fechas se hace **en memoria con `FilteredList<Prestamo>`** — sin queries adicionales a BD por cada cambio de filtro
- Si el historial de un lector crece mucho, se puede agregar paginación (`Pageable`) en `PrestamoRepository` sin cambiar la interfaz pública de `HistorialService`

---

## Archivos a Crear

```
src/main/java/com/biblioteca/
├── service/
│   └── HistorialService.java                  ← @Service, readOnly=true
├── controller/
│   └── HistorialController.java               ← @Component Spring
└── view/
    ├── HistorialPanelFxController.java        ← controlador FXML
    └── fxml/
        └── historial_panel.fxml
```

---

## Detalle de Implementación

### 1. Servicio — `HistorialService.java`

```java
@Service
@Transactional(readOnly = true)
public class HistorialService {

    private final LectorRepository lectorRepository;
    private final PrestamoRepository prestamoRepository;

    public HistorialService(LectorRepository lectorRepository,
                            PrestamoRepository prestamoRepository) {
        this.lectorRepository   = lectorRepository;
        this.prestamoRepository = prestamoRepository;
    }

    /**
     * Busca el lector por DNI y retorna su historial completo de préstamos.
     *
     * @param dni  DNI del lector (8 dígitos)
     * @return     Optional vacío si el lector no existe
     */
    public Optional<ResumenHistorial> obtenerHistorialPorDni(String dni) {
        return lectorRepository.findByDni(dni)
                .map(lector -> {
                    List<Prestamo> prestamos = prestamoRepository
                            .findByLector_IdLectorOrderByFechaPrestamDesc(lector.getIdLector());
                    return buildResumen(lector, prestamos);
                });
    }

    /** Record inmutable con lector + estadísticas + lista completa */
    public record ResumenHistorial(
            Lector lector,
            List<Prestamo> prestamos,
            long totalActivos,
            long totalDevueltos,
            long totalHistorico
    ) {}

    // ── Privados ─────────────────────────────────────────────────────────────

    private ResumenHistorial buildResumen(Lector lector, List<Prestamo> prestamos) {
        Map<EstadoPrestamo, Long> contadores = prestamos.stream()
                .collect(Collectors.groupingBy(Prestamo::getEstado, Collectors.counting()));

        return new ResumenHistorial(
                lector,
                Collections.unmodifiableList(prestamos),
                contadores.getOrDefault(EstadoPrestamo.ACTIVO, 0L),
                contadores.getOrDefault(EstadoPrestamo.DEVUELTO, 0L),
                prestamos.size()
        );
    }
}
```

**Notas de diseño:**
- `ResumenHistorial` es un `record` — inmutable por naturaleza (Java 16+, disponible en Java 21)
- `Map<EstadoPrestamo, Long>` de `groupingBy` evita dos streams separados para contar activos y devueltos
- `Collections.unmodifiableList()` protege la lista interna de modificaciones accidentales en el caller

### 2. Controlador Spring — `HistorialController.java`

```java
@Component
public class HistorialController {

    private final HistorialService historialService;

    public HistorialController(HistorialService historialService) {
        this.historialService = historialService;
    }

    /**
     * Busca historial por DNI. Retorna Optional vacío si el lector no existe.
     */
    public Optional<HistorialService.ResumenHistorial> buscarPorDni(String dni) {
        if (dni == null || dni.isBlank() || !dni.matches("\\d{8}")) {
            return Optional.empty();
        }
        return historialService.obtenerHistorialPorDni(dni.trim());
    }
}
```

### 3. Controlador FXML — `HistorialPanelFxController.java`

```java
public class HistorialPanelFxController implements Initializable {

    @Autowired private HistorialController historialController;

    // ── Controles de búsqueda ─────────────────────────────────────────────────
    @FXML private TextField txtDni;
    @FXML private Button    btnBuscar;

    // ── Tarjeta del lector ────────────────────────────────────────────────────
    @FXML private VBox  tarjetaLector;       // visible solo cuando hay resultados
    @FXML private Label lblNombreCompleto;
    @FXML private Label lblDni;
    @FXML private Label lblEstadoLector;
    @FXML private Label lblTotalActivos;
    @FXML private Label lblTotalDevueltos;
    @FXML private Label lblTotalHistorico;

    // ── Filtros de la tabla ───────────────────────────────────────────────────
    @FXML private ComboBox<String>   comboFiltroEstado;  // "Todos", "ACTIVO", "DEVUELTO"
    @FXML private DatePicker         dateDesde;
    @FXML private DatePicker         dateHasta;

    // ── Tabla ─────────────────────────────────────────────────────────────────
    @FXML private TableView<Prestamo>           tablaPrestamos;
    @FXML private TableColumn<Prestamo, String> colEstado;
    @FXML private TableColumn<Prestamo, String> colTitulo;
    @FXML private TableColumn<Prestamo, String> colFechaPrestamo;
    @FXML private TableColumn<Prestamo, String> colFechaDevolucion;

    @FXML private Label lblMensaje;

    private ObservableList<Prestamo> datosOriginales = FXCollections.observableArrayList();
    private FilteredList<Prestamo>   datosFiltrados;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarTabla();
        configurarFiltros();
        tarjetaLector.setVisible(false);

        // Buscar al presionar Enter en el campo DNI
        txtDni.setOnAction(e -> onBuscar(null));
    }

    @FXML
    private void onBuscar(ActionEvent event) {
        String dni = txtDni.getText().trim();
        historialController.buscarPorDni(dni)
                .ifPresentOrElse(
                        this::mostrarResultados,
                        () -> mostrarMensaje("No se encontró ningún lector con DNI: " + dni)
                );
    }

    private void mostrarResultados(HistorialService.ResumenHistorial resumen) {
        // Actualizar tarjeta
        lblNombreCompleto.setText(resumen.lector().getNombre() + " " + resumen.lector().getApellido());
        lblDni.setText("DNI: " + resumen.lector().getDni());
        lblEstadoLector.setText(resumen.lector().isActivo() ? "Activo" : "Inactivo");
        lblTotalActivos.setText(String.valueOf(resumen.totalActivos()));
        lblTotalDevueltos.setText(String.valueOf(resumen.totalDevueltos()));
        lblTotalHistorico.setText(String.valueOf(resumen.totalHistorico()));
        tarjetaLector.setVisible(true);

        // Cargar datos en tabla
        datosOriginales.setAll(resumen.prestamos());
        aplicarFiltros();
    }

    /** Aplica filtros combinados usando Predicate<Prestamo> */
    private void aplicarFiltros() {
        Predicate<Prestamo> filtroEstado = buildFiltroEstado();
        Predicate<Prestamo> filtroFecha  = buildFiltroFecha();
        datosFiltrados.setPredicate(filtroEstado.and(filtroFecha));
    }

    private Predicate<Prestamo> buildFiltroEstado() {
        String seleccion = comboFiltroEstado.getValue();
        if (seleccion == null || "Todos".equals(seleccion)) {
            return prestamo -> true;
        }
        EstadoPrestamo estado = EstadoPrestamo.valueOf(seleccion);
        return prestamo -> prestamo.getEstado() == estado;
    }

    private Predicate<Prestamo> buildFiltroFecha() {
        LocalDate desde = dateDesde.getValue();
        LocalDate hasta = dateHasta.getValue();

        return prestamo -> {
            LocalDate fechaPrestamo = prestamo.getFechaPrestamo().toLocalDate();
            boolean despuesDe = desde == null || !fechaPrestamo.isBefore(desde);
            boolean antesDe   = hasta == null || !fechaPrestamo.isAfter(hasta);
            return despuesDe && antesDe;
        };
    }

    private void configurarFiltros() {
        comboFiltroEstado.setItems(FXCollections.observableArrayList("Todos", "ACTIVO", "DEVUELTO"));
        comboFiltroEstado.setValue("Todos");
        datosFiltrados = new FilteredList<>(datosOriginales, p -> true);
        tablaPrestamos.setItems(new SortedList<>(datosFiltrados));

        // Listeners para re-filtrar automáticamente
        comboFiltroEstado.valueProperty().addListener((obs, old, val) -> aplicarFiltros());
        dateDesde.valueProperty().addListener((obs, old, val) -> aplicarFiltros());
        dateHasta.valueProperty().addListener((obs, old, val) -> aplicarFiltros());
    }

    private void configurarTabla() {
        // Resaltar filas ACTIVO con estilo CSS distinto
        tablaPrestamos.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(Prestamo item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("fila-activo");
                if (!empty && item != null && item.getEstado() == EstadoPrestamo.ACTIVO) {
                    getStyleClass().add("fila-activo");
                }
            }
        });
    }

    private void mostrarMensaje(String mensaje) {
        tarjetaLector.setVisible(false);
        datosOriginales.clear();
        lblMensaje.setText(mensaje);
    }
}
```

### 4. Integración con Fase 6

El botón **"Ver historial"** en `LectorPanelFxController` debe:
1. Obtener el DNI del lector seleccionado
2. Navegar al panel `historial_panel.fxml` (via `BorderPane.setCenter`)
3. Pre-cargar el DNI en `txtDni` y disparar `onBuscar`

```java
// En LectorPanelFxController.java
@FXML
private void onVerHistorial(ActionEvent event) {
    Lector seleccionado = tablaLectores.getSelectionModel().getSelectedItem();
    if (seleccionado != null) {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/historial_panel.fxml"));
        loader.setControllerFactory(ctx::getBean);
        Parent panel = loader.load();
        HistorialPanelFxController historialCtrl = loader.getController();
        historialCtrl.precargarDni(seleccionado.getDni());  // método público en HistorialPanelFxController
        shellView.setContent(panel);
    }
}
```

---

## Patrones y Buenas Prácticas

| Patrón | Dónde | Beneficio |
|---|---|---|
| `record` inmutable | `ResumenHistorial` | Java 21 — elimina boilerplate, garantiza inmutabilidad |
| `Optional.ifPresentOrElse` | `onBuscar()` en FXML controller | Elimina null checks y bloques if/else verbosos |
| `FilteredList` + `SortedList` | Tabla de historial | Filtrado reactivo en memoria sin queries adicionales a BD |
| `Predicate<T>.and()` | `buildFiltroEstado().and(buildFiltroFecha())` | Composición de predicados — OCP: nuevos filtros sin tocar lógica existente |
| `Collectors.groupingBy` | `buildResumen()` en `HistorialService` | Un solo recorrido del stream para calcular todos los contadores |
| `@Transactional(readOnly = true)` | `HistorialService` completo | PostgreSQL optimiza queries de solo lectura |
| Escucha reactiva en filtros | `valueProperty().addListener(...)` | UI se actualiza automáticamente al cambiar filtros, sin botón "Aplicar" |

---

## Criterios de Verificación

```
[ ] Buscar DNI existente → muestra tarjeta con nombre, apellido, contadores y tabla de préstamos
[ ] Buscar DNI inexistente → muestra mensaje de error, no lanza NullPointerException
[ ] Buscar DNI con formato inválido (<8 dígitos) → mensaje de validación, sin consulta a BD
[ ] Filtro por estado ACTIVO → tabla muestra solo préstamos activos
[ ] Filtro por estado DEVUELTO → tabla muestra solo devueltos
[ ] Filtro por rango de fechas → tabla filtra correctamente
[ ] Filtros combinados (estado + fecha) → funcionan juntos
[ ] Filas con estado ACTIVO tienen color diferenciado (CSS fila-activo)
[ ] Botón "Ver historial" en panel Lectores precarga el DNI automáticamente
[ ] Panel está disponible en sidebar de Admin Y de Prestamista
```
