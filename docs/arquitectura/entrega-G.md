# Entrega G · Informes JasperReports (R8/T08)

## Alcance implementado

La rama `feature/informes-jasper` integra tres salidas PDF a los módulos existentes:

| Informe | Interfaz y parámetros | Verificación esperada |
| --- | --- | --- |
| Carnet de donante | Donantes, `P_ID_DONANTE` (`Long`) | Identidad del donante seleccionado, tamaño CR80; donantes dados de baja rechazados |
| Constancia de donación | Donaciones, `P_ID_DONACION` (`Long`), seleccionable o introducido | Documento correspondiente a esa donación; fecha de donación distinta de fecha de emisión |
| Unidades próximas a vencer | Inventario, `P_FECHA_INICIO`, `P_FECHA_FIN`, `P_COMPONENTE`, `P_GRUPO` | Filtro real por rango/componente/grupo, grupos por componente, subtotales, total y estado vacío |

## Arquitectura real

- `InformeService` consulta `DonanteDAO`, `DonacionDAO` y `UnidadSanguineaDAO`, prepara filas y parámetros y deja el PDF en memoria.
- `MotorInformes` compila los tres JRXML desde el classpath, utiliza `JRBeanCollectionDataSource`, vuelve a filtrar los registros mediante expresiones JRXML y exporta PDF. Las plantillas fuente son editables con Jaspersoft Studio 7.0.x.
- `GeneracionPdf` coordina `TareaSegundoPlano`, `FileChooser` y la escritura por temporal con reemplazo atómico cuando está disponible.
- `MarcaInformes` admite una URL de imagen pública opcional mediante `INFORMES_MARCA_URL` y recurre a `img/marca-informes.png` si falla.
- Dependencias: JasperReports 7.0.8 (núcleo, PDF y fuentes), BOM Jackson 2.22.4; configuración JPMS en `module-info.java`.

## Evidencia y límites de verificación

**Reportado por André en el PR #9**:
- `.\\mvnw.cmd clean verify` en Windows: 193 pruebas, 0 fallos.
- Unitarias e integración con PostgreSQL local desechable: 174 pruebas, 0 fallos.
- Las cuatro pruebas `InformesT08IT` comparan el contenido y filtros con consultas SQL; el código incluye pruebas de motor PDF, fuente, parámetros, vistas y fallback gráfico.

**Pendiente de validación manual y no declarado como aprobado**:
- Prueba desde `Launcher` contra datos de prueba mediante controles reales.
- Capturas y muestras legibles de los tres PDF generados.
- Verificación desde el paquete de aplicación/instalador.
- Suite completa sobre `develop` ya fusionado con F2 (rama G fue construida antes de F2).

Ninguna prueba de escritura debe ejecutarse contra Supabase compartido. No atribuir validez clínica ni legal a los documentos. El nombre del producto «Flevia» se integra en una etapa visual posterior; esta implementación conserva «RedDonantes» como nombre provisional.

## Decisiones pendientes

- El informe usa la misma regla que Inventario: aviso «Por vencer» de 2 días para plaquetas, 7 para glóbulos rojos y 30 para plasma. El rango sugerido va desde hoy hasta el último día de aviso del componente filtrado, o hasta hoy + 30 si no se filtra.
- El carnet solo se emite para donantes activos.
- JasperReports y otros módulos automáticos requieren evaluar el empaquetado de Windows por separado; `jlink` directo puede requerir adaptación.
