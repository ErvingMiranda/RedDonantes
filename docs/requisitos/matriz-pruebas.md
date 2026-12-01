# Flevia · Matriz de requisitos, pruebas y evidencias

**Corte de integración:** `develop` con PR #8 (F1), #10 (F2) y #9 (G) fusionados el 1 de diciembre de 2026.

**Interpretación:** «Documentada» significa que existe código o registro de ejecución aportado por el responsable, no que esta matriz haya reproducido la prueba. «Pendiente» requiere confirmación antes de la defensa. Todas las pruebas de escritura deben ejecutarse en PostgreSQL desechable, no en Supabase compartido.

| Requisito | Prueba | Qué se demuestra | Fuente verificable | Estado |
| --- | --- | --- | --- | --- |
| R1 · Donantes | T01 | Alta, edición, filtros, baja lógica, validaciones y conservación de historial | [PRUEBAS: T01](../PRUEBAS.md), módulo Donantes | Documentada; revisar evidencias finales |
| R2 · Campañas y hospitales | T02 | CRUD previsto, fechas válidas, unicidad y referencias protegidas | [PR #5](https://github.com/ErvingMiranda/RedDonantes/pull/5), [PRUEBAS C2](../PRUEBAS.md) | Documentada |
| R3 · Donaciones | T03 | Registro atómico, generación de unidades y rollback | [PRUEBAS E](../PRUEBAS.md) | Documentada |
| R4 · Inventario | T04 | Filtros, conteos, descarte con fecha/motivo y conflicto de destino | [PR #8](https://github.com/ErvingMiranda/RedDonantes/pull/8) | Documentada |
| R5 · Solicitudes | T05 | Solicitud de 3, asignación 1+2, historial, saldo y límite de cantidad | [PR #10](https://github.com/ErvingMiranda/RedDonantes/pull/10), [evidencia F2](../evidencias/F2-T05-T06-S2-S4.txt) | Documentada |
| R6 · Compatibilidad y candidatos | T06 | Matriz simulada por componente/ABO-Rh, aptitud y candidatos informativos | [PR #10](https://github.com/ErvingMiranda/RedDonantes/pull/10) | Documentada; reglas clínicas pendientes de aprobación |
| R7 · Caducidad | T07 | Día anterior, hoy, día posterior, prioridad por vencimiento e ID | [PR #8](https://github.com/ErvingMiranda/RedDonantes/pull/8) | Documentada; umbral diferenciado no aprobado |
| R8 · Informes PDF | T08 | Carnet, constancia `P_ID_DONACION`, inventario por rango y grupo, totales y vacío | [PR #9](https://github.com/ErvingMiranda/RedDonantes/pull/9), [entrega G](../arquitectura/entrega-G.md) | Automatizadas reportadas; recorrido manual y muestras PDF pendientes |
| R9 · REST | T09 | Open-Meteo / Nager.Date: éxito, vacío, fallo y continuidad manual | [PR #6](https://github.com/ErvingMiranda/RedDonantes/pull/6) | Documentada |
| R10 · Instalación | T10 | Instalación Windows limpia sin JDK, conexión externa y PDF instalado | Fase H | **Pendiente; no declarar instalador disponible** |

## Concurrencia y consistencia

| ID | Escenario | Resultado documentado | Evidencia |
| --- | --- | --- | --- |
| S1 | Registro simultáneo de donaciones del mismo donante | Prueba documentada en entrega E; verificar caso exacto antes de exhibir | [PRUEBAS E](../PRUEBAS.md) |
| S2 | Dos solicitudes seleccionan una misma unidad | Una confirma; la otra recibe conflicto sin asignación duplicada | [F2-T05-T06-S2-S4.txt](../evidencias/F2-T05-T06-S2-S4.txt) |
| S3 | Asignación contra descarte | Solo una transición terminal; rollback de la otra | [F2-T05-T06-S2-S4.txt](../evidencias/F2-T05-T06-S2-S4.txt) |
| S4 | Dos asignaciones al último cupo | Una completa; la segunda observa saldo cero y revierte | [F2-T05-T06-S2-S4.txt](../evidencias/F2-T05-T06-S2-S4.txt) |

## Conteos publicados por autores (no repetidos en esta revisión)

- **F2:** 196 pruebas en `clean verify`, y 247 con PostgreSQL local desechable, sin fallos reportados.
- **G:** 193 pruebas en `clean verify`, y 174 con PostgreSQL desechable, sin fallos reportados.
- **Importante:** estos números corresponden a ramas y ámbitos de ejecución diferentes. No se suman ni representan una ejecución única posterior a los merges.

## Pendientes antes de la demostración

- Ejecutar `clean verify` y las pruebas de integración sobre el `develop` ya fusionado con F2 y G; registrar resultados reales y fecha.
- Confirmar manualmente tres PDFs desde `Launcher` e incorporar capturas y ejemplos legibles sin datos personales reales.
- Verificar las reglas académicas de compatibilidad y aptitud con el docente y mantener advertencias de simulación.
- Verificar el estado del empaquetado Windows; si no existe instalador probado, comunicarlo como pendiente.
- Revisar que cada enlace de captura, PR y commit continúe resolviendo y que los diagramas coincidan con el código final.