package ni.edu.uam.reddonantes.informes;

import net.sf.jasperreports.engine.JasperPrint;
import ni.edu.uam.reddonantes.informes.MotorInformes.Plantilla;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Prueba las tres plantillas con filas armadas a mano: cada parámetro cambia lo que se imprime.
class MotorInformesTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);
    private static final MotorInformes MOTOR = new MotorInformes(new MarcaInformes(null, Duration.ofSeconds(1)));

    @Test
    void elCarnetImprimeSoloAlDonanteDelParametroYCabeEnUnaTarjeta() {
        List<FilaCarnet> filas = List.of(
                new FilaCarnet(6L, "Ana Prueba Ficticia", "001-010190-0001B", "A+", "León"),
                new FilaCarnet(7L, "María José Pérez Ñurinda", "001-150390-0001A", "O−", "Managua"));

        JasperPrint carnet = MOTOR.llenar(Plantilla.CARNET, Map.of("P_ID_DONANTE", 7L, "P_FECHA_EMISION", HOY), filas);
        String texto = TextoInforme.unido(carnet);
        assertEquals(1, carnet.getPages().size());
        assertEquals(243, carnet.getPageWidth());
        assertEquals(153, carnet.getPageHeight());
        assertTrue(texto.contains("María José Pérez Ñurinda"));
        assertTrue(texto.contains("O−"));
        assertTrue(texto.contains("001-150390-0001A"));
        assertTrue(texto.contains("Managua"));
        assertTrue(texto.contains("01/12/2026"));
        assertFalse(texto.contains("Ana Prueba Ficticia"));
        assertEquals(1, TextoInforme.imagenes(carnet.getPages().get(0)));

        String otro = TextoInforme.unido(MOTOR.llenar(Plantilla.CARNET,
                Map.of("P_ID_DONANTE", 6L, "P_FECHA_EMISION", HOY), filas));
        assertTrue(otro.contains("Ana Prueba Ficticia"));
        assertFalse(otro.contains("Ñurinda"));

        String inexistente = TextoInforme.unido(MOTOR.llenar(Plantilla.CARNET,
                Map.of("P_ID_DONANTE", 99L, "P_FECHA_EMISION", HOY), filas));
        assertEquals("No se encontró el donante N.º 99.", inexistente);
    }

    @Test
    void precompilarDejaLasPlantillasListasParaCualquierInstancia() {
        MotorInformes.precompilar();
        MotorInformes.precompilar();
        MotorInformes otro = new MotorInformes(new MarcaInformes(null, Duration.ofSeconds(1)));
        JasperPrint carnet = otro.llenar(Plantilla.CARNET, Map.of("P_ID_DONANTE", 99L, "P_FECHA_EMISION", HOY),
                List.of(new FilaCarnet(6L, "Ana Prueba Ficticia", "001-010190-0001B", "A+", "León")));
        assertEquals("No se encontró el donante N.º 99.", TextoInforme.unido(carnet));
    }

    @Test
    void laConstanciaUsaElIdDelParametroYNoConfundeLaFechaDeDonacionConLaDeEmision() {
        List<FilaConstancia> filas = List.of(
                new FilaConstancia(11L, LocalDate.of(2026, 8, 20), "Ana Prueba Ficticia", "001-010190-0001B", "A+",
                        "Sin campaña", "Plasma (U-010)", 1, null),
                new FilaConstancia(12L, LocalDate.of(2026, 11, 28), "María José Pérez Ñurinda", "001-150390-0001A",
                        "O−", "Jornada León", "Glóbulos rojos (U-012), Plasma (U-013)", 2, "Sin incidentes"));

        List<String> doce = TextoInforme.todo(MOTOR.llenar(Plantilla.CONSTANCIA, parametrosConstancia(12L), filas));
        assertTrue(doce.contains("12"));
        assertTrue(doce.get(doce.indexOf("Fecha de donación") + 1).equals("28/11/2026"));
        assertTrue(doce.get(doce.indexOf("Fecha de emisión") + 1).equals("01/12/2026"));
        assertTrue(doce.contains("2 · Glóbulos rojos (U-012), Plasma (U-013)"));
        assertTrue(doce.contains("Jornada León"));
        assertTrue(String.join("\n", doce).contains("realizó una donación de sangre el 28/11/2026"));
        assertFalse(String.join("\n", doce).contains("Ana Prueba Ficticia"));

        List<String> once = TextoInforme.todo(MOTOR.llenar(Plantilla.CONSTANCIA, parametrosConstancia(11L), filas));
        assertTrue(once.contains("11"));
        assertTrue(once.get(once.indexOf("Fecha de donación") + 1).equals("20/08/2026"));
        assertTrue(once.contains("Sin campaña"));
        assertTrue(once.contains("Sin observaciones"));
        assertFalse(String.join("\n", once).contains("Ñurinda"));

        assertEquals("No se encontró la donación N.º 99.", TextoInforme.unido(
                MOTOR.llenar(Plantilla.CONSTANCIA, parametrosConstancia(99L), filas)));
        assertEquals("No se encontró la donación N.º -5.", TextoInforme.unido(
                MOTOR.llenar(Plantilla.CONSTANCIA, parametrosConstancia(-5L), filas)));
    }

    @Test
    void elInventarioAplicaRangoComponenteYGrupoYCuadraLosSubtotales() {
        List<FilaUnidadInforme> filas = List.of(
                fila(1, "Glóbulos rojos", "O−", -2),
                fila(2, "Glóbulos rojos", "O−", 0),
                fila(3, "Glóbulos rojos", "AB+", 3),
                fila(4, "Glóbulos rojos", "O−", 9),
                fila(5, "Plasma", "O−", 1),
                fila(6, "Plasma", "O−", 8),
                fila(7, "Plaquetas", "AB+", 2));

        List<String> todo = TextoInforme.todo(MOTOR.llenar(Plantilla.INVENTARIO,
                parametrosInventario(HOY.minusDays(5), HOY.plusDays(7), null, null), filas));
        assertEquals(List.of("U-001", "U-002", "U-003", "U-005", "U-007"), codigos(todo));
        assertTrue(todo.contains("Vencimiento del 26/11/2026 al 08/12/2026   ·   Componente: Todos   ·   Grupo: Todos"));
        assertTrue(todo.contains("Subtotal Glóbulos rojos: 3 unidades · 2 elegibles · 2 por vencer · 1 vencida"));
        assertTrue(todo.contains("Subtotal Plasma: 1 unidad · 1 elegible · 1 por vencer · 0 vencidas"));
        assertTrue(todo.contains("Total: 5 unidades disponibles"));
        assertTrue(todo.contains("4 elegibles · 4 por vencer · 1 vencida sin descartar"));
        assertTrue(todo.contains("Vencida hace 2 días"));
        assertTrue(todo.contains("Vence hoy"));
        assertTrue(todo.contains("1 día"));

        List<String> plasma = TextoInforme.todo(MOTOR.llenar(Plantilla.INVENTARIO,
                parametrosInventario(HOY, HOY.plusDays(30), "Plasma", null), filas));
        assertEquals(List.of("U-005", "U-006"), codigos(plasma));
        assertTrue(plasma.contains("Total: 2 unidades disponibles"));

        List<String> grupo = TextoInforme.todo(MOTOR.llenar(Plantilla.INVENTARIO,
                parametrosInventario(HOY.minusDays(30), HOY.plusDays(30), null, "AB+"), filas));
        assertEquals(List.of("U-003", "U-007"), codigos(grupo));
        assertTrue(grupo.contains("Vencimiento del 01/11/2026 al 31/12/2026   ·   Componente: Todos   ·   Grupo: AB+"));
    }

    @Test
    void unInventarioSinFilasImprimeLosCriteriosYElAvisoDeEstadoVacio() {
        JasperPrint vacio = MOTOR.llenar(Plantilla.INVENTARIO,
                parametrosInventario(HOY, HOY.plusDays(7), "Plasma", "B+"), List.of());
        List<String> texto = TextoInforme.todo(vacio);
        assertEquals(1, vacio.getPages().size());
        assertTrue(texto.contains("Vencimiento del 01/12/2026 al 08/12/2026   ·   Componente: Plasma   ·   Grupo: B+"));
        assertTrue(texto.contains("No hay unidades disponibles que venzan en el rango y con los filtros elegidos."));
        assertTrue(texto.contains("Total: 0 unidades disponibles"));
        assertFalse(texto.contains("Unidad"), "Sin filas no se imprime el encabezado de columnas");
        assertFalse(texto.stream().anyMatch(linea -> linea.startsWith("Subtotal")));
    }

    @Test
    void unInventarioLargoRepiteElEncabezadoYNumeraLasPaginas() {
        List<FilaUnidadInforme> filas = new ArrayList<>();
        for (int id = 1; id <= 120; id++) {
            filas.add(fila(id, id <= 60 ? "Glóbulos rojos" : "Plasma", "O+", id % 8));
        }
        JasperPrint largo = MOTOR.llenar(Plantilla.INVENTARIO,
                parametrosInventario(HOY, HOY.plusDays(7), null, null), filas);
        int paginas = largo.getPages().size();
        assertTrue(paginas >= 3, "120 filas ocupan más de dos páginas");
        for (int indice = 0; indice < paginas; indice++) {
            List<String> pagina = TextoInforme.pagina(largo, indice);
            assertTrue(pagina.contains("Página " + (indice + 1) + " de"));
            assertTrue(pagina.contains(" " + paginas));
            assertTrue(pagina.contains("Vencimiento"), "Encabezado de columnas en la página " + (indice + 1));
        }
        assertEquals(120, codigos(TextoInforme.todo(largo)).size());
        assertTrue(TextoInforme.todo(largo).contains("Total: 120 unidades disponibles"));
    }

    @Test
    void elPdfExportadoEsValidoYLlevaLaFuenteIncrustada() {
        byte[] pdf = MOTOR.generarPdf(Plantilla.INVENTARIO,
                parametrosInventario(HOY, HOY.plusDays(7), null, "O−"), List.of(fila(1, "Plasma", "O−", 2)));
        assertTrue(TextoInforme.esPdfConDejaVu(pdf));
        byte[] carnet = MOTOR.generarPdf(Plantilla.CARNET, Map.of("P_ID_DONANTE", 1L, "P_FECHA_EMISION", HOY),
                List.of(new FilaCarnet(1L, "Ana", "001-010190-0001B", "AB−", "León")));
        assertTrue(TextoInforme.esPdfConDejaVu(carnet));
        assertTrue(new String(carnet, StandardCharsets.ISO_8859_1).contains("/MediaBox[0 0 243 153]"));
    }

    @Test
    void conUnaImagenRemotaInaccesibleElInformeSaleConLaCopiaLocal() throws Exception {
        try (ServidorImagenFalso servidor = new ServidorImagenFalso()) {
            String url = servidor.url("/no-existe.png");
            servidor.cerrar();
            MotorInformes motor = new MotorInformes(new MarcaInformes(url, Duration.ofSeconds(2)));
            JasperPrint carnet = motor.llenar(Plantilla.CARNET, Map.of("P_ID_DONANTE", 1L, "P_FECHA_EMISION", HOY),
                    List.of(new FilaCarnet(1L, "Ana", "001-010190-0001B", "AB−", "León")));
            assertEquals(1, TextoInforme.imagenes(carnet.getPages().get(0)));
        }
    }

    private static List<String> codigos(List<String> texto) {
        return texto.stream().filter(linea -> linea.matches("U-\\d{3}")).toList();
    }

    private static Map<String, Object> parametrosConstancia(Long id) {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("P_ID_DONACION", id);
        parametros.put("P_FECHA_EMISION", HOY);
        return parametros;
    }

    private static Map<String, Object> parametrosInventario(LocalDate desde, LocalDate hasta, String componente,
                                                            String grupo) {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("P_FECHA_INICIO", desde);
        parametros.put("P_FECHA_FIN", hasta);
        parametros.put("P_COMPONENTE", componente);
        parametros.put("P_GRUPO", grupo);
        parametros.put("P_FECHA_CORTE", HOY);
        parametros.put("P_AVISO_POR_VENCER", "plaquetas 2 días, glóbulos rojos 7, plasma 30");
        parametros.put("P_GENERADO_EN", LocalDateTime.of(2026, 12, 1, 15, 30));
        return parametros;
    }

    private static FilaUnidadInforme fila(long id, String componente, String grupo, int dias) {
        boolean vencida = dias < 0;
        boolean porVencer = dias >= 0 && dias <= 7;
        return new FilaUnidadInforme(id, "U-%03d".formatted(id), componente, grupo, HOY.plusDays(dias), dias,
                vencida ? "Vencida" : porVencer ? "Por vencer" : "Vigente", vencida, porVencer, !vencida);
    }
}
