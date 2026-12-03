# Flevia · Matriz de requisitos, pruebas y evidencias

**Corte:** `develop` con los PR [#8](https://github.com/ErvingMiranda/RedDonantes/pull/8) (F1), [#10](https://github.com/ErvingMiranda/RedDonantes/pull/10) (F2) y [#9](https://github.com/ErvingMiranda/RedDonantes/pull/9) (G) fusionados el 1 de diciembre de 2026.

[Requisitos R1–R10](#requisitos-r1r10) · [Concurrencia S1–S4](#concurrencia-y-consistencia-s1s4) · [Ejecuciones](#ejecuciones-registradas) · [Pendientes](#pendientes-antes-de-la-demostración)

## Cómo leer los estados

| Estado | Significado |
| --- | --- |
| ✅ **Documentada** | El responsable dejó un registro de ejecución con fecha y resultado en [`PRUEBAS.md`](../PRUEBAS.md) o en [`evidencias/`](../evidencias). Esta matriz no la volvió a ejecutar. |
| 🔷 **Reportada** | El resultado está descrito por el responsable en su PR, sin un registro completo en el repositorio. |
| ⏳ **Pendiente** | No se ha ejecutado o debe repetirse antes de la defensa. |
| ⚖️ **Regla por confirmar** | La prueba pasa, pero la regla simulada que comprueba todavía no está aprobada. |

Todas las pruebas que escriben datos se ejecutan en un PostgreSQL local desechable, nunca en el Supabase compartido.

## Requisitos R1–R10

| Requisito | Prueba | Qué se demuestra | Evidencia | PR | Estado |
| --- | --- | --- | --- | --- | --- |
| **R1** · Donantes | T01 | Alta, edición, filtros, baja lógica, validaciones y conservación del historial | [T01](../PRUEBAS.md#t01--gestión-de-donantes-r1), [C1-CONFLICTO](../PRUEBAS.md#c1-conflicto--dos-operadores-editan-el-mismo-donante), [C1-T01.txt](../evidencias/C1-T01.txt) | [#4](https://github.com/ErvingMiranda/RedDonantes/pull/4) | ✅ Documentada; revisar las evidencias finales |
| **R2** · Campañas y hospitales | T02 | CRUD, fechas válidas, nombres únicos y referencias protegidas | [C2-BD](../PRUEBAS.md#c2-bd--persistencia-restricciones-y-regresión-de-c1-en-postgresql-desechable), [C2-BD.txt](../evidencias/C2-BD.txt), [C2-MANUAL.txt](../evidencias/C2-MANUAL.txt) | [#5](https://github.com/ErvingMiranda/RedDonantes/pull/5) | ✅ Documentada |
| **R3** · Donaciones | T03 | Registro atómico de la donación y sus unidades; reversión completa si algo falla | [Entrega E](../PRUEBAS.md#entrega-e--donaciones-y-generación-de-unidades-featuredonaciones), [E-T03.txt](../evidencias/E-T03.txt), [E-CORRECCIONES.txt](../evidencias/E-CORRECCIONES.txt) | [#7](https://github.com/ErvingMiranda/RedDonantes/pull/7) | ✅ Documentada |
| **R4** · Inventario | T04 | Filtros, conteos, descarte con fecha y motivo, conflicto de destino | [F1](../PRUEBAS.md#f1--t04-t07-y-s3--inventario-y-descartes), [F1-T04-T07-S3.txt](../evidencias/F1-T04-T07-S3.txt) | [#8](https://github.com/ErvingMiranda/RedDonantes/pull/8) | ✅ Documentada |
| **R5** · Solicitudes | T05 | Solicitud de 3 con asignación 1 + 2, historial, saldo y límite de cantidad | [F2](../PRUEBAS.md#f2--t05-t06-s2-s3-y-s4--solicitudes-hospitalarias), [F2-T05-T06-S2-S4.txt](../evidencias/F2-T05-T06-S2-S4.txt) | [#10](https://github.com/ErvingMiranda/RedDonantes/pull/10) | ✅ Documentada |
| **R6** · Compatibilidad y candidatos | T06 | Matriz ABO/Rh por componente, propuesta por vencimiento y candidatos orientativos | [F2](../PRUEBAS.md#f2--t05-t06-s2-s3-y-s4--solicitudes-hospitalarias), [decisiones F2](../PRUEBAS.md#f2--decisiones-provisionales-y-pendientes) | [#10](https://github.com/ErvingMiranda/RedDonantes/pull/10) | ✅ Documentada · ⚖️ matriz ABO/Rh provisional, pendiente de validar con el docente |
| **R7** · Caducidad | T07 | Día anterior, el mismo día y el siguiente; prioridad por vencimiento e ID | [F1](../PRUEBAS.md#f1--t04-t07-y-s3--inventario-y-descartes), [F1-T04-T07-S3.txt](../evidencias/F1-T04-T07-S3.txt) | [#8](https://github.com/ErvingMiranda/RedDonantes/pull/8) | ✅ Documentada · ⚖️ «Por vencer» usa 7 días para todos los componentes; el umbral por componente sigue sin decidir |
| **R8** · Informes PDF | T08 | Carnet, constancia con `P_ID_DONACION`, inventario por rango, componente y grupo, totales y estado vacío | [Entrega G](../arquitectura/entrega-G.md), muestras: [carnet](../evidencias/G-carnet.pdf), [constancia](../evidencias/G-constancia.pdf), [inventario](../evidencias/G-inventario.pdf) | [#9](https://github.com/ErvingMiranda/RedDonantes/pull/9) | ✅ Documentada; pruebas automatizadas reportadas en el PR #9 y tres PDF de muestra |
| **R9** · Servicios REST | T09 | Open-Meteo y Nager.Date: éxito, sin resultados, fallo y continuidad a mano | [D-CLIENTES](../PRUEBAS.md#d-clientes--clientes-de-open-meteo-y-nagerdate-sin-internet), [D-MANUAL](../PRUEBAS.md#d-manual--campañas-desde-launcher-con-las-apis-reales-y-sin-ellas), [D-PRUEBAS.txt](../evidencias/D-PRUEBAS.txt) | [#6](https://github.com/ErvingMiranda/RedDonantes/pull/6) | ✅ Documentada |
| **R10** · Instalación | T10 | Instalación limpia en Windows sin JDK, conexión externa y PDF desde el paquete | Fase H | — | ⏳ Instalador pendiente; [imagen Windows verificada localmente](../PRUEBAS.md#comandos-y-evidencias) |

## Casos añadidos después de la defensa

| Caso | Criterio | Evidencia |
| --- | --- | --- |
| PD-01 | Una búsqueda activa, solo el último criterio pendiente y recarga después de escribir | [Búsquedas y recargas](../PRUEBAS.md#búsquedas-y-recargas) |
| PD-02 | Vista previa de los tres PDF, navegación, cambio de filtros, cancelación y guardado de los bytes revisados | [Vista previa de informes](../PRUEBAS.md#vista-previa-de-informes) |
| PD-03 | Resumen y contadores laterales concordantes con PostgreSQL, estados vacíos, desconexión y recuperación | [Inicio y navegación lateral](../PRUEBAS.md#inicio-y-navegación-lateral) |

## Concurrencia y consistencia S1–S4

| ID | Escenario | Resultado documentado | Evidencia | Estado |
| --- | --- | --- | --- | --- |
| **S1** | Dos registros simultáneos de donación del mismo donante | Uno confirma; el otro espera el bloqueo `FOR UPDATE`, ya no cumple la aptitud y revierte (caso E-S1) | [Entrega E](../PRUEBAS.md#entrega-e--donaciones-y-generación-de-unidades-featuredonaciones), [E-T03.txt](../evidencias/E-T03.txt) | ✅ Documentada |
| **S2** | Dos solicitudes confirman la misma unidad | Una confirma; la otra recibe el conflicto y revierte sin asignación duplicada | [F2-T05-T06-S2-S4.txt](../evidencias/F2-T05-T06-S2-S4.txt) | ✅ Documentada |
| **S3** | Asignación contra descarte de la misma unidad | Solo una transición final; la otra operación revierte completa | [F1-T04-T07-S3.txt](../evidencias/F1-T04-T07-S3.txt), [F2-T05-T06-S2-S4.txt](../evidencias/F2-T05-T06-S2-S4.txt), [captura](../evidencias/F2-solicitudes-conflicto.png) | ✅ Documentada |
| **S4** | Dos asignaciones al último cupo de una solicitud | Esperan en fila; queda saldo 0 y la segunda revierte | [F2-T05-T06-S2-S4.txt](../evidencias/F2-T05-T06-S2-S4.txt), [A-S4-supabase.txt](../evidencias/A-S4-supabase.txt) | ✅ Documentada |

## Ejecuciones registradas

Cada línea es una ejecución distinta. **Los conteos no se suman**: corresponden a ramas y ámbitos diferentes.

| Ejecución | Rama | Resultado | Fuente |
| --- | --- | --- | --- |
| `clean verify` sin variables de BD | `feature/solicitudes` (F2) | 196 pruebas, 0 fallos | [F2 en PRUEBAS.md](../PRUEBAS.md#f2--t05-t06-s2-s3-y-s4--solicitudes-hospitalarias), Víctor Alcocer |
| Unitarias + integración en PostgreSQL local desechable | `feature/solicitudes` (F2) | 247 pruebas, 0 fallos | Ídem |
| `clean verify` | `feature/informes-jasper` (G) | 193 pruebas, 0 fallos | [Entrega G](../arquitectura/entrega-G.md), reportado por André Guido |
| Unitarias + integración en PostgreSQL desechable | `feature/informes-jasper` (G) | 174 pruebas, 0 fallos | Ídem |
| `clean verify` (JDK 21.0.13.1, Windows 11, 1/12/2026) | `docs/flevia-defensa`, que ya incluye F2 y G | 220 pruebas, 0 fallos, 0 omitidas | Ejecutada en la revisión de identidad visual. No incluye las pruebas `*IT` contra PostgreSQL |

## Pendientes antes de la demostración

- Ejecutar las pruebas de integración (`*IT`) sobre `develop` ya fusionado con F2 y G, en PostgreSQL desechable, y registrar el resultado con fecha.
- Validar con el docente la matriz ABO/Rh y el umbral de «Por vencer» por componente.
- Confirmar el estado del empaquetado para Windows (R10); mientras no exista, se presenta como pendiente.
- Antes de exponer, revisar que los enlaces a capturas, PR y commits sigan funcionando.
