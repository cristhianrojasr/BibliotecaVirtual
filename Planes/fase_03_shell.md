# Fase 3 — Shell de Ventanas por Rol

> **Estado**: ⬜ Pendiente  
> **Depende de**: Fase 2 (autenticación completa)  
> **Objetivo**: Ventanas contenedoras (shells) con sidebar de navegación para cada rol. El contenido central cambia dinámicamente al hacer clic en cada opción del sidebar, sin abrir nuevas ventanas.

---

## 1. Archivos a Crear

```
src/main/java/com/biblioteca/
├── view/
│   ├── BAdministradorView.java         @Component — shell completo Admin (reemplaza stub Fase 2)
│   ├── BPrestamistaView.java           @Component — shell completo Prestamista (reemplaza stub Fase 2)
│   └── NavigationManager.java          @Component — gestiona cambio de paneles en el BorderPane

src/main/resources/
├── fxml/
│   ├── admin_shell.fxml                BorderPane: sidebar izquierdo + área de contenido
│   ├── prestamista_shell.fxml          BorderPane: sidebar izquierdo + área de contenido
│   └── principal_panel.fxml            Panel de bienvenida compartido (inicio)
└── css/
    └── estilos.css                     Dark theme global del sistema
```

---

## 2. Principios SOLID Aplicados

### SRP — Single Responsibility Principle
- `BAdministradorView` y `BPrestamistaView`: **solo** construyen y muestran el shell con su sidebar. No gestionan la lógica de cada panel.
- `NavigationManager`: **solo** cambia el panel central del `BorderPane`. No sabe qué rol está activo ni qué contiene cada panel.

### OCP — Open/Closed Principle
- El menú de navegación se define como `List<MenuItem>` inmutable por rol. Agregar una nueva opción al sidebar requiere **solo agregar una entrada a la lista**, sin modificar la lógica de renderización del sidebar.
- `NavigationManager` acepta cualquier `Node` como panel — no necesita modificación cuando se agregan nuevas vistas.

### DIP — Dependency Inversion Principle
- Las vistas shell inyectan `NavigationManager` (componente Spring) y `SesionUsuario` — no acceden directamente a los paneles concretos.

### LSP — Liskov Substitution Principle
- Ambas vistas shell (`BAdministradorView`, `BPrestamistaView`) comparten el mismo contrato `mostrar()` — podrían implementar una interfaz `ShellView` si el proyecto crece.

---

## 3. Detalle de Implementación

### 3.1 `NavigationManager.java`

```java
@Component
public class NavigationManager {

    private BorderPane contenedor;   // se registra al mostrar cada shell

    /** Las vistas shell llaman este método una vez al mostrarse */
    public void registrarContenedor(BorderPane contenedor) {
        this.contenedor = Objects.requireNonNull(contenedor, "contenedor no puede ser null");
    }

    /**
     * Cambia el panel central. El Supplier<Node> permite carga perezosa (lazy):
     * el panel FXML solo se carga cuando el usuario hace clic, no al arrancar.
     */
    public void navegarA(Supplier<Node> panelSupplier) {
        Objects.requireNonNull(contenedor, "Debe registrarse un contenedor primero");
        try {
            Node panel = panelSupplier.get();
            contenedor.setCenter(panel);
        } catch (Exception e) {
            mostrarError("No se pudo cargar el panel: " + e.getMessage());
        }
    }

    private void mostrarError(String mensaje) {
        Label error = new Label(mensaje);
        error.setStyle("-fx-text-fill: #e74c3c; -fx-font-size: 14px;");
        contenedor.setCenter(error);
    }
}
```

### 3.2 Modelo interno — `MenuItem` record

```java
// Record inmutable — representa una entrada del sidebar
// Definirlo como inner record o clase en el mismo paquete view
public record MenuItem(String etiqueta, String iconoCss, Runnable accion) {}
```

### 3.3 `BAdministradorView.java`

```java
@Component
public class BAdministradorView {

    private final ApplicationContext ctx;
    private final NavigationManager nav;
    private final SesionUsuario sesion;
    private Stage stage;

    public BAdministradorView(ApplicationContext ctx,
                               NavigationManager nav,
                               SesionUsuario sesion) {
        this.ctx = ctx;
        this.nav = nav;
        this.sesion = sesion;
    }

    public void mostrar() {
        try {
            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/fxml/admin_shell.fxml"));
            loader.setControllerFactory(ctx::getBean);
            Parent root = loader.load();

            stage = new Stage();
            stage.setScene(new Scene(root, 1280, 780));
            stage.setTitle("Sistema Bibliotecario NUSEFA — Administrador");
            stage.setMinWidth(900);
            stage.setMinHeight(600);
            stage.show();

            // Registrar el contenedor para NavigationManager
            BorderPane shell = (BorderPane) root;
            nav.registrarContenedor(shell);

            // Mostrar panel de bienvenida al abrir
            nav.navegarA(this::cargarPanelInicio);

        } catch (IOException e) {
            throw new RuntimeException("No se pudo cargar admin_shell.fxml", e);
        }
    }

    /**
     * Construye la lista de opciones del sidebar.
     * Cada MenuItem tiene etiqueta, CSS de ícono y la acción a ejecutar.
     * OCP: agregar opción = agregar entrada aquí, sin cambiar la lógica de renderización.
     */
    public List<MenuItem> getMenuItems() {
        return List.of(
            new MenuItem("Inicio",        "icon-home",      () -> nav.navegarA(this::cargarPanelInicio)),
            new MenuItem("Libros",        "icon-book",      () -> nav.navegarA(this::cargarPanelLibros)),
            new MenuItem("Autores",       "icon-author",    () -> nav.navegarA(this::cargarPanelAutores)),
            new MenuItem("Editoriales",   "icon-editorial", () -> nav.navegarA(this::cargarPanelEditoriales)),
            new MenuItem("Usuarios",      "icon-users",     () -> nav.navegarA(this::cargarPanelUsuarios)),
            new MenuItem("Lectores",      "icon-reader",    () -> nav.navegarA(this::cargarPanelLectores)),
            new MenuItem("Dashboard",     "icon-dashboard", () -> nav.navegarA(this::cargarPanelDashboard)),
            new MenuItem("Auditoría",     "icon-audit",     () -> nav.navegarA(this::cargarPanelAuditoria)),
            new MenuItem("Reportes",      "icon-report",    () -> nav.navegarA(this::cargarPanelReportes)),
            new MenuItem("Cerrar sesión", "icon-logout",    this::cerrarSesion)
        );
    }

    private Node cargarPanelInicio()        { return cargarFxml("/fxml/principal_panel.fxml"); }
    private Node cargarPanelLibros()        { return cargarFxml("/fxml/libro_panel.fxml"); }      // Fase 4
    private Node cargarPanelAutores()       { return cargarFxml("/fxml/autor_panel.fxml"); }      // Fase 4
    private Node cargarPanelEditoriales()   { return cargarFxml("/fxml/editorial_panel.fxml"); }  // Fase 4
    private Node cargarPanelUsuarios()      { return cargarFxml("/fxml/usuario_admin_panel.fxml"); } // Fase 5
    private Node cargarPanelLectores()      { return cargarFxml("/fxml/lector_panel.fxml"); }     // Fase 6
    private Node cargarPanelDashboard()     { return cargarFxml("/fxml/dashboard_panel.fxml"); }  // Fase 10
    private Node cargarPanelAuditoria()     { return cargarFxml("/fxml/auditoria_panel.fxml"); }  // Fase 9
    private Node cargarPanelReportes()      { return cargarFxml("/fxml/reportes_panel.fxml"); }   // Fase 11

    private void cerrarSesion() {
        sesion.cerrarSesion();
        if (stage != null) stage.close();
        ctx.getBean(LoginView.class).mostrar();
    }

    private Node cargarFxml(String ruta) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(ruta));
            loader.setControllerFactory(ctx::getBean);
            return loader.load();
        } catch (IOException e) {
            throw new RuntimeException("Error cargando: " + ruta, e);
        }
    }
}
```

### 3.4 `BPrestamistaView.java`

Estructura idéntica a `BAdministradorView`, con el siguiente sidebar reducido:

```java
public List<MenuItem> getMenuItems() {
    return List.of(
        new MenuItem("Inicio",           "icon-home",     () -> nav.navegarA(this::cargarPanelInicio)),
        new MenuItem("Préstamos",        "icon-lend",     () -> nav.navegarA(this::cargarPanelPrestamos)),
        new MenuItem("Devoluciones",     "icon-return",   () -> nav.navegarA(this::cargarPanelDevoluciones)),
        new MenuItem("Lectores",         "icon-reader",   () -> nav.navegarA(this::cargarPanelLectores)),
        new MenuItem("Historial Lector", "icon-history",  () -> nav.navegarA(this::cargarPanelHistorial)),
        new MenuItem("Reportes",         "icon-report",   () -> nav.navegarA(this::cargarPanelReportes)),
        new MenuItem("Cerrar sesión",    "icon-logout",   this::cerrarSesion)
    );
}
```

> **Nota**: El Prestamista NO ve Usuarios, Dashboard ni Auditoría — estas opciones no existen en su sidebar.

### 3.5 FXML — `admin_shell.fxml` (estructura)

```xml
<?xml version="1.0" encoding="UTF-8"?>
<BorderPane xmlns:fx="http://javafx.com/fxml"
            fx:controller="com.biblioteca.view.BAdministradorView"
            stylesheets="@../css/estilos.css">
    
    <!-- Sidebar izquierdo -->
    <left>
        <VBox styleClass="sidebar" prefWidth="220">
            <!-- Logo / título -->
            <Label text="NUSEFA" styleClass="sidebar-title"/>
            <!-- Ítem de usuario activo -->
            <Label fx:id="lblUsuarioActivo" styleClass="sidebar-user"/>
            <!-- Separador -->
            <Separator/>
            <!-- Botones de navegación — generados programáticamente desde getMenuItems() -->
            <VBox fx:id="menuContainer" styleClass="menu-container" VBox.vgrow="ALWAYS"/>
        </VBox>
    </left>
    
    <!-- Área de contenido central — NavigationManager.navegarA() cambia este nodo -->
    <center>
        <StackPane fx:id="contentArea" styleClass="content-area"/>
    </center>
    
</BorderPane>
```

### 3.6 `principal_panel.fxml` — Panel de bienvenida

```xml
<VBox styleClass="welcome-panel" alignment="CENTER" spacing="20">
    <Label fx:id="lblBienvenida" styleClass="welcome-title"/>
    <Label fx:id="lblFecha"      styleClass="welcome-date"/>
    <Label fx:id="lblRol"        styleClass="welcome-role"/>
</VBox>
```

El controlador FXML rellena estos labels con:
```java
lblBienvenida.setText("Bienvenido, " + sesion.getUsernameActual());
lblFecha.setText(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM 'de' yyyy", new Locale("es","PE"))));
lblRol.setText("Rol: " + sesion.getUsuarioActual().map(u -> u.getTipoUsuario().name()).orElse("—"));
```

### 3.7 `css/estilos.css` — Dark Theme

```css
/* =============================================
   PALETA DARK THEME — Sistema Bibliotecario
   ============================================= */

/* Colores base */
/* Fondo principal:  #1a1a2e  (azul marino oscuro) */
/* Fondo sidebar:    #16213e  (azul más oscuro) */
/* Acento:           #0f3460  (azul eléctrico) */
/* Acento hover:     #533483  (violeta) */
/* Texto principal:  #e0e0e0  (gris claro) */
/* Texto secundario: #a0a0b0  (gris medio) */
/* Error:            #e74c3c  (rojo) */
/* Éxito:            #2ecc71  (verde) */

.root {
    -fx-background-color: #1a1a2e;
    -fx-font-family: "Segoe UI", sans-serif;
    -fx-font-size: 13px;
}

.sidebar {
    -fx-background-color: #16213e;
    -fx-padding: 20 0 20 0;
}

.sidebar-title {
    -fx-text-fill: #e0e0e0;
    -fx-font-size: 20px;
    -fx-font-weight: bold;
    -fx-padding: 0 20 10 20;
}

.sidebar-user {
    -fx-text-fill: #a0a0b0;
    -fx-font-size: 11px;
    -fx-padding: 0 20 10 20;
}

.menu-button {
    -fx-background-color: transparent;
    -fx-text-fill: #e0e0e0;
    -fx-font-size: 13px;
    -fx-alignment: CENTER_LEFT;
    -fx-padding: 12 20 12 20;
    -fx-pref-width: 220px;
    -fx-cursor: hand;
}

.menu-button:hover {
    -fx-background-color: #0f3460;
}

.menu-button.active {
    -fx-background-color: #533483;
}

.content-area {
    -fx-background-color: #1a1a2e;
    -fx-padding: 30;
}

/* Tablas */
.table-view {
    -fx-background-color: #16213e;
    -fx-border-color: #0f3460;
}

.table-view .column-header {
    -fx-background-color: #0f3460;
    -fx-text-fill: #e0e0e0;
}

.table-row-cell:odd  { -fx-background-color: #1a1a2e; }
.table-row-cell:even { -fx-background-color: #16213e; }
.table-row-cell:selected { -fx-background-color: #533483; }

/* Inputs */
.text-field, .password-field, .combo-box {
    -fx-background-color: #16213e;
    -fx-border-color: #0f3460;
    -fx-border-radius: 4;
    -fx-background-radius: 4;
    -fx-text-fill: #e0e0e0;
    -fx-prompt-text-fill: #a0a0b0;
    -fx-padding: 8 12;
}

.text-field:focused, .password-field:focused {
    -fx-border-color: #533483;
}

/* Botones */
.button-primary {
    -fx-background-color: #0f3460;
    -fx-text-fill: white;
    -fx-border-radius: 4;
    -fx-background-radius: 4;
    -fx-padding: 9 18;
    -fx-cursor: hand;
    -fx-font-weight: bold;
}

.button-primary:hover   { -fx-background-color: #533483; }
.button-danger          { -fx-background-color: #c0392b; }
.button-danger:hover    { -fx-background-color: #e74c3c; }

/* Labels error / éxito */
.label-error   { -fx-text-fill: #e74c3c; -fx-font-size: 12px; }
.label-success { -fx-text-fill: #2ecc71; -fx-font-size: 12px; }

/* Panel de bienvenida */
.welcome-panel  { -fx-padding: 60; }
.welcome-title  { -fx-text-fill: #e0e0e0; -fx-font-size: 26px; -fx-font-weight: bold; }
.welcome-date   { -fx-text-fill: #a0a0b0; -fx-font-size: 14px; }
.welcome-role   { -fx-text-fill: #533483; -fx-font-size: 13px; -fx-font-style: italic; }
```

---

## 4. Patrones Funcionales (Java 21)

| Patrón | Dónde se aplica |
|---|---|
| `Record` inmutable | `MenuItem` — datos del menú no deben mutar |
| `List.of()` inmutable | `getMenuItems()` — la lista de opciones no cambia en runtime |
| `Supplier<Node>` | `NavigationManager.navegarA()` — carga perezosa de paneles FXML |
| Method reference | `() -> nav.navegarA(this::cargarPanelLibros)` — no lambdas verbosas |
| `Objects.requireNonNull` | `NavigationManager` — falla rápido con mensaje descriptivo |
| `map().orElse()` | `lblRol` en panel de bienvenida — encadenamiento Optional |

---

## 5. Escalabilidad y Mantenibilidad

- **Nuevo panel en el futuro**: agregar un método `cargarPanelX()` en la vista shell y una entrada en `getMenuItems()`. `NavigationManager` no cambia.
- **Carga perezosa**: los paneles FXML se cargan solo cuando el usuario navega a ellos (`Supplier<Node>`), reduciendo el tiempo de arranque.
- **Sidebar generado programáticamente**: el FXML define el `VBox` contenedor; los botones se generan iterando `getMenuItems()` en el inicializador — no hay botones hardcodeados en el FXML.
- **Indicador de panel activo**: el botón activo recibe la clase CSS `.active` — se gestiona en el controlador del shell quitando la clase del botón anterior.

---

## 6. Deudas Técnicas Relevantes

| ID | Deuda | Acción en esta fase |
|---|---|---|
| **DT-07** | Imágenes de fondo no incluidas | El CSS usa colores sólidos en esta fase. Cuando se agreguen imágenes a `resources/images/`, solo se cambia el CSS, sin modificar Java. |

---

## 7. Criterios de Verificación

```
✅ Login admin         → se abre ventana 1280×780 con sidebar de 10 opciones
✅ Login prestamista   → se abre ventana con sidebar de 7 opciones (sin Usuarios, Dashboard, Auditoría)
✅ Clic en "Libros"    → panel central cambia (placeholder si Fase 4 no está completa)
✅ Clic en "Inicio"    → panel de bienvenida con nombre del usuario y fecha actual
✅ Clic en "Cerrar sesión" → ventana shell se cierra + login reaparece
✅ SesionUsuario       → se limpia correctamente al cerrar sesión
✅ Ventana redimensionable → contenido se adapta (min 900×600)
✅ Dark theme          → aplicado a todos los componentes visibles
✅ mvn javafx:run      → BUILD SUCCESS, UI visible sin errores en consola
```
