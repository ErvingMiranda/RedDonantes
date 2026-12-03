# Entrega F2 · Solicitudes hospitalarias

Registro y consulta de solicitudes (R5), propuesta de unidades compatibles y asignación atómica (R6, cruce de R7) y candidatos ante faltantes urgentes. La compatibilidad, la aptitud y la caducidad son reglas simuladas: la vista y los mensajes las presentan como orientación y no como una recomendación médica.

## Modelo y lectura

- `Solicitud` mapea la tabla `solicitud` sin saldo ni estado. Todas sus columnas son `updatable = false`, porque una solicitud no se edita ni se cancela (decisión 4 de la entrega A).
- `SaldoSolicitud` mapea la vista `v_solicitud_saldo` como entidad `@Immutable`, igual que `ResumenDonaciones`. El saldo y el estado se leen siempre de ahí. Así no hay columnas redundantes que puedan contradecir el historial de las unidades.
- `UnidadSanguinea` ya tenía `updatable = false` en las columnas de origen. Al asignar, Hibernate solo escribe las cinco columnas sobre las que la cuenta tiene `UPDATE` (V002). Ninguna prueba recibió «permission denied».
- `SolicitudDAO` lee la lista y el detalle con una proyección que une la solicitud, su hospital con el departamento y la vista de saldo. El historial lista las unidades `ASIGNADA` por fecha de asignación e ID, cada una con su propia fecha.
- Orden de la lista (orden de atención, no regla clínica): primero las que tienen saldo, dentro de ellas las urgentes y luego la más antigua. Las completas van al final.

## Propuesta de unidades

`SolicitudService.consultarDetalle` usa el contrato de F1, `InventarioService.listarElegibles(componente, hoy)`, que ya excluye destinos distintos de `DISPONIBLE` y unidades vencidas y ordena por vencimiento e ID. F2 filtra después con `Compatibilidad`. La fecha de referencia es el día civil de `America/Managua`, la misma al proponer y al revalidar. La unidad es elegible todo el día de su vencimiento.

Se preseleccionan las primeras unidades que cubren el saldo y el operador puede cambiar la selección. La propuesta se lee sin bloqueos, así que mostrarla no reserva nada.

## Asignación (sección 05 del plan v7)

`SolicitudService.asignar` ordena los ID de forma ascendente y rechaza una selección vacía o con repetidos. Después llama a `SolicitudDAO.asignarConBloqueo`, que ejecuta todo en una transacción:

1. Bloquea la solicitud con `PESSIMISTIC_WRITE` (`FOR NO KEY UPDATE`). Dos asignaciones a la misma solicitud se ejecutan en fila (S4).
2. Bloquea cada unidad por ID ascendente, también con `PESSIMISTIC_WRITE`.
3. Lee el saldo en `v_solicitud_saldo` con los bloqueos ya tomados.
4. El servicio revalida, en este orden, el saldo, que la selección no lo supere, la existencia, el destino, el componente, la compatibilidad y la caducidad de cada unidad.
5. Si todo se cumple, marca las unidades `ASIGNADA` con la solicitud y la fecha. El estado cambia solo, porque lo deriva la vista.
6. Cualquier fallo lanza `ConflictoException` dentro de la transacción. `DAOBase` hace `rollback()` y no se asigna ninguna unidad.

Las barreras de V001 y V004 siguen activas. `SolicitudService.traducirAsignacion` convierte cada rechazo en un mensaje para el operador:

| Barrera | SQLSTATE | Mensaje |
|---|---|---|
| `tg_unidad_proteger_destino` | 23514 | Otro operador asignó o descartó una de las unidades al mismo tiempo. |
| `tg_unidad_controlar_saldo` | 23514 | La solicitud ya no tiene saldo para esas unidades. |
| `ck_unidad_destino_coherente` | 23514 | Una unidad quedaría con datos incoherentes. |
| `fk_unidad_solicitud` | 23503 | La unidad no es del componente de la solicitud o la solicitud ya no existe. |
| `lock_timeout` de la cuenta (5 s) | 55P03 | Otro operador está asignando o descartando estas unidades. |
| Interbloqueo o serialización | 40P01, 40001 | La asignación coincidió con otra operación. |

Todos terminan en «No se asignó ninguna unidad». Los errores de conexión siguen por `ErrorBaseDatos`.

El registro de una solicitud lee el hospital con `PESSIMISTIC_READ` (`FOR SHARE`) y lo rechaza si ya no está activo.

## Candidatos

Se consultan solo si la solicitud es urgente, tiene saldo y el inventario elegible compatible no lo cubre. El servicio repite esa comprobación aunque la vista deshabilite el botón. Se leen los donantes activos con `DonanteDAO.filtrar` y se filtran con la misma matriz, aplicada al grupo del donante. La aptitud se evalúa con `DonanteService.evaluarAptitudes`, que usa la regla de E (`DonacionService.evaluarAptitud`) y la última donación de `v_donante_ultima_donacion`. Solo quedan los `APTO`. Primero aparecen los del departamento del hospital y luego el resto, cada grupo en orden alfabético. La lista es informativa: no reserva ni asigna nada.

Cada candidato muestra su teléfono (`colCandidatoTelefono`, entre el nombre y el grupo) para llamarlo sin buscarlo en Donantes. Como el teléfono es opcional en el registro del donante, si no lo tiene la celda dice «Sin teléfono».

## Interfaz

`SolicitudesController` usa `TareaSegundoPlano` para toda lectura y escritura.

- **Una operación a la vez.** Mientras una escritura o una recarga está en curso, Confirmar, Guardar, Nueva solicitud y Reintentar quedan deshabilitados, y un segundo clic no hace nada.
- **Respuestas viejas.** Cada selección pide su detalle, y una respuesta que llega después de cambiar de solicitud se descarta.
- **Conflicto.** Muestra el motivo, vuelve a leer la lista, el saldo y la propuesta, y pide una nueva confirmación.
- **Conexión perdida al confirmar o registrar.** El resultado queda incierto, así que se vacía la lista y se pide «Reintentar» para leer el estado real antes de repetir. Al registrar, el formulario conserva los datos.
- **Formulario.** Usa `SolicitudService.validar` para marcar cada campo y Enter guarda solo con el foco dentro del formulario (`BotonPredeterminado`).
- **Cambios en el FXML.** Se añadieron `lblResultado`, `lblSinSolicitudes`, `lblAyudaPropuestas`, `lblSinPropuestas`, `lblErrorPrioridad` y `lblErrorObservaciones`. Se cambiaron los textos de la tarjeta de candidatos. Los `fx:id` de la maqueta de B se conservan.

## Decisiones y pendientes

- **Matriz ABO/Rh provisional, pendiente de validar con el docente.** El proyecto no la documentaba (entrega A, supuesto 7). Víctor aprobó como provisional esta propuesta el 1 de diciembre de 2026 y está definida solo en `Compatibilidad`:

  | Componente | Receptor ← grupos ABO de la unidad | Rh |
  |---|---|---|
  | Glóbulos rojos | O ← O · A ← A, O · B ← B, O · AB ← O, A, B, AB | Un receptor Rh− solo recibe Rh−; uno Rh+ recibe ambos. |
  | Plaquetas | Misma regla que glóbulos rojos (opción a). | Igual que glóbulos rojos. |
  | Plasma | O ← O, A, B, AB · A ← A, AB · B ← B, AB · AB ← AB | No se considera. |

- **Umbral de «Por vencer».** Regla aprobada por el docente: 2 días para plaquetas, 7 para glóbulos rojos y 30 para plasma (`InventarioService.diasDeAviso`). La aplican juntos Inventario, Inicio, el contador lateral y el informe PDF. F2 no utiliza el umbral de alerta para proponer ni asignar: solo requiere que la unidad no esté vencida.
- **Fecha de referencia.** Inventario (F1) calcula los días con `LocalDate.now()` del equipo, y F2 con `America/Managua`. En un equipo con la zona de Nicaragua dan el mismo día.
- **Inactividad.** No hay una regla documentada. Solo se excluyen los donantes con `activo = false`. Falta definir si también cuenta el tiempo sin donar.
- **Proximidad entre departamentos.** No está definida y no se calcula. Solo se distingue entre el mismo departamento del hospital y los demás.
- **Registro sin respuesta.** La solicitud no tiene una referencia estable para reenviar sin duplicar. Tras una caída al guardar, la vista pide revisar la lista antes de guardar de nuevo.
- **Fuera de F2.** Los indicadores de Inicio y los contadores de la barra lateral quedan para H. El informe PDF queda para G.
