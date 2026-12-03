package ni.edu.uam.reddonantes.informes;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public final class RenderizadorPdf {

    public static final float ESCALA_RENDER = 2f;

    private RenderizadorPdf() {
    }

    public static Pagina renderizar(byte[] pdf, int indice) throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            int total = documento.getNumberOfPages();
            if (indice < 0 || indice >= total) {
                throw new IOException("El PDF no contiene la página solicitada.");
            }
            BufferedImage imagen = new PDFRenderer(documento).renderImage(indice, ESCALA_RENDER);
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            try (var salida = new MemoryCacheImageOutputStream(png)) {
                if (!ImageIO.write(imagen, "png", salida)) {
                    throw new IOException("No se pudo codificar la página del PDF.");
                }
            }
            return new Pagina(total, png.toByteArray());
        }
    }

    public record Pagina(int total, byte[] png) {
    }
}
