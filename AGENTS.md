# RedDonantes

Aplicación de escritorio para gestionar un banco de sangre en una simulación académica de Programación de Aplicaciones de Escritorio (UAM). Equipo: Erving Miranda, Víctor Alcocer, André Guido y Moisés Valle.

Pila: Java 21, JavaFX con FXML, Maven Wrapper, JPA/Hibernate con DAO sobre PostgreSQL en Supabase, REST con `HttpClient` y Jackson, y JasperReports. Los datos son ficticios y las reglas de aptitud, compatibilidad y caducidad son simuladas.

## Organización

Paquete raíz `ni.edu.uam.reddonantes`:

- `controller`: controladores JavaFX. Manejan la vista y delegan.
- `ui`: componentes JavaFX reutilizables entre módulos, como `CeldaEtiqueta`. Solo presentación y estilos; las reglas que deciden estados, aptitud o vencimientos quedan en cada módulo.
- `model`: entidades JPA.
- `dao`: acceso a datos con JPA.
- `service`: reglas y operaciones que coordinan varios DAO o una transacción.
- `integration`: clientes de servicios externos.

Recursos en `src/main/resources/ni/edu/uam/reddonantes/` (FXML, `css/`, `img/`, `reportes/`). Scripts en `sql/` y documentación en `docs/`. No se añade una capa si una clase sencilla basta.

`Launcher` es el punto de entrada de la aplicación completa y lanza solo la pantalla inicial. Una pantalla puede tener su propia clase `Application` para ejecutarla y probarla por separado desde IntelliJ IDEA (cada una inicia su propio proceso JavaFX), y esas clases forman parte del proyecto. La navegación entre ventanas nunca vuelve a llamar a `Application.launch()`.

## Código

- Nombres descriptivos en español. Identificadores técnicos sin tildes ni ñ (`CampaniaDAO`, `guardarCampania`, `campanias-view.fxml`, `cmbDepartamento`). Los textos visibles conservan la ortografía normal.
- Código claro para un estudiante de PAE. Comentarios breves y en español solo cuando explican una regla de negocio, un supuesto o el límite de una transacción. Nada de comentarios en getters, setters ni código evidente. JavaDoc solo cuando aclara un contrato o un comportamiento no evidente, no de forma rutinaria.
- FXML limpio, sin comentarios y editable en Scene Builder. Tamaños y márgenes en el FXML; el CSS aporta colores, fuentes y estados.
- Consultas parametrizadas. Las escrituras que deben ir juntas comparten una transacción con `rollback()` si algo falla.
- Validar las entradas y mostrar mensajes comprensibles. Un error de base de datos o de red se avisa en el módulo sin cerrar la aplicación. Las operaciones lentas (BD, HTTP, PDF) van fuera del hilo de JavaFX.
- No añadir dependencias sin una razón concreta, y anotarla en el PR.

## Configuración y datos

- La conexión a Supabase usa variables de entorno (`BD_URL`, `BD_USER`, `BD_PASSWORD`), configuradas en las run configurations de IntelliJ. Las credenciales no van en el repositorio ni incrustadas en el futuro instalador de Windows. Solo se versionan ejemplos sin valores.
- El esquema lo definen los scripts SQL versionados; Hibernate solo lo valida (`validate`) y nunca crea ni actualiza tablas.
- Asignar unidades a una solicitud es una sola operación atómica: valida y actualiza a la vez las unidades y el saldo pendiente de la solicitud, de modo que una unidad no pueda asignarse dos veces.
- Nunca usar datos personales reales.

## Verificación

- Se desarrolla, compila y ejecuta desde IntelliJ IDEA. Las comprobaciones son proporcionales al cambio: la pantalla afectada por separado cuando corresponda y el funcionamiento integrado desde `Launcher`.
- JUnit 5 para reglas puras; comprobaciones manuales documentadas para vistas y persistencia. Si cambió un FXML, comprobar que la vista carga.
- Maven Wrapper sigue siendo la herramienta de compilación y pruebas (`.\mvnw.cmd clean verify`), útil antes de un PR o al cambiar dependencias, no en cada cambio pequeño.

## Git

- Revisar la rama y `git status` antes de operar, y la identidad (`user.name`, `user.email`) antes de cada commit.
- Trabajo en `feature/*` desde `develop` y PR hacia `develop`. Nada directo a `develop` ni a `main`.
- Cada commit lleva la identidad real del integrante responsable del cambio. Los agentes no atribuyen cambios a otra persona ni modifican la identidad Git sin autorización.
- Los agentes no hacen `git add`, commits, push, ramas, tags, PR ni merges sin autorización explícita.
