# Entrega F1 · Inventario de unidades

## Lectura y caducidad

`UnidadSanguineaDAO` consulta en una sola proyección el ID, componente, grupo ABO/Rh, vencimiento, destino y motivo de descarte de cada unidad. La tabla trabaja con esos valores y prescinde de las asociaciones JPA. El ID real se presenta como `U-001` y se ordena como número.

`InventarioService` calcula los días naturales entre la fecha de referencia y el vencimiento guardado por la entrega E. En Inventario usa la fecha local del equipo al cargar. Con días negativos la unidad está vencida, de 0 al umbral de su componente inclusive está por vencer y después está vigente. El umbral aprobado por el docente es 2 días para plaquetas, 7 para glóbulos rojos y 30 para plasma (`InventarioService.diasDeAviso`). Se ve «Vence hoy» cuando quedan cero días. El plan v7 dejó abierto el umbral de aviso y la frontera del día límite. F1 adoptó provisionalmente 7 días para todos los componentes, hasta que se aprobó la regla por componente, y permite incluir el día del vencimiento en la consulta de existencias.

La tabla conserva el destino guardado. Una unidad vencida puede figurar como disponible y puede descartarse. Para ser elegible debe tener destino `DISPONIBLE` y vencer en la fecha de referencia o después. Los dos conteos que muestra la vista corresponden a las filas con los filtros actuales.

## Descarte

El servicio quita los espacios de los extremos del motivo y exige de 1 a 200 caracteres. El DAO abre una transacción con `DAOBase` y bloquea la fila con `PESSIMISTIC_WRITE`. Bajo el bloqueo, el servicio comprueba el destino y guarda `DESCARTADA`, el motivo y el instante del descarte. Si la fila desapareció o ya cambió de destino, informa el conflicto. `ck_unidad_destino_coherente` y `tg_unidad_proteger_destino` siguen comprobando la coherencia y la transición terminal. Los permisos de V002 alcanzan para esta operación.

El controlador usa `TareaSegundoPlano` y encadena la lectura posterior al resultado del descarte. Una sola operación de Inventario puede estar en curso. Volver a la vista durante el descarte conserva esa secuencia y evita reutilizar una respuesta anterior a la escritura.

Si se pierde la conexión al descartar o falla la recarga, el controlador vacía la tabla y conserva en memoria el borrador ligado al ID de la unidad. El descarte queda bloqueado hasta leer el destino persistido. Si la unidad sigue disponible, se puede continuar desde su fila con el motivo original. Si un filtro la oculta, el motivo queda visible y solo se activa al seleccionar esa fila. Si el destino es terminal, se muestra el estado leído incluso con la fila filtrada y se limpia el borrador. Seleccionar otra unidad también lo limpia. El reintento solo vuelve a consultar el inventario.

## Contrato para F2

`InventarioService.listarElegibles(Componente, LocalDate)` devuelve una lista de valores con ID, componente, ABO/Rh y vencimiento, ordenada por vencimiento e ID. F2 puede consultar el componente solicitado con la fecha de evaluación y filtrar por compatibilidad. La lista sirve para proponer unidades. Al confirmar una asignación, F2 debe revalidar los criterios con las filas bloqueadas y coordinar el saldo en su misma transacción.

La evidencia de S3 usa una asignación SQL con otra sesión y la cuenta de aplicación. La prueba cruzada con el futuro servicio de F2 queda para esa entrega. Quedan para H los indicadores de Inicio y los contadores de la navegación. El botón «Informe PDF» continúa deshabilitado hasta G.
