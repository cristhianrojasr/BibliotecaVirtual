# Fase 12 — Pruebas, Empaquetado y Despliegue

## Objetivo

Cubrir las reglas de negocio críticas con tests unitarios (JUnit 5 + Mockito), empaquetar la aplicación como fat JAR ejecutable, completar el script de migración de datos desde el sistema legado (MySQL → PostgreSQL), y documentar el proceso de instalación en producción.

## Estado

`⬜ Pendiente` — Requiere todas las fases anteriores completadas.

## Dependencias

Todas las fases anteriores (1–11). Esta fase es la **última** antes del despliegue en producción.

---

## Principios Aplicados

### SOLID en Tests

| Principio | Aplicación |
|---|---|
| **SRP** | Cada clase de test prueba un único servicio. Un test verifica un único comportamiento |
| **OCP** | Tests parametrizados (`@ParameterizedTest`) permiten agregar nuevos casos sin modificar el test existente |
| **DIP** | Los tests nunca instancian implementaciones concretas; usan mocks (`@Mock`) como dependencias |

### Programación Funcional en Tests

- **`assertThat(...).satisfies(lambda)`** de AssertJ — aserciones declarativas y componibles
- **`Optional` testing explícito**: `assertThat(result).isPresent()` / `assertThat(result).isEmpty()`
- **Streams en tests parametrizados**: `@MethodSource` con `Stream<Arguments>` para datos de test
- **`Function<T,R>` en builders de mocks**: reducir repetición con métodos de fábrica funcionales

### Escalabilidad y Calidad

- Tests sin contexto Spring (`@ExtendWith(MockitoExtension.class)`) — más rápidos, sin BD
- Cobertura enfocada en **servicios y reglas de negocio**, no en repositorios (los provee Spring Data)
- Un test de integración mínimo por servicio crítico usando `@DataJpaTest` con H2 (DT-14)

---

## Archivos a Crear

```
src/test/java/com/biblioteca/service/
├── AutenticacionServiceTest.java
├── PrestamoServiceTest.java
├── LectorServiceTest.java
└── LibroServiceTest.java

src/main/java/com/biblioteca/tools/
└── HashMigrator.java          ← herramienta de migración de passwords

db/
└── migrate_from_mysql.sql     ← completar script de migración de datos
```

---

## Detalle de Implementación

### 1. `AutenticacionServiceTest.java`

```java
@ExtendWith(MockitoExtension.class)
class AutenticacionServiceTest {

    @Mock private UsuarioRepository    usuarioRepository;
    @Mock private SesionUsuario        sesionUsuario;
    @Mock private AuditoriaService     auditoriaService;

    @InjectMocks private AutenticacionService autenticacionService;

    private Usuario usuarioActivo;

    @BeforeEach
    void setUp() {
        usuarioActivo = new Usuario();
        usuarioActivo.setUsername("admin");
        usuarioActivo.setPasswordHash(BCrypt.hashpw("admin123", BCrypt.gensalt(12)));
        usuarioActivo.setActivo(true);
        usuarioActivo.setRol(Rol.ADMINISTRADOR);
    }

    @Test
    @DisplayName("Login exitoso retorna el usuario y registra auditoría")
    void autenticar_credencialesCorrectas_retornaUsuario() {
        // Arrange
        given(usuarioRepository.findByUsername("admin"))
                .willReturn(Optional.of(usuarioActivo));

        // Act
        Usuario resultado = autenticacionService.autenticar("admin", "admin123");

        // Assert
        assertThat(resultado).isNotNull();
        assertThat(resultado.getUsername()).isEqualTo("admin");
        verify(sesionUsuario).iniciarSesion(usuarioActivo);
        verify(auditoriaService).registrar(eq(AccionAuditoria.LOGIN_EXITOSO), anyString());
    }

    @Test
    @DisplayName("Password incorrecta lanza CredencialesInvalidasException")
    void autenticar_passwordIncorrecta_lanzaExcepcion() {
        given(usuarioRepository.findByUsername("admin"))
                .willReturn(Optional.of(usuarioActivo));

        assertThatThrownBy(() -> autenticacionService.autenticar("admin", "wrong"))
                .isInstanceOf(CredencialesInvalidasException.class);

        // Verifica que NO se abre sesión
        verify(sesionUsuario, never()).iniciarSesion(any());
        // Verifica auditoría de fallo
        verify(auditoriaService).registrar(eq(AccionAuditoria.LOGIN_FALLIDO), anyString());
    }

    @Test
    @DisplayName("Username inexistente lanza misma excepción genérica (no revela info)")
    void autenticar_usernameInexistente_lanzaMismaExcepcion() {
        given(usuarioRepository.findByUsername("fantasma"))
                .willReturn(Optional.empty());

        // MISMO tipo de excepción que password incorrecta — no revela si el usuario existe
        assertThatThrownBy(() -> autenticacionService.autenticar("fantasma", "cualquier"))
                .isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    @DisplayName("Usuario inactivo lanza UsuarioInactivoException")
    void autenticar_usuarioInactivo_lanzaExcepcion() {
        usuarioActivo.setActivo(false);
        given(usuarioRepository.findByUsername("admin"))
                .willReturn(Optional.of(usuarioActivo));

        assertThatThrownBy(() -> autenticacionService.autenticar("admin", "admin123"))
                .isInstanceOf(UsuarioInactivoException.class);
    }
}
```

### 2. `PrestamoServiceTest.java`

```java
@ExtendWith(MockitoExtension.class)
class PrestamoServiceTest {

    @Mock private PrestamoRepository prestamoRepository;
    @Mock private LibroRepository    libroRepository;
    @Mock private LectorRepository   lectorRepository;
    @Mock private AuditoriaService   auditoriaService;

    @InjectMocks private PrestamoService prestamoService;

    private Libro    libroDisponible;
    private Lector   lectorActivo;

    @BeforeEach
    void setUp() {
        libroDisponible = new Libro();
        libroDisponible.setIdLibro(1);
        libroDisponible.setTitulo("El Quijote");
        libroDisponible.setIsbn("978-84-376-0494-7");
        libroDisponible.setDisponible(true);

        lectorActivo = new Lector();
        lectorActivo.setIdLector(1);
        lectorActivo.setDni("12345678");
        lectorActivo.setActivo(true);
    }

    @Test
    @DisplayName("Registrar préstamo — libro queda no disponible en misma transacción")
    void registrarPrestamo_libroDisponibleLectorActivo_exitoso() {
        given(libroRepository.findById(1)).willReturn(Optional.of(libroDisponible));
        given(lectorRepository.findById(1)).willReturn(Optional.of(lectorActivo));
        given(prestamoRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        Prestamo resultado = prestamoService.registrarPrestamo(1, 1);

        // Verificar que el libro cambió su estado en la MISMA operación
        assertThat(libroDisponible.isDisponible()).isFalse();
        assertThat(resultado.getEstado()).isEqualTo(EstadoPrestamo.ACTIVO);
        assertThat(resultado.getFechaPrestamo()).isNotNull();
        verify(libroRepository).save(libroDisponible);
        verify(prestamoRepository).save(any(Prestamo.class));
    }

    @Test
    @DisplayName("Registrar préstamo con libro no disponible lanza LibroNoDisponibleException")
    void registrarPrestamo_libroNoDisponible_lanzaExcepcion() {
        libroDisponible.setDisponible(false);
        given(libroRepository.findById(1)).willReturn(Optional.of(libroDisponible));
        given(lectorRepository.findById(1)).willReturn(Optional.of(lectorActivo));

        assertThatThrownBy(() -> prestamoService.registrarPrestamo(1, 1))
                .isInstanceOf(LibroNoDisponibleException.class);

        // Verificar que NO se guarda el préstamo ni se modifica el libro
        verify(prestamoRepository, never()).save(any());
        verify(libroRepository, never()).save(any());
    }

    @Test
    @DisplayName("Registrar préstamo con lector inactivo lanza LectorInactivoException")
    void registrarPrestamo_lectorInactivo_lanzaExcepcion() {
        lectorActivo.setActivo(false);
        given(libroRepository.findById(1)).willReturn(Optional.of(libroDisponible));
        given(lectorRepository.findById(1)).willReturn(Optional.of(lectorActivo));

        assertThatThrownBy(() -> prestamoService.registrarPrestamo(1, 1))
                .isInstanceOf(LectorInactivoException.class);

        verify(prestamoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Registrar devolución — libro queda disponible")
    void registrarDevolucion_prestamoActivo_exitoso() {
        libroDisponible.setDisponible(false);
        Prestamo prestamoActivo = new Prestamo();
        prestamoActivo.setLibro(libroDisponible);
        prestamoActivo.setLector(lectorActivo);
        prestamoActivo.setEstado(EstadoPrestamo.ACTIVO);

        given(libroRepository.findById(1)).willReturn(Optional.of(libroDisponible));
        given(prestamoRepository.findByLibro_IdLibroAndEstado(1, EstadoPrestamo.ACTIVO))
                .willReturn(Optional.of(prestamoActivo));
        given(prestamoRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        Prestamo resultado = prestamoService.registrarDevolucion(1);

        assertThat(libroDisponible.isDisponible()).isTrue();
        assertThat(resultado.getEstado()).isEqualTo(EstadoPrestamo.DEVUELTO);
        assertThat(resultado.getFechaDevolucionReal()).isNotNull();
    }
}
```

### 3. `LectorServiceTest.java`

```java
@ExtendWith(MockitoExtension.class)
class LectorServiceTest {

    @Mock private LectorRepository   lectorRepository;
    @Mock private PrestamoRepository prestamoRepository;
    @Mock private AuditoriaService   auditoriaService;

    @InjectMocks private LectorService lectorService;

    @Test
    @DisplayName("Registrar lector con DNI duplicado lanza excepción")
    void registrarLector_dniDuplicado_lanzaExcepcion() {
        given(lectorRepository.existsByDni("12345678")).willReturn(true);

        assertThatThrownBy(() -> lectorService.registrar(lectorConDni("12345678")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DNI");
    }

    @Test
    @DisplayName("Desactivar lector con préstamos activos lanza excepción")
    void desactivarLector_conPrestamosActivos_lanzaExcepcion() {
        Lector lector = lectorConDni("12345678");
        given(lectorRepository.findById(1)).willReturn(Optional.of(lector));
        given(prestamoRepository.countByLector_IdLectorAndEstado(1, EstadoPrestamo.ACTIVO))
                .willReturn(2L);

        assertThatThrownBy(() -> lectorService.desactivar(1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("préstamos activos");
    }

    @Test
    @DisplayName("DNI con menos de 8 dígitos lanza excepción de validación")
    void registrarLector_dniInvalido_lanzaExcepcion() {
        assertThatThrownBy(() -> lectorService.registrar(lectorConDni("1234")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("8 dígitos");
    }

    // Fábrica privada — funcional: inmutable, sin efectos secundarios
    private Lector lectorConDni(String dni) {
        Lector l = new Lector();
        l.setIdLector(1);
        l.setDni(dni);
        l.setNombre("Test");
        l.setApellido("Lector");
        l.setActivo(true);
        return l;
    }
}
```

### 4. `LibroServiceTest.java`

```java
@ExtendWith(MockitoExtension.class)
class LibroServiceTest {

    @Mock private LibroRepository    libroRepository;
    @Mock private AutorRepository    autorRepository;
    @Mock private EditorialRepository editorialRepository;
    @Mock private AuditoriaService   auditoriaService;

    @InjectMocks private LibroService libroService;

    @Test
    @DisplayName("No eliminar libro que está prestado (disponible=false)")
    void eliminarLibro_libroPrestado_lanzaExcepcion() {
        Libro libro = new Libro();
        libro.setIdLibro(1);
        libro.setTitulo("Quijote");
        libro.setDisponible(false);
        given(libroRepository.findById(1)).willReturn(Optional.of(libro));

        assertThatThrownBy(() -> libroService.eliminar(1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prestado");

        verify(libroRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Búsqueda avanzada con 5 filtros delega a repositorio con parámetros correctos")
    void buscarAvanzado_conFiltros_delegaAlRepositorio() {
        String titulo     = "Quijote";
        String autorNombre = "Cervantes";
        String editorial  = null;
        String area       = null;
        String isbn       = null;

        libroService.buscarAvanzado(titulo, autorNombre, editorial, area, isbn);

        verify(libroRepository).buscarConFiltros(titulo, autorNombre, editorial, area, isbn);
    }

    @Test
    @DisplayName("ISBN duplicado al guardar lanza excepción")
    void guardarLibro_isbnDuplicado_lanzaExcepcion() {
        Libro libro = new Libro();
        libro.setIsbn("978-0-00-000000-0");
        given(libroRepository.existsByIsbn("978-0-00-000000-0")).willReturn(true);

        assertThatThrownBy(() -> libroService.guardar(libro))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ISBN");
    }
}
```

### 5. Empaquetado — `pom.xml` (sección a agregar)

```xml
<!-- Fat JAR con maven-shade-plugin — incluye todas las dependencias -->
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-shade-plugin</artifactId>
    <version>3.5.3</version>
    <executions>
        <execution>
            <phase>package</phase>
            <goals><goal>shade</goal></goals>
            <configuration>
                <createDependencyReducedPom>false</createDependencyReducedPom>
                <transformers>
                    <transformer implementation="org.apache.maven.plugins.shade.resource.ManifestResourceTransformer">
                        <mainClass>com.biblioteca.BibliotecaApp</mainClass>
                    </transformer>
                    <!-- Merge archivos META-INF/spring.* de Spring -->
                    <transformer implementation="org.apache.maven.plugins.shade.resource.AppendingTransformer">
                        <resource>META-INF/spring.handlers</resource>
                    </transformer>
                    <transformer implementation="org.apache.maven.plugins.shade.resource.AppendingTransformer">
                        <resource>META-INF/spring.schemas</resource>
                    </transformer>
                </transformers>
                <filters>
                    <filter>
                        <artifact>*:*</artifact>
                        <excludes>
                            <exclude>META-INF/*.SF</exclude>
                            <exclude>META-INF/*.DSA</exclude>
                            <exclude>META-INF/*.RSA</exclude>
                        </excludes>
                    </filter>
                </filters>
            </configuration>
        </execution>
    </executions>
</plugin>
```

**Comando de empaquetado:**
```powershell
mvn clean package -DskipTests
# Genera: target/biblioteca-app-1.0.0.jar
```

### 6. `run.bat` — Actualización para producción

```batch
@echo off
REM DT-03: DB_PASSWORD en texto claro — aceptable para dev, cambiar en producción
set DB_HOST=localhost
set DB_PORT=5432
set DB_NAME=bd_biblioteca
set DB_USER=postgres
set DB_PASSWORD=123456

REM Arrancar JavaFX como módulo
java --module-path "lib\javafx-sdk\lib" ^
     --add-modules javafx.controls,javafx.fxml ^
     -Ddb.host=%DB_HOST% ^
     -Ddb.port=%DB_PORT% ^
     -Ddb.name=%DB_NAME% ^
     -Ddb.username=%DB_USER% ^
     -Ddb.password=%DB_PASSWORD% ^
     -jar target\biblioteca-app-1.0.0.jar

pause
```

> **DT-03**: `DB_PASSWORD` en texto claro en `run.bat` es una deuda técnica de alta prioridad. En producción, usar variable de entorno del sistema operativo o un vault de secretos.

### 7. `HashMigrator.java` — Migración de Passwords

```java
/**
 * Herramienta de uso único para re-hashear passwords en texto plano del sistema legado.
 * Ejecutar con: mvn exec:java -Dexec.mainClass=com.biblioteca.tools.HashMigrator
 *
 * PRECONDICIÓN: La BD nueva debe estar poblada con los usuarios del sistema legado
 *               mediante migrate_from_mysql.sql (sin password_hash, o con placeholder).
 */
public class HashMigrator {

    public static void main(String[] args) {
        try (AnnotationConfigApplicationContext ctx =
                new AnnotationConfigApplicationContext(AppConfig.class)) {

            UsuarioRepository repo = ctx.getBean(UsuarioRepository.class);

            // Passwords temporales del sistema legado (texto plano)
            Map<String, String> passwordsPlanas = Map.of(
                    "admin",       "admin123",
                    "prestamista", "prestamista123"
                    // Agregar más usuarios del legado aquí
            );

            passwordsPlanas.forEach((username, passwordPlana) ->
                    repo.findByUsername(username).ifPresent(usuario -> {
                        String hash = BCrypt.hashpw(passwordPlana, BCrypt.gensalt(12));
                        usuario.setPasswordHash(hash);
                        repo.save(usuario);
                        System.out.println("✓ Hash actualizado para: " + username);
                    })
            );

            System.out.println("Migración de passwords completada.");
        }
    }
}
```

### 8. `migrate_from_mysql.sql` — Script de Migración de Datos

```sql
-- ============================================================
-- MIGRACIÓN DE DATOS: MySQL (PBiblioteca) → PostgreSQL (SistemaBibliotecario)
-- Ejecutar en: psql -U postgres -d bd_biblioteca -f migrate_from_mysql.sql
-- PRECONDICIÓN: schema.sql ya ejecutado en bd_biblioteca
-- ============================================================

-- 1. ROLES (si no existen ya por DataInitializer)
INSERT INTO rol (nombre) VALUES ('ADMINISTRADOR') ON CONFLICT DO NOTHING;
INSERT INTO rol (nombre) VALUES ('PRESTAMISTA')   ON CONFLICT DO NOTHING;

-- 2. AUTORES (desde tbl_autores del legado)
-- Ajustar el nombre de columna según el esquema MySQL real
INSERT INTO autor (nombre)
SELECT DISTINCT nombre_autor
FROM dblink('dbname=biblioteca_mysql host=localhost user=root password=',
            'SELECT nombre_autor FROM tbl_autores')
AS legado(nombre_autor VARCHAR(100))
ON CONFLICT (nombre) DO NOTHING;

-- Alternativa si dblink no está disponible: exportar como CSV en MySQL y cargar aquí
-- \COPY autor(nombre) FROM '/ruta/autores.csv' WITH CSV HEADER;

-- 3. EDITORIALES
-- \COPY editorial(nombre) FROM '/ruta/editoriales.csv' WITH CSV HEADER;

-- 4. LIBROS
-- Mapear columnas del legado a columnas nuevas
-- Nota: isbn puede ser NULL si el legado no tenía este campo
-- \COPY libro(titulo, isbn, area, paginas, anio, disponible, id_autor, id_editorial)
--   FROM '/ruta/libros.csv' WITH CSV HEADER;

-- 5. LECTORES
-- El legado usa dni como clave — verificar unicidad antes de insertar
-- \COPY lector(dni, nombre, apellido, activo, fecha_ingreso)
--   FROM '/ruta/lectores.csv' WITH CSV HEADER;

-- 6. HISTORIAL DE PRÉSTAMOS (si se decide migrar)
-- Verificar que id_lector e id_libro existen en las tablas nuevas
-- El estado 'DEVUELTO' aplica a todos los préstamos históricos
-- \COPY prestamo(id_lector, id_libro, fecha_prestamo, fecha_devolucion_real, estado)
--   FROM '/ruta/prestamos_historicos.csv' WITH CSV HEADER;

-- 7. VERIFICACIÓN POST-MIGRACIÓN
SELECT 'autores'     AS tabla, COUNT(*) AS registros FROM autor
UNION ALL
SELECT 'editoriales', COUNT(*) FROM editorial
UNION ALL
SELECT 'libros',      COUNT(*) FROM libro
UNION ALL
SELECT 'lectores',    COUNT(*) FROM lector
UNION ALL
SELECT 'prestamos',   COUNT(*) FROM prestamo;
```

> **DT-04**: Este script es una estructura guía. Los nombres de columnas exactos del sistema legado deben verificarse contra el esquema MySQL real en `C:\Users\LENOVO\Documents\NetBeansProjects\PBiblioteca\`. El método `dblink` requiere la extensión `dblink` de PostgreSQL; la alternativa CSV es más robusta.

---

## Patrones y Buenas Prácticas

| Patrón | Dónde | Beneficio |
|---|---|---|
| `@ExtendWith(MockitoExtension.class)` | Todos los tests | Sin Spring context — tests 10-100x más rápidos |
| `@InjectMocks` | Servicio bajo prueba | Mockito crea la instancia inyectando los `@Mock` |
| `@BeforeEach` con builder de objetos | `setUp()` | Estado reutilizable; cada test parte de un estado conocido |
| `verify(..., never())` | Tests negativos | Confirma que operaciones peligrosas (save, delete) NO se ejecutaron |
| Métodos de fábrica privados | `lectorConDni()` | Evita duplicación de código de setup, funcional y puro |
| `@DisplayName` descriptivo | Todos los tests | Nombres de tests legibles como especificación de comportamiento |
| `assertThatThrownBy` de AssertJ | Tests de excepciones | Más expresivo que `@Test(expected=...)`, permite verificar el mensaje |
| `Stream<Arguments>` en `@MethodSource` | Tests parametrizados | OCP — nuevos casos sin modificar el cuerpo del test |

---

## Deudas Técnicas Relevantes

### DT-03 — `run.bat` con contraseña en texto claro

```batch
REM ACTUAL (inseguro en producción):
set DB_PASSWORD=123456

REM SOLUCIÓN: usar variable de entorno del sistema operativo
REM Configurar en: Panel de control → Sistema → Variables de entorno
REM set DB_PASSWORD=%BD_BIBLIOTECA_PASSWORD%
```

### DT-04 — `migrate_from_mysql.sql` incompleto

Verificar el esquema real del legado en:
```
C:\Users\LENOVO\Documents\NetBeansProjects\PBiblioteca\
```
Exportar datos con: `mysqldump --no-create-info -u root bd_biblioteca > datos_legado.sql`

### DT-14 — Solo tests unitarios; sin tests de integración

Los tests actuales usan Mockito — no ejecutan queries reales. Para aumentar confianza en repositorios, agregar en iteración futura:
```xml
<!-- pom.xml — scope test -->
<dependency>
    <groupId>com.h2database</groupId>
    <artifactId>h2</artifactId>
    <scope>test</scope>
</dependency>
```
```java
@DataJpaTest
class PrestamoRepositoryTest { ... }  // Ejecuta queries reales contra H2 en memoria
```

### DT-15 — Sin instalador nativo (jpackage)

El `run.bat` requiere JDK instalado. Para distribución sin JDK:
```powershell
jpackage --input target/ `
         --name "Sistema Biblioteca NUSEFA" `
         --main-jar biblioteca-app-1.0.0.jar `
         --main-class com.biblioteca.BibliotecaApp `
         --type exe `
         --win-menu `
         --win-shortcut
```

### DT-16 — `DataInitializer` corre query en cada arranque

```java
// Optimización: verificar con existsByUsername antes de insertar
@PostConstruct
public void inicializar() {
    if (!usuarioRepository.existsByUsername("admin")) {
        crearUsuarioAdmin();
    }
    if (!usuarioRepository.existsByUsername("prestamista")) {
        crearUsuarioPrestamista();
    }
}
```

---

## Criterios de Verificación

```
[ ] mvn test → todos los tests pasan (BUILD SUCCESS)
[ ] AutenticacionServiceTest: 4 tests OK
[ ] PrestamoServiceTest: 4 tests OK
[ ] LectorServiceTest: 3 tests OK
[ ] LibroServiceTest: 3 tests OK
[ ] mvn clean package -DskipTests → genera target/biblioteca-app-1.0.0.jar
[ ] java -jar target/biblioteca-app-1.0.0.jar → aplicación arranca correctamente
[ ] run.bat → aplicación arranca con variables de entorno configuradas
[ ] HashMigrator ejecuta sin errores con passwords del legado
[ ] migrate_from_mysql.sql verificación final: conteos coherentes en todas las tablas
```

**Comandos de validación:**
```powershell
# Ejecutar todos los tests
mvn test

# Ver informe de tests
Start-Process "target\surefire-reports\index.html"

# Empaquetar
mvn clean package -DskipTests

# Verificar tamaño del JAR (debe ser ~100-200 MB con todas las dependencias)
Get-Item target\biblioteca-app-1.0.0.jar | Select-Object Name, @{N='SizeMB';E={[Math]::Round($_.Length/1MB,2)}}

# Arrancar desde JAR
java --module-path "C:\Program Files\Java\javafx-sdk-21\lib" `
     --add-modules javafx.controls,javafx.fxml `
     -jar target\biblioteca-app-1.0.0.jar
```
