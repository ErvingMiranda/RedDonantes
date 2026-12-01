<div align="center">

# Flevia

### Cada donación, una conexión.

**Una plataforma académica para coordinar el ciclo de donación sanguínea, desde el donante hasta la atención de solicitudes hospitalarias.**

[![Java](https://img.shields.io/badge/Java-21-334155?logo=openjdk)](https://openjdk.org/)
[![JavaFX](https://img.shields.io/badge/UI-JavaFX-334155)](https://openjfx.io/)
[![PostgreSQL](https://img.shields.io/badge/DB-PostgreSQL-336791?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![JasperReports](https://img.shields.io/badge/PDF-JasperReports-8B2635)](https://community.jaspersoft.com/)
![Etapa](https://img.shields.io/badge/etapa-prototipo%20acad%C3%A9mico-6D28D9)
![Instalador](https://img.shields.io/badge/instalador%20Windows-pendiente-F59E0B)

**[Explorar arquitectura](https://app.eraser.io/workspace/b7blp4H88CKVS6VMaj0o?diagram=1qJvdsRbFDV1L86LwrVf&layout=canvas) · [Matriz de pruebas](docs/requisitos/matriz-pruebas.md) · [Historial de verificaciones](docs/PRUEBAS.md) · [Pull requests](https://github.com/ErvingMiranda/RedDonantes/pulls?q=is%3Apr)**

</div>

---

## El desafío

Coordinar las etapas de donación, registro de unidades y solicitudes hospitalarias requiere información coherente. Flevia plantea **una visión conectada de ese proceso** para explorar cómo se podrían reducir las desconexiones entre la disponibilidad y las necesidades. **No afirma conectar actualmente instituciones independientes ni sustituye decisiones médicas.**

## Del registro a la propuesta operativa

```mermaid
flowchart LR
  A[Donantes] --> B[Donaciones]
  C[Campañas] --> B
  B --> D[Unidades sanguíneas]
  D --> E[Inventario y caducidad]
  E --> F[Solicitudes hospitalarias]
  F --> G[Compatibilidad simulada]
  G --> H[Asignación confirmada]
  E --> I[Informes JasperReports]
  B --> I
```

> **Innovación académica:** no son formularios aislados. Las operaciones enlazan trazabilidad, elegibilidad, reglas de compatibilidad simuladas, propuestas de unidades y candidatos, asignación transaccional e informes parametrizados.

## Explora los módulos

| Módulo | Aporta | Evidencia de desarrollo |
| --- | --- | --- |
| Donantes | Registro, filtros, aptitud simulada e historial | [Pruebas T01](docs/PRUEBAS.md) |
| Campañas y hospitales | Catálogos, fechas, estados y búsqueda de localidades | [Entrega C2](https://github.com/ErvingMiranda/RedDonantes/pull/5) |
| Servicios web | Localidades de Nicaragua y alertas por feriados | [Entrega D](https://github.com/ErvingMiranda/RedDonantes/pull/6) |
| Donaciones | Registro transaccional y generación de unidades | [Pruebas T03](docs/PRUEBAS.md) |
| Inventario | Caducidad, filtros, conteos y descartes | [Entrega F1](https://github.com/ErvingMiranda/RedDonantes/pull/8) |
| Solicitudes | Propuestas, candidatos y asignaciones parciales | [Entrega F2](https://github.com/ErvingMiranda/RedDonantes/pull/10) |
| Informes | Carnet, constancia con parámetro e informe complejo por vencimiento | [Entrega G](https://github.com/ErvingMiranda/RedDonantes/pull/9) |

## Arquitectura

```mermaid
flowchart TD
  U[Operador] --> X[JavaFX · FXML · CSS]
  X --> C[Controladores + tareas en segundo plano]
  C --> S[Servicios de negocio]
  S --> D[DAO · JPA/Hibernate]
  D --> P[(PostgreSQL · Supabase)]
  S --> R[Clientes REST]
  R --> O[Open-Meteo Geocoding]
  R --> N[Nager.Date]
  S --> J[JasperReports · JRXML]
  J --> PDF[PDF: carnet · constancia · inventario]
```

El diagrama editable para la defensa se creó con el MCP de Eraser: **[ver arquitectura Flevia](https://app.eraser.io/workspace/b7blp4H88CKVS6VMaj0o?diagram=1qJvdsRbFDV1L86LwrVf&layout=canvas)**.

## Demostración y pruebas

La demostración recorre un donante ficticio, su donación, las unidades generadas, la consulta de inventario, una solicitud hospitalaria, la propuesta de compatibilidad y tres PDF. Se verifican también estados vacíos, pérdida de conexión y conflictos de asignación.

La [matriz R1–R10](docs/requisitos/matriz-pruebas.md) diferencia **pruebas documentadas, pendientes de repetición y validaciones que requieren confirmación**. No se publican badges de CI sin una ejecución verificable.

## Ejecutar en desarrollo

**Requisitos:** Windows, JDK 21 e IntelliJ IDEA o terminal con Maven Wrapper. PostgreSQL remoto configurado por las variables `BD_URL`, `BD_USER` y `BD_PASSWORD`, sin almacenar claves en el repositorio. Las migraciones SQL definen el esquema; Hibernate lo valida y no lo crea.

```powershell
.\mvnw.cmd clean verify
.\mvnw.cmd javafx:run
```

El punto de entrada de la app completa es `ni.edu.uam.reddonantes.Launcher`. Consulta `AGENTS.md` para configuración y convenciones. **Instalador Windows: pendiente de validación**, no disponible para descarga pública al momento de preparar este README.

## Desarrollo colaborativo

| Integrante | Participación en la entrega |
| --- | --- |
| Erving Miranda | Integración, servicios REST, F1, revisión, documentación y defensa |
| Víctor Alcocer | Persistencia, donaciones y F2 |
| André Guido | Estructura visual y reportes JasperReports |
| Moisés Valle | Donantes, campañas y hospitales |

El equipo utilizó ramas `feature/*`, PR hacia `develop`, revisiones cruzadas, correcciones y merge commits. **[Explorar PR y revisiones](https://github.com/ErvingMiranda/RedDonantes/pulls?q=is%3Apr)**. Las autorías y el detalle definitivo deben contrastarse con los commits y revisiones de GitHub, no con el número de líneas.

## Alcance responsable

Flevia es un **prototipo académico con datos ficticios**. Las reglas de compatibilidad, aptitud y caducidad son simuladas y su eventual uso real requeriría revisión profesional, validación clínica, requisitos legales y controles de seguridad adicionales. **No existe convenio ni patrocinio oficial con Cruz Blanca.**

---

<div align="center">Universidad Americana (UAM) · Programación de Aplicaciones Empresariales · 2026</div>