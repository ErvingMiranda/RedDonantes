# Entrega D · Integraciones REST de Campañas

Entrega D en `feature/integraciones-rest-campanias`, creada desde `origin/develop` después del merge de C2 (PR #5, `644cdfe`), con PR hacia `develop`. Responsable: Erving Miranda. Conecta la ficha de Campañas con dos servicios públicos:

- **Open-Meteo**: busca localidades de Nicaragua y completa el lugar, el departamento y las coordenadas.
- **Nager.Date**: avisa si el intervalo de la campaña coincide con un feriado.

Los dos son ayudas. Sin Internet, el operador escribe el lugar a mano y guarda igual. Un feriado solo avisa y nunca impide guardar.

No hay tablas ni DAO nuevos, y el FXML no cambia. Las coordenadas usan la columna y la regla de C2 (`ck_campania_coordenadas`, V004). Después de la revisión, `d00f5d5` protegió las ediciones simultáneas con la migración `V005__ediciones_y_nombre_hospital.sql`: columna `version` en `campania` y `hospital` (`@Version` en `Campania` y `Hospital`), triggers que la incrementan también en las ediciones hechas por SQL y el índice único `uq_hospital_nombre_normalizado` sobre `lower(trim(nombre))`. Por eso cambian también `CampaniaService`, `HospitalService` y `HospitalDAO`. V005 se aplicó en Supabase el 30 nov 2026 (`docs/PRUEBAS.md`, DE-V005).

**Estado:** implementada, verificada e integrada con E (1 dic 2026: 156/156 en Windows y 141/141 con las IT contra una base desechable; guardar, reabrir y el conflicto entre dos ventanas desde la aplicación, en DE-MANUAL; ver `docs/PRUEBAS.md`). Verificación original de D: pruebas sin Internet 132/132. Contra una base desechable: 155/155. Recorrido real desde `Launcher` con las APIs públicas: 17/17, y sin acceso a ellas: 3/3. Ver [Qué se verificó y qué no](#qué-se-verificó-y-qué-no).

## Archivos

| Archivo | Qué hace |
|---|---|
| `integration/ClienteLocalidades.java` | Cliente de Open-Meteo. `buscar(texto)` devuelve hasta 10 localidades. `mismoDepartamento(admin1, nombre)` decide si el `admin1` del servicio es un departamento del catálogo. |
| `integration/ClienteFeriados.java` | Cliente de Nager.Date v3. `feriadosEntre(inicio, fin)` consulta cada año del intervalo, con caché en memoria por año. Concentra la dependencia de la versión 3. |
| `integration/ConsultaJson.java` | GET con plazos, comprobación del estado HTTP y lectura del JSON. Lo comparten los dos clientes. Cualquier falla sale como `ServicioExternoException`. |
| `integration/Localidad.java`, `integration/Feriado.java` | Records con lo que devuelve cada cliente. |
| `integration/ServicioExternoException.java` | Falla de un servicio externo, con un mensaje listo para el operador. |
| `controller/CampaniasController.java` | `buscarLocalidad()` y `revisarFeriados()` usan los clientes en segundo plano con `TareaSegundoPlano`. El `record Localidad` del controlador pasa a `integration`. |
| `pom.xml`, `module-info.java` | `jackson-databind` 2.22.4 y `requires java.net.http` / `com.fasterxml.jackson.databind`. Ver [Dependencias](#dependencias). |
| `test/.../integration/ClienteLocalidadesTest.java`, `ClienteFeriadosTest.java`, `ServidorHttpFalso.java` | 35 pruebas de los clientes contra un servidor HTTP local (`ServerSocket` en `127.0.0.1`), sin Internet. |
| `test/.../controller/CampaniasRestControllerTest.java` | 26 pruebas de la vista con clientes falsos cuyas respuestas da cada prueba. |
| `test/.../controller/CampaniasControllerTest.java` | Las 9 pruebas de C2 sin cambios en lo que comprueban. Solo pasan clientes falsos que responden vacío al momento, para no salir a Internet. |
| `docs/evidencias/D-*` | Salidas exactas de las pruebas y del recorrido, y capturas de la aplicación. |

## Cómo funciona

```
Ficha de Campañas ─► TareaSegundoPlano (Task) ─► ClienteLocalidades / ClienteFeriados ─► ConsultaJson ─► HTTPS
        ▲                                                                                       │
        └────────── resultado o ServicioExternoException en el hilo de JavaFX ◄─────────────────┘
```

### Open-Meteo · búsqueda de localidades

| | |
|---|---|
| Endpoint | `GET https://geocoding-api.open-meteo.com/v1/search` (documentación: <https://open-meteo.com/en/docs/geocoding-api>) |
| Parámetros | `name` (el texto, sin espacios sobrantes, codificado en UTF-8 con `%20` para los espacios), `count=10`, `language=es`, `format=json`, `countryCode=NI` |
| Campos usados | `results[].name`, `latitude`, `longitude`, `admin1` (departamento), `admin2` (municipio, opcional), `country_code` |
| Sin coincidencias | Open-Meteo responde 200 sin el campo `results`: la vista muestra «No se encontraron localidades con ese nombre.» |
| Resultados descartados | Sin nombre, de otro país o con coordenadas ausentes, no numéricas o fuera de rango. No se pueden elegir sin dejar una ubicación dudosa. |

1. «Buscar» o Enter en el campo. Un texto vacío no consulta y lo explica. Uno de más de 100 caracteres tampoco consulta.
2. Mientras se consulta, se ven el indicador junto al campo y «Buscar» deshabilitado. El resto de la ventana sigue respondiendo.
3. Los resultados se muestran en `lstLocalidades` y **ninguno se elige solo**. Cada fila dice nombre, municipio y departamento sin prefijos («La Leonesa · San Ramón, Matagalpa»). La ayuda emergente añade las coordenadas, para distinguir dos lugares con el mismo nombre en el mismo departamento.
4. Al elegir una localidad, el lugar, el departamento y las coordenadas se llenan juntos, sustituyen a los anteriores y la ficha sale de la edición manual.

**Correspondencia con el catálogo.** `mismoDepartamento` compara sin mayúsculas, tildes ni signos y quita el prefijo administrativo («Departamento de», «Región Autónoma de la / del»). Para las regiones autónomas reconoce además sus nombres anteriores a 2014 y sus siglas: «Atlántico Norte/Sur», RAAN, RACCN, RAAS y RACCS. Con eso, «Departamento de León» corresponde a León y «Región Autónoma del Atlántico Sur» a Costa Caribe Sur. Cualquier otro nombre no corresponde a ninguno: el departamento queda vacío y **habilitado** para que el operador lo elija. No se adivina por parecido: «León Viejo», «Costa Caribe» o «Zelaya» no se asignan.

**Coordenadas.**

| Situación | Latitud y longitud |
|---|---|
| Se elige una localidad | Las de esa localidad, redondeadas a 6 decimales (`numeric(9,6)`), como `BigDecimal` y siempre juntas |
| Se elige otra localidad | Las de la nueva |
| Se marca «Escribir el lugar y el departamento a mano» | Ninguna: ya no corresponden al lugar escrito |
| Se abre una campaña guardada | Las que tenga, o ninguna. La casilla manual empieza desmarcada y los campos de lugar bloqueados, como en C2. |
| Falla una búsqueda y la ficha no tenía localidad | Se activa la edición manual, sin coordenadas, para poder guardar |
| Falla una búsqueda y la ficha ya tenía una localidad elegida | Se conservan la localidad y sus coordenadas, y solo se avisa |

### Nager.Date · feriados de Nicaragua

| | |
|---|---|
| Endpoint | `GET https://date.nager.at/api/v3/PublicHolidays/{año}/NI` |
| Campos usados | `date` (`LocalDate`), `localName` (o `name` si faltara, sin traducirlo), `global`, `counties`, `types` |
| Caché | En memoria, por año y solo de respuestas válidas. Dura la sesión: el cliente lo comparten todas las aperturas de la vista. Un año que falló se vuelve a consultar. |
| Límite | Un intervalo que abarca más de 3 años naturales no se consulta. Se avisa «No se revisaron los feriados…». Guardar no tiene ese límite. |

1. Al cambiar el inicio o el fin, con las dos fechas y el fin igual o posterior al inicio, se consulta cada año del intervalo y se buscan feriados **incluidos los extremos**. Con fechas incompletas o invertidas no se consulta: lo señala la validación al guardar.
2. Un feriado: «⚠ El 08/12/2026 es feriado: Día de la Purísima Concepción.». Varios: «⚠ Hay 2 feriados en las fechas elegidas: 25/12/2026, Navidad; 01/01/2027, Año Nuevo.», con los tres primeros y «y N más».
3. Sin coincidencias se retira el aviso. Si falla la consulta: «No fue posible verificar los feriados. ‹motivo›». **Una falla nunca se convierte en una lista vacía.**
4. Un feriado con `global: false` se presenta como regional, con los códigos de `counties` (por ejemplo, «(feriado regional: NI-AN)»). No se relaciona con el departamento de la campaña porque no hay una correspondencia verificada entre esos códigos y el catálogo. Hoy todos los feriados de Nicaragua en Nager.Date son nacionales.
5. Solo se avisa de los de tipo `Public`. Nager.Date también lista días de tipo `Authorities` (Día de la Fuerza Aérea, Día del Ejército) y `Observance` (Día de la Resistencia Indígena, Fin de Año), que no son de descanso general.

**Situación de la versión 3.** La v3 sigue respondiendo (cabecera `api-supported-versions: 3.0`, comprobado el 30 nov 2026). Su documentación Swagger ya la lista como «Community - API V3 (deprecated)», junto a una V4. Según el encargo de esta entrega, su fin de soporte es el 31 de enero de 2027 y la v4 tiene otro contrato, sin `localName` en la respuesta gratuita. El asistente no encontró esos dos datos en la documentación pública y no los verificó. Se mantuvo la v3 para conservar `localName`, y la dependencia queda solo en `ClienteFeriados`.

**Pendiente técnico:** migrar antes de febrero de 2027, acordando primero qué nombre se muestra si v4 no da `localName`. Sin traducciones inventadas.

### Concurrencia

Se usa el mismo patrón que `ultimaConsulta` en C2. Cada búsqueda (`ultimaBusquedaLocalidad`) y cada revisión de feriados (`ultimaRevisionFeriados`) recibe un número, y solo la más reciente toca la ficha. La respuesta de una anterior se descarta, sea éxito o error.

Una búsqueda pendiente deja de valer al buscar otra vez, al cambiar el texto buscado, al abrir otra campaña o al empezar una nueva. Una revisión pendiente deja de valer al cambiar cualquiera de las dos fechas o la ficha. Al llenar la ficha, los dos `DatePicker` cambian uno por uno; `llenandoFicha` evita consultas con fechas mezcladas de dos campañas, y se revisa una sola vez al final.

Las consultas no usan el contador de tareas ni `pgrCarga` de la base de datos: cada una tiene su indicador en la ficha. No se cancelan las peticiones descartadas porque terminan solas por el plazo de respuesta.

### Errores

| Situación | Mensaje (localidades / feriados) |
|---|---|
| Sin red, conexión rechazada o respuesta cortada | «No se pudo completar la consulta al servicio de … Revise la conexión a Internet.» |
| Conexión de más de 5 s o respuesta de más de 10 s | «El servicio de … tardó demasiado en responder.» |
| HTTP 429 | «El servicio de … recibió demasiadas consultas. Espere unos minutos e intente de nuevo.» |
| Otro estado distinto de 200 (400, 404, 500…) | «El servicio de … respondió con un error (HTTP n).» |
| JSON mal formado, de otra forma o con texto sobrante | «El servicio de … devolvió una respuesta que no se pudo leer.» |
| Interrupción del hilo | «Se canceló la consulta al servicio de …» (se conserva la marca de interrupción) |
| Cualquier otra excepción | Se registra con `System.Logger` y se muestra un mensaje genérico. |

Los clientes solo usan HTTPS y no siguen redirecciones. Las pruebas apuntan a `http://127.0.0.1` con un constructor del paquete.

## Decisiones

1. **Dos clientes pequeños y un ayudante común.** `ConsultaJson` reúne lo que harían igual los dos clientes (plazos, estados y JSON). No hay interfaces, fábricas ni inyección de dependencias. El controlador recibe los clientes por constructor solo para las pruebas, como ya recibía el servicio.
2. **Modelo de árbol de Jackson (`JsonNode`).** Lee los campos opcionales sin clases DTO y sin abrir paquetes a la reflexión en `module-info.java`.
3. **Resultados dudosos fuera, no corregidos.** Una localidad con coordenadas inválidas se descarta. Un `admin1` desconocido no se aproxima a un departamento.
4. **Solo feriados `Public`.** Es la lectura más fiel de «feriado» para el operador. Si el equipo quiere avisar también de los `Authorities`, basta con ampliar la condición de `ClienteFeriados.leer`.
5. **Clientes compartidos.** `CampaniasController` crea un solo cliente de cada tipo para toda la aplicación, así la caché de feriados sobrevive a cambiar de módulo y no se abre un `HttpClient` por cada apertura de la vista.
6. **Corrección en la ficha de C2.** Al elegir una localidad sin departamento reconocido, el combo quedaba deshabilitado y vacío, y el operador no podía completarlo sin marcar la edición manual, que borraba las coordenadas. Ahora queda habilitado. Elegir una localidad también desmarca la edición manual, porque el lugar y las coordenadas vuelven a venir de la búsqueda.

## Dependencias

| Dependencia | Por qué |
|---|---|
| `com.fasterxml.jackson.core:jackson-databind` 2.22.4 (trae `jackson-core` y `jackson-annotations`) | Leer el JSON de las dos APIs. Ya estaba prevista en `AGENTS.md`. Se usa la rama 2.x (`com.fasterxml`) por ser la que conoce el equipo. |
| `java.net.http` (JDK) | `HttpClient` de Java 21; no es una dependencia de Maven. |

No se añadió ninguna dependencia de pruebas: el servidor falso usa `java.net.ServerSocket`.

## Qué se verificó y qué no

Probado el 30 nov 2026 en Windows 11, con Java 21.0.13.1 (Microsoft) y JavaFX 21.0.6. Detalle en `docs/PRUEBAS.md` (D-CLIENTES, D-VISTA, D-BD, D-APIS y D-MANUAL).

**Automático, sin Internet:**

- `.\mvnw.cmd clean verify`: 132/132, sin omisiones. Son las 71 de C2 y 61 nuevas: 17 de localidades, 18 de feriados y 26 de la vista.
- Cinco defectos introducidos a propósito en el controlador hicieron fallar las pruebas que los cubren:
  - Los cinco juntos (sin descartar las búsquedas antiguas, sin descartar las revisiones antiguas, sin `llenandoFicha`, combo bloqueado y edición manual forzada tras un fallo): 11 fallos.
  - Solo sin `llenandoFicha`, que en la anterior quedaba tapado: 1 fallo (7 revisiones en lugar de 3).
  - El controlador se restauró después.

**Automático, contra una base desechable:**

- PostgreSQL 17.12 en Docker, en `127.0.0.1:55434`, con `verify-full` y una CA local. Se recreó con V001–V004, `crear_cuenta_app.sql` y S001.
- `.\mvnw.cmd clean verify -Dtest=*IT,*Test`: 155/155, con todas las IT de A, C1 y C2.
- No se escribió en Supabase.

**Aplicación desde `Launcher`, contra la base desechable:**

- Con las APIs reales (depende de Internet): 17/17.
  - Búsqueda: vacía, «León», «Bluefields» (Costa Caribe Sur), «San José de los Remates» (Boaco) y sin resultados.
  - Feriados: dentro del intervalo, sin coincidencias, cruzando de año, un solo día y el límite de años.
  - Guardado con un feriado avisado, reapertura y tamaño de 1024 × 640.
  - En PostgreSQL, la campaña quedó con `12.435270, -86.878620`.
- Sin acceso a las APIs (proxy HTTPS de la JVM apuntando a un puerto cerrado): 3/3.
  - La búsqueda avisa y pasa a la edición manual.
  - El aviso de feriados dice que no se pudo verificar.
  - La campaña se guarda sin coordenadas: en PostgreSQL, latitud y longitud NULL.
- La ventana respondió en 0 ms al hilo de JavaFX con una búsqueda en curso.
- Como en C2, la entrada la generó `javafx.scene.robot.Robot` (ratón y teclado del sistema) y no una persona.

**Pendiente o no verificado:**

- Revisión visual y recorrido con ratón y teclado por una persona (André).
- La ayuda emergente con las coordenadas de cada localidad: las capturas de escena no muestran ventanas emergentes.
- Supabase: hasta el 30 nov no se ejecutó nada contra la base compartida. Ese día se aplicó V005 con respaldo previo y sin cambiar datos (DE-V005).
- El comportamiento real de Open-Meteo con HTTP 429 y de Nager.Date con fechas fuera de su rango solo se comprobó con respuestas simuladas, salvo un 400 real de cada servicio consultado a mano (D-APIS).
- Scene Builder: el FXML no cambió en D. El pendiente de C2 sigue abierto.
