# BibliotecaContexto — Sistema Bibliotecario NUSEFA

> **Propósito de este archivo**: Contexto completo del proyecto para retomar el trabajo en cualquier sesión sin perder información. Incluye decisiones técnicas tomadas, estado de implementación, lo que falta y deudas técnicas.
>
> **Última actualización**: 2026-07-21
> **Fase completada**: Fase 1

---

## 1. Descripción del Proyecto

Sistema de gestión bibliotecaria de **producción real** para la institución **Nuestra Señora de Fátima (NUSEFA)**. Reemplaza completamente el proyecto legado `PBiblioteca` (NetBeans + Swing + JDBC manual), que está ubicado en:

```
C:\Users\LENOVO\Documents\NetBeansProjects\PBiblioteca\
```

El proyecto legado sirve como **referencia de lógica de negocio** pero no debe modificarse.

---

## 2. Ubicaciones Clave

| Concepto | Ruta |
|---|---|
| Proyecto nuevo (raíz Maven) | `D:\SistemaBibliotecario\` |
| Planes y documentación | `D:\SistemaBibliotecario\Planes\` |
| Script de BD | `D:\SistemaBibliotecario\db\schema.sql` |
| Proyecto legado (referencia) | `C:\Users\LENOVO\Documents\NetBeansProjects\PBiblioteca\` |
| Base de datos | PostgreSQL 18 local — `bd_biblioteca` |
| Script de arranque | `D:\SistemaBibliotecario\run.bat` |

---

## 3. Stack Tecnológico Definitivo

| Tecnología | Versión | Rol |
|---|---|---|
| Java | 21 LTS | Lenguaje base |
| JavaFX + FXML | 21 | Interfaz gráfica de escritorio |
| Spring Core (context, orm, jdbc) | 6.1.13 | Inyección de dependencias |
| Spring Data JPA | 3.3.4 | Repositorios (sin SQL manual) |
| Hibernate ORM | 6.5.2.Final | Implementación JPA |
| HikariCP | 5.1.0 | Pool de conexiones |
| PostgreSQL Driver | 42.7.3 | JDBC driver |
| jBCrypt | 0.4 | Hash de contraseñas (rounds=12) |
| Logback | 1.5.8 | Logging a consola + archivo |
| JasperReports | 7.0.1 | Generación de reportes PDF |
| JUnit 5 | 5.11.0 | Tests unitarios |
| Mockito | 5.12.0 | Mocking para tests |
| Maven | 3.9.9 (instalado) | Build y gestión de dependencias |

**Maven identifiers:**
- `groupId`: `com.biblioteca`
- `artifactId`: `biblioteca-app`
- `version`: `1.0.0`

---

## 4. Entorno Local

| Componente | Detalle |
|---|---|
| JDK | Oracle JDK 21.0.3 en `C:\Program Files\Java\jdk-21` |
| Maven | 3.9.9 en `C:\Software\Java\Maven\apache-maven-3.9.9` |
| PostgreSQL | Versión 18, servicio `postgresql-x64-18`, corriendo |
| psql | `C:\Program Files\PostgreSQL\18\bin\psql.exe` |
| BD | `bd_biblioteca` creada y con tablas listas |
| OS | Windows 10 x64 |

**Credenciales PostgreSQL locales (solo para desarrollo):**
- Usuario: `postgres`
- Contraseña: `123456`
- Puerto: `5432`

---

## 5. Arquitectura del Proyecto

```
BibliotecaApp (main) — extiende javafx.application.Application
        │
        ▼
AnnotationConfigApplicationContext (Spring)
        │
        ├── config/
        │   ├── AppConfig.java           @Configuration raíz (@ComponentScan)
        │   ├── PersistenceConfig.java   HikariCP + JPA + TransactionManager
        │   └── DataInitializer.java     Crea roles y usuarios iniciales en BD
        │
        ├── model/                       Entidades JPA (@Entity)
        │   ├── Usuario, Rol (enum)
        │   ├── Lector
        │   ├── Autor, Editorial, Libro (con ISBN)
        │   ├── Prestamo, EstadoPrestamo (enum)
        │   └── Auditoria
        │
        ├── repository/                  Interfaces Spring Data JPA
        │   └── (una por entidad)
        │
        ├── service/                     Lógica de negocio (@Service, @Transactional)
        │   ├── AutenticacionService
        │   ├── UsuarioAdminService
        │   ├── LectorService
        │   ├── AutorService, EditorialService, LibroService
        │   ├── PrestamoService
        │   ├── HistorialService
        │   ├── AuditoriaService
        │   ├── EstadisticaService
        │   └── ReporteService
        │
        ├── controller/                  Conectan Vista ↔ Servicio (@Component)
        │
        ├── view/                        JavaFX (@Component) + .fxml
        │   ├── LoginView + login.fxml
        │   ├── BAdministradorView + admin_shell.fxml
        │   ├── BPrestamistaView + prestamista_shell.fxml
        │   └── (paneles por funcionalidad)
        │
        ├── session/
        │   └── SesionUsuario.java       @Component singleton — estado de sesión activa
        │
        ├── util/
        │   └── PasswordHasher.java      BCrypt hashear/verificar
        │
        └── exception/
            ├── CredencialesInvalidasException
            ├── UsuarioInactivoException
            ├── LibroNoDisponibleException
            └── LectorInactivoException
```

**Flujo de dependencias (Spring inyecta todo, sin `new` manual):**
```
LoginView → LoginController → AutenticacionService → UsuarioRepository → Hibernate → PostgreSQL
                           └→ SesionUsuario (singleton)
                           └→ PrincipalViewFactory → BAdministradorView / BPrestamistaView
```

---

## 6. Roles del Sistema

| Rol | Acceso |
|---|---|
| `ADMINISTRADOR` | Libros, Autores, Editoriales, Usuarios, Lectores, Dashboard, Auditoría, Reportes |
| `PRESTAMISTA` | Préstamos, Devoluciones, Lectores, Historial por DNI, Reportes |

> **IMPORTANTE**: El **Lector** (persona física que toma libros) **NO tiene cuenta de acceso al sistema**. Es solo un registro en la tabla `lector`. El Prestamista consulta su historial buscando por DNI.

**Credenciales iniciales creadas por `DataInitializer.java` (cambiar en producción):**
- `admin` / `admin123` → ADMINISTRADOR
- `prestamista` / `prestamista123` → PRESTAMISTA

---

## 7. Esquema de Base de Datos

```sql
-- 8 tablas en orden de dependencia FK:
rol          → nombre: 'ADMINISTRADOR' | 'PRESTAMISTA'
usuario      → FK: id_rol | password_hash (BCrypt) | activo BOOLEAN
lector       → dni UNIQUE | activo BOOLEAN (persona física, NO usuario del sistema)
autor        → nombre UNIQUE
editorial    → nombre UNIQUE
libro        → isbn UNIQUE | FK: id_autor, id_editorial | disponible BOOLEAN
prestamo     → FK: id_lector, id_libro | estado: 'ACTIVO'|'DEVUELTO' |
               fecha_prestamo TIMESTAMP | fecha_devolucion_real nullable
auditoria    → todos los campos updatable=false (inmutables) | id_usuario nullable
```

**Mejoras respecto al proyecto legado:**
- `id_libro` ahora es `SERIAL` (autoincremento), antes era manual → evitaba colisiones
- `fecha_edicion` y `fecha_prestamo` ahora son `DATE`/`TIMESTAMP`, antes eran `VARCHAR`
- `paginas` ahora es `INT`, antes era `VARCHAR`
- `tipo_usuario` ahora es `Rol` enum, antes era `VARCHAR` libre con comparaciones `equalsIgnoreCase`
- Se eliminó la redundancia: `estado_libro` existía en `tbl_prestamo` Y `tbl_libro` → ahora solo `libro.disponible`
- Se agregó tabla `auditoria` (nueva)
- Se agregó campo `isbn` en `libro` (nuevo)

---

## 8. Decisiones Técnicas Clave

| Decisión | Razonamiento |
|---|---|
| **Sin SQL concatenado** — solo JPA/Hibernate con parámetros tipados | Elimina SQL Injection que existía en el 100% de las consultas del proyecto legado |
| **BCrypt rounds=12** para passwords | El proyecto legado almacenaba passwords en texto plano |
| **`SesionUsuario` @Component singleton** en vez de `public static String user` | Antipatrón de estado global mutable del proyecto legado |
| **`@Transactional` en PrestamoService** | El proyecto legado usaba 2 conexiones separadas sin transacción — si la 2ª fallaba, el libro quedaba prestado sin registro |
| **Credenciales en variables de entorno** (`DB_HOST`, `DB_USER`, etc.) | El proyecto legado tenía `root` / `""` hardcodeados en `Conexion.java` |
| **`eliminar()` = soft delete** (activo=false) | Preserva integridad referencial y trazabilidad en auditoría |
| **FXMLLoader con `setControllerFactory(ctx::getBean)`** | Permite que los controladores JavaFX sean beans Spring con inyección automática |
| **`PrincipalViewFactory` con `Map<Rol, Runnable>`** | Extensible sin if/else: agregar nuevo rol = 1 entrada en el Map |
| **JasperReports** en vez de iTextPDF | iTextPDF 5 (usado en legado) está desactualizado; JasperReports permite diseño visual con Jaspersoft Studio |
| **`DataInitializer`** crea usuarios iniciales | Genera hashes BCrypt reales en tiempo de ejecución; evita hashes placeholder en SQL |
| **`hibernate.ddl-auto=validate`** | No modifica el esquema en producción — requiere que el DBA ejecute `schema.sql` primero |

---

## 9. Estado de Implementación

### ✅ FASE 1 — Fundación del proyecto (COMPLETADA — 2026-07-21)

**Verificaciones pasadas:**
- `mvn compile` → `BUILD SUCCESS`
- Spring context arranca: 27 beans registrados
- PostgreSQL 18 conectado vía HikariCP
- 8 tablas creadas correctamente
- `DataInitializer` creó usuarios `admin` y `prestamista` con BCrypt al primer arranque
- Logs activos en consola y en `logs/biblioteca.log`

**Archivos creados:**
```
D:\SistemaBibliotecario\
├── pom.xml                                          ← Maven + todas las dependencias
├── run.bat                                          ← Script de arranque Windows
├── db/
│   ├── schema.sql                                   ← DDL PostgreSQL (8 tablas)
│   └── migrate_from_mysql.sql                       ← Stub — completar en Fase 12
└── src/main/java/com/biblioteca/
    ├── BibliotecaApp.java                           ← main() stub Fase 1
    ├── config/
    │   ├── AppConfig.java                           ← @Configuration raíz
    │   ├── PersistenceConfig.java                   ← HikariCP + JPA + TxManager
    │   └── DataInitializer.java                     ← Crea roles/usuarios iniciales
    └── util/
        └── PasswordHasher.java                      ← BCrypt hashear/verificar
src/main/resources/
    ├── application.properties                       ← Config de BD y Hibernate
    └── logback.xml                                  ← Logging consola + archivo
```

---

### ⬜ FASE 2 — Autenticación, sesión y enrutamiento por rol

**Archivos a crear:**
```
model/Rol.java                      enum: ADMINISTRADOR, PRESTAMISTA
model/Usuario.java                  @Entity tabla usuario
session/SesionUsuario.java          @Component singleton — reemplaza static String user
repository/UsuarioRepository.java   findByUsername
service/AutenticacionService.java   autenticar() con BCrypt + excepciones genéricas
exception/CredencialesInvalidasException.java
exception/UsuarioInactivoException.java
controller/LoginController.java     @Component Spring
view/LoginFxController.java         controlador FXML (NO Spring bean)
view/LoginView.java                 @Component — carga login.fxml
view/PrincipalViewFactory.java      Map<Rol,Runnable> — sin if/else
view/BAdministradorView.java        @Component stub (Fase 3 lo completa)
view/BPrestamistaView.java          @Component stub
view/fxml/login.fxml                UI dark theme
```

**Patrón clave**: `FXMLLoader.setControllerFactory(ctx::getBean)` — los controladores FXML se resuelven como beans Spring.

**BibliotecaApp.java** debe extender `javafx.application.Application`:
```java
public class BibliotecaApp extends Application {
    private static AnnotationConfigApplicationContext ctx;
    public static void main(String[] args) {
        ctx = new AnnotationConfigApplicationContext(AppConfig.class);
        launch(args);
    }
    @Override public void start(Stage primaryStage) {
        ctx.getBean(LoginView.class).mostrar();
    }
    @Override public void stop() { ctx.close(); }
}
```

**Criterios de verificación:**
- `admin/admin123` → abre BAdministradorView
- `prestamista/prestamista123` → abre BPrestamistaView
- Credencial incorrecta → mensaje genérico (no revela si el usuario existe)
- Usuario `activo=false` → mensaje "usuario inactivo"
- `SesionUsuario.getUsuarioActual()` disponible para cualquier bean

---

### ⬜ FASE 3 — Shell de ventanas por rol

**Archivos a crear:**
```
view/BAdministradorView.java        shell completo con sidebar 9+ opciones
view/BPrestamistaView.java          shell completo con sidebar 6 opciones
view/fxml/admin_shell.fxml          BorderPane: sidebar + content area
view/fxml/prestamista_shell.fxml
view/fxml/principal_panel.fxml      panel bienvenida compartido (nombre + fecha)
view/css/estilos.css                dark theme: fondo #1a1a2e, acento #16213e
```

**Sidebar Admin**: Inicio | Libros | Autores | Editoriales | Usuarios | Lectores | Dashboard | Auditoría | Reportes | Cerrar sesión

**Sidebar Prestamista**: Inicio | Préstamos | Devoluciones | Lectores | Historial Lector | Reportes | Cerrar sesión

**Mecanismo de paneles**: `BorderPane.setCenter(FXMLLoader.load(...))` — reemplaza contenido sin nueva ventana

---

### ⬜ FASE 4 — Gestión del catálogo de libros

**Entidades JPA:** `Autor`, `Editorial`, `Libro` (`@ManyToOne` a ambas)

**`LibroRepository`** — query JPQL con 5 filtros opcionales (`titulo`, `autor`, `editorial`, `area`, `isbn`), todos con `IS NULL OR LIKE` para hacerlos combinables.

**Validaciones de negocio:**
- No eliminar `Libro` si `disponible=false` (está prestado)
- No eliminar `Autor` si tiene libros asociados
- `isbn` único si se provee (nullable)

---

### ⬜ FASE 5 — Gestión de usuarios del sistema

**Restricciones críticas en `UsuarioAdminService`:**
- No desactivar al usuario de la sesión actual
- No desactivar al último `ADMINISTRADOR` activo
- `eliminar()` = soft delete (`activo=false`), nunca DELETE físico

---

### ⬜ FASE 6 — Gestión de lectores

**Validaciones:** DNI exactamente 8 dígitos numéricos; no desactivar si tiene préstamos `ACTIVO`

**Integración con Fase 8:** botón "Ver historial" pre-carga DNI en `historial_panel`

---

### ⬜ FASE 7 — Préstamos y devoluciones *(fase crítica)*

**BUG DEL PROYECTO LEGADO CORREGIDO:**
```java
// LEGADO (BUG): dos conexiones separadas, sin transacción
Connection cn = Conexion.conectar();   // conexión 1: insertar préstamo
Connection cn2 = Conexion.conectar();  // conexión 2: actualizar libro
// Si cn2 falla → préstamo registrado pero libro sigue como "disponible"

// NUEVO (correcto): @Transactional — Hibernate hace rollback automático
@Transactional
public Prestamo registrarPrestamo(...) {
    libro.setDisponible(false);      // misma transacción
    prestamoRepository.save(prestamo); // misma transacción
}
```

---

### ⬜ FASE 8 — Historial de préstamos por lector

Panel accesible desde ambas shells. Búsqueda por DNI → tarjeta resumen del lector → tabla filtrable por estado y rango de fechas.

---

### ⬜ FASE 9 — Auditoría de acciones

`Auditoria` tiene todos sus campos `@Column(updatable=false)` — inmutables por diseño.

`AuditoriaService.registrar()` se llama **DESPUÉS** de la operación exitosa en los servicios. Se inyecta con `@Lazy` en servicios que se crean antes (evitar circular dependency).

---

### ⬜ FASE 10 — Dashboard con estadísticas

`EstadisticaService` usa JPQL con `GROUP BY` + `COUNT` para top libros/lectores. `JavaFX BarChart` para gráfico de préstamos por mes.

---

### ⬜ FASE 11 — Reportes con JasperReports

5 plantillas `.jrxml` en `src/main/resources/reports/`. Los PDF se guardan en `~/Desktop/` y se abren automáticamente con `Desktop.getDesktop().open()`.

El rol Prestamista **no** ve la opción "Usuarios del Sistema".

---

### ⬜ FASE 12 — Pruebas, empaquetado y despliegue

- Tests con `@ExtendWith(MockitoExtension.class)` — **sin** Spring context (más rápido)
- `HashMigrator.java` en `src/tools/` — re-hashea passwords en texto plano de MySQL
- Fat JAR con `maven-shade-plugin`

---

## 10. Deudas Técnicas

> Estas son decisiones tomadas intencionalmente por simplicidad o tiempo, que deben resolverse antes de entregar a producción o en una iteración futura.

### 🔴 Alta prioridad (antes de ir a producción)

| # | Deuda | Descripción | Impacto |
|---|---|---|---|
| DT-01 | **Contraseña en `application.properties`** | `db.password=123456` está en texto claro en el archivo de configuración. En desarrollo es aceptable, pero en producción debe venir de variable de entorno (`DB_PASSWORD`) o vault. | Seguridad |
| DT-02 | **Contraseñas por defecto sin expiración** | `admin/admin123` y `prestamista/prestamista123` se crean en `DataInitializer` y no tienen mecanismo para forzar cambio en el primer login. | Seguridad |
| DT-03 | **`run.bat` con contraseña en texto claro** | `set DB_PASSWORD=123456` visible en el script de arranque. | Seguridad |
| DT-04 | **`migrate_from_mysql.sql` incompleto** | El script de migración de datos del sistema legado (MySQL → PostgreSQL) está pendiente. Sin él, los datos actuales de la biblioteca no se pueden importar. | Datos |
| DT-05 | **Sin validación de token/sesión** | No hay timeout de sesión. Si la app queda abierta sin uso, la sesión permanece activa indefinidamente. | Seguridad |

### 🟡 Media prioridad (mejoras importantes)

| # | Deuda | Descripción | Impacto |
|---|---|---|---|
| DT-06 | **`hibernate.ddl-auto=validate`** requiere schema manual | En cada instalación nueva hay que ejecutar `schema.sql` manualmente. Considerar Flyway para migraciones versionadas (`V1__inicial.sql`, etc.). | Operaciones |
| DT-07 | **Imágenes de fondo no incluidas** | El proyecto legado usa imágenes en `src/images/` (wallpaper, portadas, logos). El nuevo proyecto no tiene imágenes aún; las vistas quedarán sin fondos hasta que se agreguen a `src/main/resources/images/`. | UX |
| DT-08 | **Sin control de multas por atraso** | Fue explícitamente excluido del plan. Si la institución lo requiere en el futuro, se necesita un nuevo campo `multa_por_dia` (decimal) y un servicio `MultaService` que calcule `(fecha_actual - fecha_devolucion_estimada) * tarifa`. | Negocio |
| DT-09 | **`AuditoriaService` inyectado con `@Lazy`** | Para evitar dependencias circulares, `AuditoriaService` se inyecta con `@Lazy` en servicios que se crean primero. Esto puede ocultar errores de configuración. Evaluar si refactorizar usando eventos de Spring (`ApplicationEventPublisher`) es más limpio. | Arquitectura |
| DT-10 | **Hardcoded `Jaspersoft Studio`** para diseño de reportes | Las plantillas `.jrxml` deben diseñarse con **Jaspersoft Studio** (herramienta externa gratuita). Hasta Fase 11, los reportes no tendrán diseño visual. Instalar antes de abordar Fase 11. | Herramientas |

### 🟢 Baja prioridad (calidad y mantenibilidad)

| # | Deuda | Descripción |
|---|---|---|
| DT-11 | **Sin Flyway / Liquibase** | Las migraciones de esquema son manuales. Si hay cambios de BD en el futuro, es difícil mantener consistencia. Agregar Flyway en una iteración futura. |
| DT-12 | **Logs sin correlación de sesión** | Los logs no incluyen el username del usuario activo en cada línea. Con MDC (`MDC.put("user", sesion.getUsername())`) se podría filtrar logs por usuario. |
| DT-13 | **`EstadisticaService` sin caché** | Si hay muchos registros, las queries de estadísticas (GROUP BY, COUNT) pueden ser lentas. Considerar `@Cacheable` de Spring Cache con caché en memoria (Caffeine). |
| DT-14 | **Tests de integración ausentes** | Solo se planean tests unitarios (con Mockito). Tests de integración con BD real (`@DataJpaTest` con H2 en memoria) aumentarían la confianza en los repositorios. |
| DT-15 | **Sin empaquetado nativo** | El `run.bat` requiere que JDK esté instalado en la PC destino. `jpackage` (Java 17+) puede crear un instalador `.exe` con JRE embebido, sin requisito de JDK instalado. Considerar para la distribución final. |
| DT-16 | **`DataInitializer` corre en cada arranque** | Aunque solo actúa si los datos no existen (verificación con `COUNT`), hacer una query extra en cada arranque no es ideal. Evaluar usar `@ConditionalOnProperty` o una flag de BD. |

---

## 11. Comandos Útiles

```powershell
# Ir al directorio del proyecto
cd D:\SistemaBibliotecario

# Compilar
mvn compile

# Ejecutar (Fase 1 — sin JavaFX)
mvn exec:java "-Dexec.mainClass=com.biblioteca.BibliotecaApp"

# Ejecutar con JavaFX (Fase 2+)
mvn javafx:run

# Empaquetar (fat JAR)
mvn clean package

# Tests
mvn test

# Crear BD desde cero
$env:PGPASSWORD = "123456"
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -c "DROP DATABASE IF EXISTS bd_biblioteca;"
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -c "CREATE DATABASE bd_biblioteca ENCODING='UTF8';"
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -d bd_biblioteca -f "D:\SistemaBibliotecario\db\schema.sql"

# Consultar usuarios en BD
$env:PGPASSWORD = "123456"
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -d bd_biblioteca -c "SELECT u.username, r.nombre AS rol, u.activo FROM usuario u JOIN rol r ON u.id_rol = r.id_rol;"
```

---

## 12. Referencia: Proyecto Legado vs Proyecto Nuevo

| Aspecto | PBiblioteca (legado) | SistemaBibliotecario (nuevo) |
|---|---|---|
| Lenguaje | Java (sin versión explícita) | Java 21 LTS |
| UI | Swing + NetBeans GUI Builder (`.form`) | JavaFX 21 + FXML |
| BD | MySQL + XAMPP | PostgreSQL 18 |
| ORM | JDBC manual (SQL concatenado) | Hibernate 6 + Spring Data JPA |
| Seguridad SQL | ❌ SQL Injection en todas las consultas | ✅ Parámetros tipados JPA |
| Passwords | ❌ Texto plano | ✅ BCrypt rounds=12 |
| Credenciales BD | ❌ Hardcodeadas (`root`, `""`) | ✅ Variables de entorno |
| Transacciones | ❌ 2 conexiones separadas sin TX | ✅ `@Transactional` atómico |
| Build | Ant (`build.xml` NetBeans) | Maven 3.9.9 |
| Roles | 2: Administrador, Prestamista | 2: ADMINISTRADOR, PRESTAMISTA |
| Estado sesión | ❌ `public static String user` | ✅ `SesionUsuario` @Component |
| Reportes PDF | iTextPDF 5 (legado) | JasperReports 7 |
| Tests | ❌ Ninguno | ✅ JUnit 5 + Mockito |

---

## 13. Funcionalidades del Sistema (scope completo)

### Módulo Admin (ADMINISTRADOR)
- ✅ Login con BCrypt
- ⬜ Gestión de libros: CRUD + ISBN + búsqueda avanzada (título/autor/editorial/área/ISBN)
- ⬜ Gestión de autores: CRUD
- ⬜ Gestión de editoriales: CRUD
- ⬜ Gestión de usuarios del sistema: crear/editar/activar/desactivar/cambiar password
- ⬜ Gestión de lectores: CRUD + búsqueda por DNI
- ⬜ Ver historial de préstamos por lector (por DNI)
- ⬜ Dashboard: métricas + gráfico préstamos/mes + top 5 libros/lectores
- ⬜ Auditoría: log inmutable de todas las acciones críticas
- ⬜ Reportes PDF: préstamos, libros, lectores, usuarios

### Módulo Prestamista (PRESTAMISTA)
- ✅ Login con BCrypt
- ⬜ Registrar préstamo (validación disponibilidad + lector activo, transacción atómica)
- ⬜ Registrar devolución (transacción atómica)
- ⬜ Gestión de lectores: CRUD + búsqueda por DNI
- ⬜ Ver historial de préstamos por lector (por DNI)
- ⬜ Reportes PDF: préstamos activos, historial lector, inventario libros, lectores

### Fuera del scope (decisión explícita)
- ❌ Control de multas por atraso (ver DT-08)
- ❌ Login de lectores como usuarios del sistema
- ❌ Notificaciones de vencimiento
- ❌ Reservas de libros

---

*Para retomar la implementación: la siguiente tarea es la **Fase 2 — Autenticación**. Ver sección 9 de este archivo para los archivos a crear y los criterios de verificación.*
