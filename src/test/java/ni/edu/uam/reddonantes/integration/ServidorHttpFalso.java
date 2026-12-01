package ni.edu.uam.reddonantes.integration;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

// Servidor HTTP mínimo en 127.0.0.1 para probar los clientes REST sin Internet. Anota la línea de cada petición
// («GET /ruta?consulta HTTP/1.1») y responde lo que indique la prueba. Una respuesta null deja la conexión
// abierta sin contestar, para provocar un tiempo agotado.
final class ServidorHttpFalso implements AutoCloseable {
    final List<String> peticiones = new CopyOnWriteArrayList<>();
    private final ServerSocket servidor;
    private final Function<String, String> respuestas;

    ServidorHttpFalso(Function<String, String> respuestas) throws IOException {
        this.respuestas = respuestas;
        this.servidor = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread aceptar = new Thread(this::aceptar, "servidor-http-falso");
        aceptar.setDaemon(true);
        aceptar.start();
    }

    URI uri(String ruta) {
        return URI.create("http://127.0.0.1:" + servidor.getLocalPort() + ruta);
    }

    // Lo que va después de «GET » en la petición número indice: la ruta con su consulta, tal como llegó.
    String destino(int indice) {
        return peticiones.get(indice).split(" ")[1];
    }

    static String json(int estado, String cuerpo) {
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        return "HTTP/1.1 " + estado + " Estado\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Connection: close\r\n\r\n" + cuerpo;
    }

    // Anuncia más bytes de los que envía y cierra: una respuesta cortada a la mitad.
    static String incompleta(String cuerpo) {
        return "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: "
                + (cuerpo.getBytes(StandardCharsets.UTF_8).length + 500) + "\r\nConnection: close\r\n\r\n" + cuerpo;
    }

    private void aceptar() {
        while (!servidor.isClosed()) {
            try {
                Socket conexion = servidor.accept();
                Thread atender = new Thread(() -> atender(conexion), "servidor-http-falso-conexion");
                atender.setDaemon(true);
                atender.start();
            } catch (IOException cerrado) {
                return;
            }
        }
    }

    private void atender(Socket conexion) {
        try (conexion) {
            BufferedReader lector = new BufferedReader(new InputStreamReader(conexion.getInputStream(),
                    StandardCharsets.UTF_8));
            String linea = lector.readLine();
            if (linea == null) {
                return;
            }
            // Las cabeceras terminan con una línea vacía; un GET no trae cuerpo.
            String cabecera;
            do {
                cabecera = lector.readLine();
            } while (cabecera != null && !cabecera.isEmpty());
            peticiones.add(linea);
            String respuesta = respuestas.apply(linea.split(" ")[1]);
            if (respuesta == null) {
                while (!servidor.isClosed()) {
                    Thread.sleep(50);
                }
                return;
            }
            OutputStream salida = conexion.getOutputStream();
            salida.write(respuesta.getBytes(StandardCharsets.UTF_8));
            salida.flush();
        } catch (IOException | InterruptedException e) {
            // La prueba ya terminó o el cliente cerró la conexión.
        }
    }

    @Override
    public void close() throws IOException {
        servidor.close();
    }

    // Un puerto en el que nadie escucha: la conexión se rechaza.
    static URI sinServidor(String ruta) throws IOException {
        int puerto;
        try (ServerSocket libre = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            puerto = libre.getLocalPort();
        }
        return URI.create("http://127.0.0.1:" + puerto + ruta);
    }
}
