/*
 * BiblioHouse - Un gestor de biblioteca personal.
 * Copyright (C) 2026 Fernando Lago Dávila
 *
 * Este programa es software libre: usted puede redistribuirlo y/o modificarlo
 * bajo los términos de la Licencia Pública General de GNU tal como se publica
 * por la Free Software Foundation, ya sea la versión 3 de la Licencia, o
 * (a su opción) cualquier versión posterior.
 *
 * Este programa se distribuye con la esperanza de que sea útil, pero
 * SIN NINGUNA GARANTÍA; sin siquiera la garantía implícita de
 * COMERCIABILIDAD o APTITUD PARA UN PROPÓSITO PARTICULAR. Vea la
 * Licencia Pública General de GNU para más detalles.
 *
 * Usted debería haber recibido una copia de la Licencia Pública General de GNU
 * junto con este programa. Si no es así, vea <https://www.gnu.org/licenses/>.
 */
package com.bibliohouse.utils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Servidor HTTP local ultra ligero en loopback (127.0.0.1) basado
 * exclusivamente en las clases estándar de sockets de {@code java.base}.
 * 
 * Transmite archivos EPUB al visor WebView por bloques de 64 KB (streaming),
 * eliminando la necesidad de leer archivos de decenas de megabytes en memoria o
 * convertirlos a Base64 en el hilo de interfaz gráfica de JavaFX.
 * 
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class EpubStreamServer {

    private static final Logger LOGGER = Logger.getLogger(EpubStreamServer.class.getName());
    private static final int BUFFER_SIZE = 65536;
    private static final int MAX_CONEXIONES = 4;
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();

    private final File archivo;
    private ServerSocket serverSocket;
    private Thread listenerThread;
    private volatile boolean running = false;
    private int port;

    /**
     * Ruta secreta aleatoria. Sin ella el servidor responde 404, de modo que
     * otras páginas web abiertas en el equipo no pueden leer el libro aunque
     * descubran el puerto (la cabecera CORS abierta es necesaria para el
     * visor, pero sin el token no sirve de nada).
     */
    private final String token;

    /**
     * Pool acotado de hilos para atender peticiones (en vez de un hilo nuevo
     * por conexión sin límite).
     */
    private java.util.concurrent.ExecutorService workers;

    /**
     * Construye una nueva instancia del servidor de streaming para el archivo
     * EPUB indicado.
     *
     * @param archivo Archivo EPUB existente en el sistema de archivos local.
     * @throws IllegalArgumentException Si el archivo es nulo o no existe.
     */
    public EpubStreamServer(File archivo) {
        if (archivo == null || !archivo.exists()) {
            throw new IllegalArgumentException("El archivo EPUB no existe o es nulo");
        }
        this.archivo = archivo;
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        this.token = java.util.HexFormat.of().formatHex(bytes);
    }

    /**
     * Inicia el servidor HTTP local asignando automáticamente un puerto libre
     * en 127.0.0.1.
     *
     * @return La URL HTTP local para acceder al recurso (ej.:
     * http://127.0.0.1:54321/book.epub).
     * @throws IOException Si ocurre un fallo al abrir el ServerSocket.
     */
    public synchronized String start() throws IOException {
        if (running && serverSocket != null && !serverSocket.isClosed()) {
            return getUrl();
        }

        serverSocket = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
        this.port = serverSocket.getLocalPort();
        this.running = true;
        workers = java.util.concurrent.Executors.newFixedThreadPool(MAX_CONEXIONES, r -> {
            Thread t = new Thread(r, "epub-stream-client");
            t.setDaemon(true);
            return t;
        });

        listenerThread = new Thread(this::listenLoop, "epub-stream-server");
        listenerThread.setDaemon(true);
        listenerThread.start();

        LOGGER.log(Level.FINE, "Servidor de streaming EPUB iniciado en el puerto {0}", port);
        return getUrl();
    }

    private void listenLoop() {
        while (running && serverSocket != null && !serverSocket.isClosed()) {
            try {
                Socket client = serverSocket.accept();
                client.setSoTimeout(15000);
                workers.execute(() -> handleClient(client));
            } catch (java.util.concurrent.RejectedExecutionException e) {
                break;
            } catch (IOException e) {
                // Socket cerrado intencionadamente al detener el servidor
                break;
            }
        }
    }

    private void handleClient(Socket client) {
        try (client;
                InputStream in = client.getInputStream(); OutputStream out = client.getOutputStream()) {

            String requestLine = leerLineaPeticion(new BufferedInputStream(in, 1024), client);
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }
            // Una vez leídas las cabeceras, el envío del libro usa el timeout normal
            client.setSoTimeout(15000);

            // Formato esperado: "GET /<token>/book.epub HTTP/1.1"
            String[] partes = requestLine.split(" ");
            String ruta = partes.length >= 2 ? partes[1] : "";
            String metodo = partes[0];
            if (!rutaValida(ruta) || !(metodo.equals("GET") || metodo.equals("HEAD"))) {
                out.write(("HTTP/1.1 404 Not Found\r\n"
                        + "Content-Length: 0\r\n"
                        + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
                return;
            }

            long length = archivo.length();
            String responseHeaders = "HTTP/1.1 200 OK\r\n"
                    + "Content-Type: application/epub+zip\r\n"
                    + "Content-Length: " + length + "\r\n"
                    + "Access-Control-Allow-Origin: *\r\n"
                    + "Cache-Control: no-store\r\n"
                    + "Connection: close\r\n\r\n";

            out.write(responseHeaders.getBytes(StandardCharsets.UTF_8));

            if (!metodo.equals("HEAD")) {
                try (InputStream fis = new BufferedInputStream(new FileInputStream(archivo))) {
                    byte[] buffer = new byte[BUFFER_SIZE];
                    int bytesRead;
                    while ((bytesRead = fis.read(buffer)) != -1) {
                        out.write(buffer, 0, bytesRead);
                    }
                    out.flush();
                }
            }
        } catch (Exception ignored) {
            // Desconexión normal del navegador o cierre prematuro
        }
    }

    /**
     * Tamaño máximo de la petición (línea inicial + cabeceras) y tiempo máximo
     * para recibirla: una conexión lenta o una línea interminable no pueden
     * agotar memoria ni bloquear los hilos del servidor.
     */
    static final int MAX_BYTES_CABECERAS = 8 * 1024;
    private static final long PLAZO_CABECERAS_MS = 5000;

    /**
     * Lee la petición HTTP hasta la línea en blanco con límites de tamaño y
     * tiempo, y devuelve su primera línea.
     *
     * @return Primera línea, o null si la petición no es válida.
     */
    static String leerLineaPeticion(InputStream in, Socket client) throws IOException {
        long limite = System.currentTimeMillis() + PLAZO_CABECERAS_MS;
        if (client != null) {
            client.setSoTimeout((int) PLAZO_CABECERAS_MS);
        }
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        int previo3 = -1;
        int previo2 = -1;
        int previo1 = -1;
        int b;
        while ((b = in.read()) != -1) {
            buffer.write(b);
            if (buffer.size() > MAX_BYTES_CABECERAS || System.currentTimeMillis() > limite) {
                return null;
            }
            if (previo3 == '\r' && previo2 == '\n' && previo1 == '\r' && b == '\n') {
                String peticion = buffer.toString(StandardCharsets.ISO_8859_1);
                int fin = peticion.indexOf("\r\n");
                return fin >= 0 ? peticion.substring(0, fin) : null;
            }
            previo3 = previo2;
            previo2 = previo1;
            previo1 = b;
        }
        return null;
    }

    /**
     * Compara la ruta pedida con la ruta secreta en tiempo constante.
     */
    private boolean rutaValida(String ruta) {
        byte[] esperada = ("/" + token + "/book.epub").getBytes(StandardCharsets.UTF_8);
        return java.security.MessageDigest.isEqual(esperada, ruta.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Detiene el servidor y cierra el socket local.
     */
    public synchronized void stop() {
        running = false;
        if (workers != null) {
            workers.shutdownNow();
        }
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * Devuelve la URL local bajo la cual se está transmitiendo el archivo.
     *
     * @return URL HTTP con puerto dinámico.
     */
    public String getUrl() {
        return "http://127.0.0.1:" + port + "/" + token + "/book.epub";
    }

    /**
     * Obtiene el puerto TCP local efímero asignado por el sistema operativo.
     *
     * @return Número de puerto local.
     */
    public int getPort() {
        return port;
    }

    /**
     * Comprueba si el servidor HTTP local se encuentra actualmente en ejecución
     * y aceptando conexiones.
     *
     * @return {@code true} si el socket del servidor está abierto y activo;
     * {@code false} en caso contrario.
     */
    public boolean isRunning() {
        return running && serverSocket != null && !serverSocket.isClosed();
    }
}
