package ni.edu.uam.reddonantes.informes;

import ni.edu.uam.reddonantes.informes.MarcaInformes.Imagen;
import ni.edu.uam.reddonantes.informes.MarcaInformes.Origen;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarcaInformesTest {

    private static final Duration PLAZO = Duration.ofSeconds(2);

    @Test
    void sinUrlUsaLaCopiaLocalEmpaquetada() {
        Imagen imagen = new MarcaInformes(null, PLAZO).obtener();
        assertEquals(Origen.LOCAL, imagen.origen());
        assertTrue(MarcaInformes.esImagen(imagen.datos()));
        assertEquals(Origen.LOCAL, new MarcaInformes("   ", PLAZO).obtener().origen());
    }

    @Test
    void usaLaImagenPublicaCuandoResponde() throws Exception {
        byte[] png = MarcaInformes.copiaLocal().clone();
        try (ServidorImagenFalso servidor = new ServidorImagenFalso()) {
            servidor.responder("/marca.png", "image/png", png);
            Imagen imagen = new MarcaInformes(servidor.url("/marca.png"), PLAZO).obtener();
            assertEquals(Origen.REMOTA, imagen.origen());
            assertArrayEquals(png, imagen.datos());
        }
    }

    @Test
    void vuelveALaCopiaLocalSiLaUrlFallaONoEsImagen() throws Exception {
        try (ServidorImagenFalso servidor = new ServidorImagenFalso()) {
            servidor.responder("/pagina.html", "text/html", "<html>no es una imagen</html>".getBytes(StandardCharsets.UTF_8));
            servidor.responder("/enorme.png", "image/png", new byte[600 * 1024]);
            for (String url : new String[]{servidor.url("/no-existe.png"), servidor.url("/pagina.html"),
                    servidor.url("/enorme.png"), "ftp://127.0.0.1/marca.png", "no es una url"}) {
                assertEquals(Origen.LOCAL, new MarcaInformes(url, PLAZO).obtener().origen(), url);
            }
            String caida = servidor.url("/marca.png");
            servidor.cerrar();
            assertEquals(Origen.LOCAL, new MarcaInformes(caida, PLAZO).obtener().origen());
        }
    }
}
