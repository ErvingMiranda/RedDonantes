package ni.edu.uam.reddonantes.informes;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Servidor HTTP mínimo en 127.0.0.1 que sirve bytes por ruta (PNG, HTML…), para probar la imagen de marca sin
// Internet. Una ruta sin respuesta registrada contesta 404.
final class ServidorImagenFalso implements AutoCloseable {

    private final ServerSocket servidor;
    private final Map<String, Respuesta> respuestas = new ConcurrentHashMap<>();

    ServidorImagenFalso() throws IOException {
        servidor = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread aceptar = new Thread(this::aceptar, "servidor-imagen-falso");
        aceptar.setDaemon(true);
        aceptar.start();
    }

    void responder(String ruta, String tipo, byte[] cuerpo) {
        respuestas.put(ruta, new Respuesta(tipo, cuerpo));
    }

    String url(String ruta) {
        return "http://127.0.0.1:" + servidor.getLocalPort() + ruta;
    }

    void cerrar() throws IOException {
        servidor.close();
    }

    private void aceptar() {
        while (!servidor.isClosed()) {
            try (Socket conexion = servidor.accept()) {
                atender(conexion);
            } catch (IOException e) {
                // El servidor se cerró o el cliente cortó la conexión.
            }
        }
    }

    private void atender(Socket conexion) throws IOException {
        InputStream entrada = conexion.getInputStream();
        StringBuilder cabecera = new StringBuilder();
        while (!cabecera.toString().endsWith("\r\n\r\n")) {
            int leido = entrada.read();
            if (leido < 0) {
                return;
            }
            cabecera.append((char) leido);
        }
        String ruta = cabecera.toString().split(" ")[1];
        Respuesta respuesta = respuestas.get(ruta);
        OutputStream salida = conexion.getOutputStream();
        if (respuesta == null) {
            salida.write("HTTP/1.1 404 No encontrado\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
        } else {
            salida.write(("HTTP/1.1 200 OK\r\nContent-Type: " + respuesta.tipo() + "\r\nContent-Length: "
                    + respuesta.cuerpo().length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            salida.write(respuesta.cuerpo());
        }
        salida.flush();
    }

    @Override
    public void close() throws IOException {
        servidor.close();
    }

    private record Respuesta(String tipo, byte[] cuerpo) {
    }
}
