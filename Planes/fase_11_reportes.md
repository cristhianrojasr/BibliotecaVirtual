# Fase 11 — Reportes con JasperReports

## Objetivo

Generar reportes PDF desde el sistema usando JasperReports 7.0.1, exportarlos al escritorio del usuario y abrirlos automáticamente. Los reportes están disponibles tanto para el Administrador como para el Prestamista, con la excepción del reporte de usuarios del sistema (solo Admin).

## Estado

`⬜ Pendiente` — Requiere Fases 4, 6 y 7 completadas. Requiere **Jaspersoft Studio** instalado para diseñar las plantillas `.jrxml`.

## Dependencias

| Fase requerida | Por qué |
|---|---|
| Fase 4 — Catálogo de libros | Datos de libros/autores/editoriales para reportes de inventario |
| Fase 6 — Gestión de lectores | Datos de lectores para el reporte de lectores |
| Fase 7 — Préstamos | Datos de préstamos para reportes de préstamos y historial |
| Fase 3 — Shell de ventanas | Opción "Reportes" en sidebar de Admin y Prestamista |

---

## Principios Aplicados

### SOLID

| Principio | Aplicación en esta fase |
|---|---|
| **SRP** | `ReporteService` solo genera y exporta PDFs; obtener los datos es responsabilidad de los servicios de dominio |
| **OCP** | Agregar un nuevo reporte = agregar una plantilla `.jrxml` + un método en `ReporteService`. Sin modificar la infraestructura de generación |
| **ISP** | `ReporteService` expone métodos específicos por reporte, no una API genérica que el caller deba conocer internamente |
| **DIP** | `ReporteController` depende de `ReporteService` como abstracción, no del API de JasperReports directamente |

### Programación Funcional

- **`Optional<File>`** para el resultado de exportación — el caller sabe explícitamente si el archivo se creó
- **Streams** para construir los `JRBeanCollectionDataSource` desde listas de dominio
- **Funciones puras de conversión**: métodos `private` que transforman entidades a mapas de parámetros sin efectos secundarios
- **Inmutabilidad de parámetros**: `Map.copyOf(params)` antes de pasar a JasperReports — el mapa no puede mutar durante la generación

### Escalabilidad

- La clase base `ReporteService` separa la **infraestructura** (compilar jrxml, exportar PDF, abrir archivo) de la **preparación de datos** (responsabilidad de cada método específico)
- Las plantillas `.jrxml` se compilan una sola vez al primer uso y se cachean como `JasperReport` en un `ConcurrentHashMap` — no se recompilan en cada exportación
- En el futuro se puede agregar exportación a XLSX o HTML extendiendo el método `exportar(JasperPrint, TipoExportacion)` sin cambiar los callers

---

## Archivos a Crear

```
src/main/java/com/biblioteca/
├── service/
│   └── ReporteService.java                  ← @Service — infraestructura JasperReports
├── controller/
│   └── ReporteController.java               ← @Component Spring
└── view/
    ├── ReportePanelFxController.java        ← controlador FXML con botones por reporte
    └── fxml/
        └── reporte_panel.fxml

src/main/resources/reports/
├── reporte_prestamos_activos.jrxml          ← plantilla JasperReports
├── reporte_historial_lector.jrxml
├── reporte_inventario_libros.jrxml
├── reporte_lectores.jrxml
└── reporte_usuarios_sistema.jrxml           ← solo Admin
```

> **DT-10**: Las plantillas `.jrxml` se diseñan con **Jaspersoft Studio** (herramienta externa gratuita). Instalar antes de abordar esta fase. Descarga: https://community.jaspersoft.com/download-jaspersoft/community-edition/

---

## Detalle de Implementación

### 1. Enum — Tipos de Reporte

```java
// Dentro de ReporteService o como enum separado
public enum TipoReporte {
    PRESTAMOS_ACTIVOS("reporte_prestamos_activos.jrxml", "Préstamos_Activos"),
    HISTORIAL_LECTOR("reporte_historial_lector.jrxml", "Historial_Lector"),
    INVENTARIO_LIBROS("reporte_inventario_libros.jrxml", "Inventario_Libros"),
    LECTORES("reporte_lectores.jrxml", "Lectores"),
    USUARIOS_SISTEMA("reporte_usuarios_sistema.jrxml", "Usuarios_Sistema");  // solo Admin

    public final String archivoJrxml;
    public final String nombreBase;     // para el nombre del PDF en Desktop

    TipoReporte(String archivoJrxml, String nombreBase) {
        this.archivoJrxml = archivoJrxml;
        this.nombreBase   = nombreBase;
    }
}
```

### 2. Servicio — `ReporteService.java`

```java
@Service
public class ReporteService {

    // Caché de reportes compilados — compilar una sola vez por sesión
    private final Map<String, JasperReport> reporteCache = new ConcurrentHashMap<>();

    private final PrestamoService  prestamoService;
    private final LibroService     libroService;
    private final LectorService    lectorService;
    private final UsuarioAdminService usuarioService;

    public ReporteService(PrestamoService prestamoService,
                          LibroService libroService,
                          LectorService lectorService,
                          UsuarioAdminService usuarioService) {
        this.prestamoService  = prestamoService;
        this.libroService     = libroService;
        this.lectorService    = lectorService;
        this.usuarioService   = usuarioService;
    }

    // ── API pública — un método por reporte ──────────────────────────────────

    /** Genera PDF con todos los préstamos activos */
    public Optional<File> generarPrestamosActivos() {
        List<Prestamo> datos = prestamoService.obtenerPrestamosActivos();
        Map<String, Object> params = Map.of(
                "TITULO", "Préstamos Activos",
                "FECHA_GENERACION", LocalDate.now().toString()
        );
        return exportarReporte(TipoReporte.PRESTAMOS_ACTIVOS, params,
                new JRBeanCollectionDataSource(datos));
    }

    /** Genera PDF del historial completo de un lector por DNI */
    public Optional<File> generarHistorialLector(String dni) {
        return lectorService.buscarPorDni(dni)
                .map(lector -> {
                    List<Prestamo> prestamos = prestamoService.obtenerHistorialLector(lector.getIdLector());
                    Map<String, Object> params = Map.of(
                            "TITULO",   "Historial del Lector",
                            "DNI",      lector.getDni(),
                            "NOMBRE",   lector.getNombre() + " " + lector.getApellido(),
                            "FECHA_GENERACION", LocalDate.now().toString()
                    );
                    return exportarReporte(TipoReporte.HISTORIAL_LECTOR, params,
                            new JRBeanCollectionDataSource(prestamos)).orElse(null);
                });
    }

    /** Genera PDF del inventario completo de libros */
    public Optional<File> generarInventarioLibros() {
        List<Libro> libros = libroService.listarTodos();
        Map<String, Object> params = Map.of(
                "TITULO", "Inventario de Libros",
                "FECHA_GENERACION", LocalDate.now().toString()
        );
        return exportarReporte(TipoReporte.INVENTARIO_LIBROS, params,
                new JRBeanCollectionDataSource(libros));
    }

    /** Genera PDF del padrón de lectores */
    public Optional<File> generarLectores() {
        List<Lector> lectores = lectorService.listarTodos();
        Map<String, Object> params = Map.of(
                "TITULO", "Padrón de Lectores",
                "FECHA_GENERACION", LocalDate.now().toString()
        );
        return exportarReporte(TipoReporte.LECTORES, params,
                new JRBeanCollectionDataSource(lectores));
    }

    /** Genera PDF de usuarios del sistema — SOLO ADMIN */
    public Optional<File> generarUsuariosSistema() {
        List<Usuario> usuarios = usuarioService.listarTodos();
        Map<String, Object> params = Map.of(
                "TITULO", "Usuarios del Sistema",
                "FECHA_GENERACION", LocalDate.now().toString()
        );
        return exportarReporte(TipoReporte.USUARIOS_SISTEMA, params,
                new JRBeanCollectionDataSource(usuarios));
    }

    // ── Infraestructura de generación — privada ───────────────────────────────

    /**
     * Compila (o recupera de caché), llena y exporta el reporte a PDF en el Desktop.
     * Abre el PDF automáticamente con el visor del sistema operativo.
     *
     * @return Optional con el File creado, vacío si ocurre algún error
     */
    private Optional<File> exportarReporte(TipoReporte tipo,
                                            Map<String, Object> params,
                                            JRDataSource dataSource) {
        try {
            JasperReport compilado = obtenerCompiladoCacheado(tipo.archivoJrxml);
            JasperPrint  impreso   = JasperFillManager.fillReport(
                    compilado, Map.copyOf(params), dataSource);

            File archivo = construirRutaDesktop(tipo.nombreBase);
            JasperExportManager.exportReportToPdfFile(impreso, archivo.getAbsolutePath());

            abrirArchivo(archivo);
            return Optional.of(archivo);

        } catch (JRException | IOException e) {
            log.error("Error generando reporte [{}]: {}", tipo.archivoJrxml, e.getMessage());
            return Optional.empty();
        }
    }

    /** Compila el .jrxml la primera vez; en adelante lo recupera del caché */
    private JasperReport obtenerCompiladoCacheado(String jrxmlFileName) throws JRException {
        return reporteCache.computeIfAbsent(jrxmlFileName, nombre -> {
            try (InputStream is = getClass().getResourceAsStream("/reports/" + nombre)) {
                return JasperCompileManager.compileReport(is);
            } catch (JRException | IOException e) {
                throw new RuntimeException("No se pudo compilar la plantilla: " + nombre, e);
            }
        });
    }

    /** Construye la ruta en el Desktop del usuario con timestamp en el nombre */
    private File construirRutaDesktop(String nombreBase) {
        String timestamp = LocalDateTime.now().format(
                DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String nombre = nombreBase + "_" + timestamp + ".pdf";
        return new File(System.getProperty("user.home"), "Desktop/" + nombre);
    }

    /** Abre el archivo PDF con el visor del SO */
    private void abrirArchivo(File archivo) throws IOException {
        if (Desktop.isDesktopSupported() && archivo.exists()) {
            Desktop.getDesktop().open(archivo);
        }
    }
}
```

### 3. Controlador Spring — `ReporteController.java`

```java
@Component
public class ReporteController {

    private final ReporteService reporteService;
    private final SesionUsuario  sesionUsuario;

    public ReporteController(ReporteService reporteService, SesionUsuario sesionUsuario) {
        this.reporteService = reporteService;
        this.sesionUsuario  = sesionUsuario;
    }

    public Optional<File> generarPrestamosActivos()   { return reporteService.generarPrestamosActivos(); }
    public Optional<File> generarHistorialLector(String dni) { return reporteService.generarHistorialLector(dni); }
    public Optional<File> generarInventarioLibros()   { return reporteService.generarInventarioLibros(); }
    public Optional<File> generarLectores()           { return reporteService.generarLectores(); }

    /** Solo disponible para ADMINISTRADOR */
    public Optional<File> generarUsuariosSistema() {
        if (sesionUsuario.getUsuarioActual().getRol() != Rol.ADMINISTRADOR) {
            throw new SecurityException("Acceso denegado: solo el Administrador puede generar este reporte.");
        }
        return reporteService.generarUsuariosSistema();
    }
}
```

### 4. Controlador FXML — `ReportePanelFxController.java`

```java
public class ReportePanelFxController implements Initializable {

    @Autowired private ReporteController reporteController;
    @Autowired private SesionUsuario     sesionUsuario;

    @FXML private Button btnPrestamosActivos;
    @FXML private Button btnHistorialLector;
    @FXML private Button btnInventarioLibros;
    @FXML private Button btnLectores;
    @FXML private Button btnUsuariosSistema;   // visible solo para Admin
    @FXML private TextField txtDniHistorial;
    @FXML private Label lblEstado;
    @FXML private ProgressIndicator progreso;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        // Ocultar botón de Usuarios para el Prestamista
        boolean esAdmin = sesionUsuario.getUsuarioActual().getRol() == Rol.ADMINISTRADOR;
        btnUsuariosSistema.setVisible(esAdmin);
        btnUsuariosSistema.setManaged(esAdmin);
    }

    @FXML
    private void onGenerarPrestamosActivos(ActionEvent e) {
        generarReporte("Préstamos Activos",
                () -> reporteController.generarPrestamosActivos());
    }

    @FXML
    private void onGenerarHistorialLector(ActionEvent e) {
        String dni = txtDniHistorial.getText().trim();
        if (dni.isBlank()) {
            lblEstado.setText("Ingrese un DNI para el historial del lector.");
            return;
        }
        generarReporte("Historial del Lector",
                () -> reporteController.generarHistorialLector(dni));
    }

    @FXML private void onGenerarInventario(ActionEvent e)  { generarReporte("Inventario", () -> reporteController.generarInventarioLibros()); }
    @FXML private void onGenerarLectores(ActionEvent e)    { generarReporte("Lectores",   () -> reporteController.generarLectores()); }
    @FXML private void onGenerarUsuarios(ActionEvent e)    { generarReporte("Usuarios",   () -> reporteController.generarUsuariosSistema()); }

    /**
     * Ejecuta la generación del reporte en un hilo background (Task<Optional<File>>)
     * para no bloquear el hilo de JavaFX durante la exportación PDF.
     */
    private void generarReporte(String nombre, java.util.function.Supplier<Optional<File>> generador) {
        progreso.setVisible(true);
        lblEstado.setText("Generando " + nombre + "...");
        setButtonsDisabled(true);

        Task<Optional<File>> tarea = new Task<>() {
            @Override
            protected Optional<File> call() {
                return generador.get();
            }
        };

        tarea.setOnSucceeded(event -> Platform.runLater(() -> {
            progreso.setVisible(false);
            setButtonsDisabled(false);
            tarea.getValue().ifPresentOrElse(
                    file -> lblEstado.setText("✓ " + nombre + " generado: " + file.getName()),
                    ()   -> lblEstado.setText("✗ Error al generar " + nombre + ". Ver logs.")
            );
        }));

        tarea.setOnFailed(event -> Platform.runLater(() -> {
            progreso.setVisible(false);
            setButtonsDisabled(false);
            lblEstado.setText("✗ Error inesperado. Ver logs.");
        }));

        new Thread(tarea, "reporte-" + nombre).start();
    }

    private void setButtonsDisabled(boolean disabled) {
        btnPrestamosActivos.setDisable(disabled);
        btnHistorialLector.setDisable(disabled);
        btnInventarioLibros.setDisable(disabled);
        btnLectores.setDisable(disabled);
        btnUsuariosSistema.setDisable(disabled);
    }
}
```

**Patrón clave — `Task<T>` para operaciones pesadas:**
La generación de PDF puede tardar varios segundos. Ejecutarla en `Task<T>` (hilo background) evita que la UI se congele. `Platform.runLater` actualiza los controles en el hilo de JavaFX.

### 5. Estructura de Plantillas `.jrxml`

Cada plantilla define:
```
Header:  Logo NUSEFA (si existe) + Título + Fecha de generación
Detail:  Una fila por elemento del JRBeanCollectionDataSource
Footer:  Número de página / total de páginas
```

**Campos requeridos por plantilla:**

| Plantilla | Campos del bean |
|---|---|
| `reporte_prestamos_activos` | `lector.dni`, `lector.nombre`, `libro.titulo`, `libro.isbn`, `fechaPrestamo` |
| `reporte_historial_lector` | `libro.titulo`, `estado`, `fechaPrestamo`, `fechaDevolucionReal` |
| `reporte_inventario_libros` | `titulo`, `isbn`, `autor.nombre`, `editorial.nombre`, `area`, `disponible` |
| `reporte_lectores` | `dni`, `nombre`, `apellido`, `activo`, `fechaIngreso` |
| `reporte_usuarios_sistema` | `username`, `rol.nombre`, `activo` |

---

## Patrones y Buenas Prácticas

| Patrón | Dónde | Beneficio |
|---|---|---|
| Caché de `JasperReport` con `ConcurrentHashMap` | `reporteCache` | Las plantillas se compilan una sola vez; concurrent-safe |
| `computeIfAbsent` | `obtenerCompiladoCacheado` | Thread-safe, sin synchronized manual |
| `Task<T>` de JavaFX | `generarReporte()` en FXML controller | UI no se congela durante la exportación |
| `Supplier<Optional<File>>` como parámetro | `generarReporte(nombre, generador)` | Reduce 5 métodos FXML a uno; OCP — nuevos reportes sin tocar la lógica de generación |
| `Map.copyOf(params)` | `exportarReporte()` | El mapa de parámetros es inmutable durante el fill de JasperReports |
| `Optional<File>` retornado | `exportarReporte()` y todos los callers | El caller sabe si el PDF se generó sin try-catch en la capa UI |
| Validación de rol en `ReporteController` | `generarUsuariosSistema()` | Defensa en profundidad — seguridad no solo en la UI |

---

## Deudas Técnicas Relevantes

### DT-10 — Jaspersoft Studio requerido

Las plantillas `.jrxml` deben diseñarse con **Jaspersoft Studio** (gratuito). Sin esta herramienta, los reportes no tienen diseño visual.

**Pasos previos a esta fase:**
1. Descargar e instalar Jaspersoft Studio Community Edition
2. Crear un proyecto en Studio conectado a `bd_biblioteca`
3. Diseñar las 5 plantillas y exportarlas como `.jrxml`
4. Copiar los `.jrxml` a `src/main/resources/reports/`

**Alternativa mínima sin Studio:** Crear plantillas `.jrxml` manualmente en XML con diseño básico (sin diseño visual). Es más laborioso pero funcional.

---

## Criterios de Verificación

```
[ ] Botón "Préstamos Activos" genera PDF en ~/Desktop con datos reales de BD
[ ] PDF se abre automáticamente con el visor del sistema
[ ] Nombre del PDF incluye timestamp (ej. Préstamos_Activos_20260721_143022.pdf)
[ ] Botón "Historial Lector" sin DNI → mensaje de validación, no genera PDF
[ ] Botón "Historial Lector" con DNI inexistente → Optional vacío, mensaje de error
[ ] Botón "Usuarios del Sistema" NO aparece para el Prestamista
[ ] Botón "Usuarios del Sistema" SÍ aparece para el Administrador
[ ] UI no se bloquea durante la generación (ProgressIndicator visible)
[ ] Segunda generación del mismo reporte es más rápida (plantilla ya compilada en caché)
[ ] Fallo en JasperReports → mensaje de error en UI, no lanza excepción no controlada
```

**Verificación de archivos:**
```powershell
# Verificar que los jrxml existen en el JAR
jar tf target/biblioteca-app.jar | Select-String "reports/"

# Verificar PDF generado en Desktop
Get-ChildItem "$env:USERPROFILE\Desktop" -Filter "*.pdf" | Sort-Object LastWriteTime -Descending | Select-Object -First 5
```
