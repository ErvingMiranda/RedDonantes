<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/marca/flevia-logo-inverso.png">
  <img src="docs/marca/flevia-logo.png" alt="Flevia. Cada donación, una conexión" width="300">
</picture>

**Coordinación y trazabilidad del ciclo de donación sanguínea:<br>del donante a la solicitud del hospital.**

[![Java 21](https://img.shields.io/badge/Java-21-1C2230?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![JavaFX 21](https://img.shields.io/badge/JavaFX-21.0.6-1C2230)](https://openjfx.io/)
[![Hibernate 6.6](https://img.shields.io/badge/Hibernate-6.6-59666C?logo=hibernate&logoColor=white)](https://hibernate.org/orm/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Supabase-336791?logo=postgresql&logoColor=white)](https://supabase.com/)
[![JasperReports 7.0.8](https://img.shields.io/badge/JasperReports-7.0.8-8C1D35)](https://community.jaspersoft.com/)
[![Maven Wrapper](https://img.shields.io/badge/build-Maven%20Wrapper-C71A36?logo=apachemaven&logoColor=white)](https://maven.apache.org/wrapper/)
<br>
![Prototipo académico](https://img.shields.io/badge/estado-prototipo%20acad%C3%A9mico-157A7A)
![Instalador Windows](https://img.shields.io/badge/instalador%20Windows-pr%C3%B3ximamente-9A5B0C)

[Presentación interactiva](docs/defensa/presentacion-interactiva.html) ·
[Matriz de pruebas](docs/requisitos/matriz-pruebas.md) ·
[Registro de pruebas](docs/PRUEBAS.md) ·
[Arquitectura en Eraser](https://app.eraser.io/workspace/b7blp4H88CKVS6VMaj0o) ·
[Pull requests](https://github.com/ErvingMiranda/RedDonantes/pulls?q=is%3Apr)

</div>

<br>

<p align="center">
  <img src="docs/evidencias/FL-inicio-marca.png" alt="Flevia al abrirse: barra lateral con la marca y la vista Inicio" width="860">
  <br><sub>Flevia abierta desde <code>javafx:run</code>. La vista Inicio todavía muestra datos de muestra.</sub>
</p>

## Por qué Flevia

En la coordinación de donaciones intervienen donantes, campañas, unidades con fecha de caducidad y hospitales que piden con distinta urgencia. Cuando cada parte vive en su propio registro, cuesta responder rápido tres preguntas: **qué tenemos, qué falta y a quién podemos acudir**.

Esa falta de coordinación, que percibimos en el contexto nicaragüense, motivó el proyecto. Flevia conecta esos registros en una sola aplicación de escritorio y, sobre ellos, **propone**: qué unidades compatibles usar primero y qué donantes podrían ayudar si no alcanzan. La decisión final siempre es del operador.

> El nombre une la raíz griega *phlebós* (vena) con la idea de *vía*: un camino que conecta. En el código el proyecto conserva su nombre técnico, `RedDonantes`.

## Qué la hace distinta

| | |
| --- | --- |
| **Propuestas de unidades** | Para cada solicitud preselecciona las unidades compatibles y elegibles que vencen antes y cubren el saldo pendiente. Mostrarlas no las reserva. |
| **Candidatos orientativos** | Si la solicitud es urgente y el inventario no alcanza, lista donantes aptos y compatibles, primero los del departamento del hospital, con su teléfono para llamarlos. |
| **Trazabilidad** | Cada unidad nace de una donación y termina asignada a una solicitud o descartada con motivo. El saldo y el estado de una solicitud se derivan de ese historial. |
| **Consistencia ante la concurrencia** | Las operaciones que compiten (dos asignaciones, asignación contra descarte, el último cupo) bloquean la fila, revalidan y guardan todo o nada. |
| **Servicios web** | Open-Meteo sugiere localidades de Nicaragua y Nager.Date avisa si una campaña cae en feriado. Si fallan, el formulario sigue funcionando a mano. |
| **Informes parametrizados** | Carnet de donante, constancia por número de donación e informe de unidades próximas a vencer con filtros, subtotales y total. |

## Recorrido visual

<p align="center">
  <img src="docs/marca/flevia-solicitudes.gif" alt="Solicitudes: lista, propuesta con candidatos, asignación parcial y conflicto" width="800">
  <br><sub>Solicitudes (entrega F2): lista → propuesta y candidatos → asignación parcial → conflicto por una unidad descartada. Capturas reales con datos de demostración.</sub>
</p>

<table>
  <tr>
    <td width="50%"><img src="docs/evidencias/C1-donantes-lista.png" alt="Lista de donantes"><br><sub><b>Donantes</b> · registro, filtros y baja lógica (C1)</sub></td>
    <td width="50%"><img src="docs/evidencias/D-campanias-1200.png" alt="Campañas con localidades y aviso de feriado"><br><sub><b>Campañas</b> · localidades y aviso de feriado por REST (D)</sub></td>
  </tr>
  <tr>
    <td><img src="docs/evidencias/F1-inventario-1200.png" alt="Inventario de unidades"><br><sub><b>Inventario</b> · disponibilidad, caducidad y descarte (F1)</sub></td>
    <td><img src="docs/evidencias/F2-solicitudes-conflicto.png" alt="Conflicto en una asignación"><br><sub><b>Consistencia</b> · la asignación se revierte si la unidad fue descartada (F2)</sub></td>
  </tr>
</table>

Las capturas de cada entrega conservan el nombre provisional «RedDonantes».

**Informes PDF** generados con las plantillas de la aplicación y datos ficticios: [carnet de donante](docs/evidencias/G-carnet.pdf), [constancia de donación](docs/evidencias/G-constancia.pdf) y [unidades próximas a vencer](docs/evidencias/G-inventario.pdf).

<p align="center"><img src="docs/evidencias/G-carnet.png" alt="Carnet de donante" width="300"> &nbsp; <img src="docs/evidencias/G-inventario.png" alt="Unidades próximas a vencer" width="360"></p>

## El ciclo que conecta

```mermaid
---
config:
  htmlLabels: false
---
flowchart TB
  A[Donante] --> B[Donación]
  C[Campaña] -.-> B
  B --> D[Unidades]
  D --> E[Inventario]
  F[Solicitud del hospital] --> G{Propuesta}
  E --> G
  G -->|alcanza| H[Asignación confirmada]
  G -->|urgente y no alcanza| I[Candidatos orientativos]
  D --> J[Informes PDF]
```

## Arquitectura

```mermaid
---
config:
  htmlLabels: false
---
flowchart TD
  UI["`JavaFX · FXML · CSS
  Controladores
  Tareas en segundo plano`"] --> S["`Servicios de
  negocio`"]
  UI --> REST["`Clientes REST
  HttpClient + Jackson`"]
  REST --> OM["`Open-Meteo
  Geocoding`"]
  REST --> ND[Nager.Date]
  S --> DAO["`DAO · JPA /
  Hibernate`"]
  DAO --> BD[("`PostgreSQL ·
  Supabase`")]
  S --> INF["`MotorInformes ·
  3 JRXML`"]
  INF --> PDF["`PDF: carnet ·
  constancia · por vencer`"]
  %% Espacio inferior para los controles flotantes de GitHub en pantallas estrechas.
  PDF ~~~ margen[" "] ~~~ margen2[" "]
  classDef margen fill:none,stroke:none
  class margen,margen2 margen
```

- Las operaciones lentas (base de datos, HTTP y PDF) corren fuera del hilo de JavaFX mediante `TareaSegundoPlano`.
- El esquema lo definen los scripts de [`sql/`](sql); Hibernate solo lo valida y nunca crea tablas.
- Los clientes REST los usa `CampaniasController`; no pasan por un servicio. El diagrama de [Eraser](https://app.eraser.io/workspace/b7blp4H88CKVS6VMaj0o) es la versión editable para la defensa.
- GitHub forma parte del proceso de desarrollo, no de la ejecución.

## Ejecutar en desarrollo

**Necesitas:** Windows, JDK 21 e IntelliJ IDEA (o una terminal con Maven Wrapper). La conexión a PostgreSQL se configura con las variables de entorno `BD_URL`, `BD_USER` y `BD_PASSWORD` en la run configuration; las credenciales nunca van en el repositorio.

```powershell
.\mvnw.cmd clean verify
```

```powershell
.\mvnw.cmd javafx:run
```

Para crear la base desde cero con datos ficticios de demostración, aplica [`sql/entrega/flevia-estructura-y-datos.sql`](sql/entrega/flevia-estructura-y-datos.sql), que reúne en orden las migraciones V001–V005 y la semilla S001.

El punto de entrada de la aplicación completa es `ni.edu.uam.reddonantes.Launcher`. Las convenciones del proyecto están en [`AGENTS.md`](AGENTS.md).

**Instalador Windows:** próximamente. Todavía no hay un instalador verificado para descargar (requisito R10, pendiente).

## Pruebas

La [matriz R1–R10](docs/requisitos/matriz-pruebas.md) enlaza cada requisito con su prueba (T01–T10), los escenarios de concurrencia (S1–S4), el PR y la evidencia, y separa lo documentado de lo pendiente.

- **Pruebas automáticas:** JUnit 5 para reglas puras y pruebas de integración contra PostgreSQL desechable, nunca contra Supabase compartido.
- **Comprobaciones manuales:** documentadas con capturas en [`docs/evidencias`](docs/evidencias) y descritas en [`docs/PRUEBAS.md`](docs/PRUEBAS.md).
- No hay integración continua configurada, así que este README no muestra un badge de compilación.

## Equipo

| Integrante | PR principales |
| --- | --- |
| **Erving Miranda** | [#5 Campañas y Hospitales](https://github.com/ErvingMiranda/RedDonantes/pull/5), [#6 Servicios REST](https://github.com/ErvingMiranda/RedDonantes/pull/6), [#8 Inventario](https://github.com/ErvingMiranda/RedDonantes/pull/8), [#10 Solicitudes](https://github.com/ErvingMiranda/RedDonantes/pull/10); revisor de #3, #4 y #7 |
| **Víctor Alcocer** | [#2 Base de datos](https://github.com/ErvingMiranda/RedDonantes/pull/2), [#4 Donantes](https://github.com/ErvingMiranda/RedDonantes/pull/4); commits en Solicitudes (#10) |
| **André Guido** | [#3 Ventana y navegación](https://github.com/ErvingMiranda/RedDonantes/pull/3), [#9 Informes JasperReports](https://github.com/ErvingMiranda/RedDonantes/pull/9); commits en #4 y #6; revisor de #6 |
| **Moisés Valle** | [#7 Donaciones y aptitud](https://github.com/ErvingMiranda/RedDonantes/pull/7) |

Cada módulo entró por una rama `feature/*` y un PR hacia `develop` con revisión antes del merge. Hubo cambios pedidos y un bloqueo real: en el [PR #6](https://github.com/ErvingMiranda/RedDonantes/pull/6#pullrequestreview-6124087550) la integración se detuvo hasta aplicar en Supabase la migración que el código ya necesitaba.

## Alcance

Flevia es un prototipo académico de Programación de Aplicaciones de Escritorio con **datos ficticios**. Las reglas de aptitud, compatibilidad y caducidad son simuladas: orientan, no sustituyen el criterio médico, y su uso real exigiría validación clínica, legal y de seguridad. Flevia no conecta hoy distintos bancos de sangre y no tiene convenio ni patrocinio con ninguna institución.

<br>

<div align="center">
<img src="docs/marca/flevia-isotipo.svg" alt="" width="36"><br>
<sub>Universidad Americana (UAM) · 2026 · Identidad visual en <a href="docs/marca">docs/marca</a></sub>
</div>
