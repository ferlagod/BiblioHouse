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

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javafx.concurrent.Task;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.scene.image.WritableImage;
import javafx.util.Duration;

/**
 * Clase para cargar imágenes de forma asíncrona con caché multinivel.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public class ImageLoader {

    private static String cacheDir = null;
    /**
     * Pool reducido para no saturar la E/S. Hilos daemon: una descarga lenta
     * nunca debe impedir que la aplicación termine.
     */
    private static final ExecutorService executor = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r, "ImageLoader");
        t.setDaemon(true);
        return t;
    });
    /**
     * Clave de propiedad del ImageView con la imagen que debe mostrar. Cada
     * carga nueva la sobrescribe, de modo que los resultados de cargas
     * anteriores que lleguen tarde se descartan.
     */
    private static final String CLAVE_DESTINO = "target_image_key";
    private static final String CLAVE_SKELETON = "skeleton_anim";
    private static final String CLAVE_FUNDIDO = "fade_in_anim";
    /** Duración del fundido con el que aparece una portada recién cargada. */
    private static final Duration DURACION_FUNDIDO = Duration.millis(220);
    /**
     * Gris semitransparente del marcador de carga: se ve bien tanto sobre
     * fondos claros como oscuros sin depender del tema activo.
     */
    private static final int COLOR_SKELETON = 0x38909090;
    private static final Map<String, WritableImage> placeholders = new java.util.concurrent.ConcurrentHashMap<>();
    private static final String DEFAULT_IMAGE_PATH = "/resources/default_cover.jpg";
    private static final int MAX_CACHE_SIZE = 150; // Aumentado para evitar evictions al scrollear bibliotecas grandes

    public static final int MAX_COVER_WIDTH = 600;
    public static final int MAX_COVER_HEIGHT = 900;
    public static final float JPEG_COMPRESSION_QUALITY = 0.85f;
    /**
     * Tamaño máximo de una portada descargada (15 MB). Protege la memoria
     * frente a URLs que devuelvan archivos enormes.
     */
    private static final int MAX_DESCARGA_BYTES = 15 * 1024 * 1024;
    private static final java.util.logging.Logger LOGGER = java.util.logging.Logger.getLogger(ImageLoader.class.getName());

    // Caché en memoria (LRU) — envuelta en synchronizedMap para acceso seguro
    // desde el hilo FX y el ExecutorService simultáneamente.
    private static final Map<String, Image> memoryCache = java.util.Collections.synchronizedMap(
            new LinkedHashMap<>(MAX_CACHE_SIZE, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > MAX_CACHE_SIZE;
        }
    }
    );

    /**
     * Carga la imagen por defecto en el ImageView especificado, escalándola al
     * tamaño indicado. Utiliza una caché en memoria para evitar recargar la
     * misma imagen con las mismas dimensiones.
     *
     * @param target ImageView donde se cargará la imagen.
     * @param w Ancho deseado para la imagen
     */
    private static void loadDefault(ImageView target, double w, double h) {
        target.setImage(imagenPorDefecto(w, h));
    }

    /**
     * Devuelve la portada por defecto escalada al tamaño indicado, desde la
     * caché en memoria si ya se cargó antes.
     *
     * @return La imagen, o {@code null} si el recurso no está disponible.
     */
    private static Image imagenPorDefecto(double w, double h) {
        try {
            URL defaultUrl = ImageLoader.class.getResource(DEFAULT_IMAGE_PATH);
            if (defaultUrl == null) {
                return null;
            }
            String memoryKey = "DEFAULT_" + w + "x" + h;
            Image img = memoryCache.get(memoryKey);
            if (img == null) {
                img = new Image(defaultUrl.toExternalForm(), w > 0 ? w : 0, h > 0 ? h : 0, true, true, false);
                memoryCache.put(memoryKey, img);
            }
            return img;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Indica si el ImageView sigue esperando la imagen con esa clave (no se ha
     * pedido otra entretanto, p. ej. al reciclar una celda de tabla).
     */
    private static boolean esVigente(ImageView target, String memoryKey) {
        return memoryKey.equals(target.getProperties().get(CLAVE_DESTINO));
    }

    /**
     * Calcula la clave de caché en memoria. Para archivos locales incluye la
     * fecha de modificación, de forma que al reemplazar una portada en la
     * misma ruta (p. ej. {@code covers/<id>.jpg}) se muestre la nueva y no la
     * que quedó en caché.
     */
    private static String claveMemoria(String urlOrPath, double w, double h) {
        String base = urlOrPath + "_" + w + "x" + h;
        if (isValidUrl(urlOrPath)) {
            return base;
        }
        File local = resolverArchivoLocal(urlOrPath);
        return local != null ? base + "@" + local.lastModified() : base;
    }

    /**
     * Establece el directorio donde se almacenarán las imágenes en caché. Si el
     * directorio no existe, lo crea automáticamente.
     *
     * @param path Ruta del directorio donde se guardará la caché.
     */
    public static void setCacheDir(String path) {
        cacheDir = path;
        File dir = new File(cacheDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }

    /**
     * Pre-carga la imagen por defecto en la caché de memoria. Llamado durante
     * el splash screen para que la primera vista de libros no tenga que cargar
     * la imagen desde disco.
     */
    public static void preloadDefaultCover() {
        try {
            URL defaultUrl = ImageLoader.class.getResource(DEFAULT_IMAGE_PATH);
            if (defaultUrl != null) {
                String uri = defaultUrl.toExternalForm();
                // Pre-cargar en los tamaños más comunes (tarjetas y edición)
                for (String key : new String[]{"DEFAULT_150.0x220.0", "DEFAULT_300.0x450.0"}) {
                    if (!memoryCache.containsKey(key)) {
                        double w = key.contains("150") ? 150 : 300;
                        double h = key.contains("220") ? 220 : 450;
                        Image img = new Image(uri, w, h, true, true, false);
                        memoryCache.put(key, img);
                    }
                }
            }
        } catch (Exception ignored) {
            // No crítico: se cargará bajo demanda la primera vez que se necesite
        }
    }

    private static final java.net.http.HttpClient HTTP_CLIENT = java.net.http.HttpClient.newBuilder()
            // Las redirecciones se siguen a mano para validar cada destino (SSRF)
            .followRedirects(java.net.http.HttpClient.Redirect.NEVER)
            .connectTimeout(java.time.Duration.ofSeconds(10))
            .build();

    /**
     * Extrae el nombre del archivo de forma agnóstica al sistema operativo,
     * soportando tanto separadores Unix (/) como Windows (\).
     *
     * @param ruta Ruta completa o parcial del archivo.
     * @return Nombre del archivo sin directorios, o cadena vacía si es nulo.
     */
    public static String extraerNombreArchivo(String ruta) {
        if (ruta == null || ruta.isBlank()) {
            return "";
        }
        int lastSlash = Math.max(ruta.lastIndexOf('/'), ruta.lastIndexOf('\\'));
        return (lastSlash >= 0 && lastSlash < ruta.length() - 1) ? ruta.substring(lastSlash + 1) : ruta;
    }

    /**
     * Resuelve un archivo local buscando tanto en la ruta proporcionada como en
     * el directorio de caché de portadas (covers) con múltiples extensiones.
     *
     * @param path Ruta del archivo a buscar.
     * @return El archivo File existente o null si no se encuentra.
     */
    public static File resolverArchivoLocal(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        File f = new File(path);
        if (f.exists() && f.isFile()) {
            return f;
        }
        if (cacheDir != null) {
            String cleanName = extraerNombreArchivo(path);
            if (!cleanName.isBlank()) {
                File enCache = new File(cacheDir, cleanName);
                if (enCache.exists() && enCache.isFile()) {
                    return enCache;
                }
                String baseName = cleanName.contains(".") ? cleanName.substring(0, cleanName.lastIndexOf('.')) : cleanName;
                for (String ext : new String[]{".jpg", ".png", ".jpeg", ".webp"}) {
                    File alternativa = new File(cacheDir, baseName + ext);
                    if (alternativa.exists() && alternativa.isFile()) {
                        return alternativa;
                    }
                }
            }
        }
        return null;
    }

    private static byte[] leerCabecera(File archivo) {
        try (InputStream in = Files.newInputStream(archivo.toPath())) {
            return in.readNBytes(16);
        } catch (IOException e) {
            return new byte[0];
        }
    }

    private static final int MAX_REDIRECCIONES = 5;

    /**
     * Pide una imagen siguiendo como máximo {@link #MAX_REDIRECCIONES}
     * redirecciones. Cada destino debe ser un host público (nunca loopback,
     * red local ni metadatos de la nube) y no se permite pasar de HTTPS a HTTP.
     *
     * @return Respuesta final, o null si algún destino no está permitido.
     */
    private static java.net.http.HttpResponse<java.io.InputStream> enviarConRedireccionesSeguras(java.net.URI uri)
            throws IOException, InterruptedException {
        java.net.URI actual = uri;
        for (int i = 0; i <= MAX_REDIRECCIONES; i++) {
            if (!HttpSeguro.esDestinoPublico(actual)) {
                return null;
            }
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(actual)
                    .timeout(java.time.Duration.ofSeconds(10))
                    .header("User-Agent", "BiblioHouse/" + UpdateChecker.getVersionActual() + " (+https://github.com/ferlagod/BiblioHouse)")
                    .header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                    .GET()
                    .build();
            java.net.http.HttpResponse<java.io.InputStream> response = HTTP_CLIENT.send(request,
                    java.net.http.HttpResponse.BodyHandlers.ofInputStream());
            int codigo = response.statusCode();
            if (codigo < 300 || codigo >= 400 || codigo == 304) {
                return response;
            }
            response.body().close();
            String destino = response.headers().firstValue("Location").orElse(null);
            if (destino == null) {
                return null;
            }
            java.net.URI siguiente = actual.resolve(destino);
            if ("https".equalsIgnoreCase(actual.getScheme()) && !"https".equalsIgnoreCase(siguiente.getScheme())) {
                return null;
            }
            actual = siguiente;
        }
        return null;
    }

    /**
     * Descarga de forma segura y fiable una imagen web a un archivo destino
     * solo desde hosts públicos, con redirecciones validadas y tamaño
     * máximo.
     *
     * @param url URL de la imagen.
     * @param archivoDestino Archivo local donde se guardará.
     * @return true si la descarga fue exitosa y el archivo es válido.
     */
    public static boolean descargarImagenWeb(String url, File archivoDestino) {
        if (!isValidUrl(url) || archivoDestino == null) {
            return false;
        }
        try {
            java.net.http.HttpResponse<java.io.InputStream> response = enviarConRedireccionesSeguras(java.net.URI.create(url));
            if (response == null) {
                return false;
            }
            try (java.io.InputStream cuerpo = response.body()) {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    return false;
                }
                // Solo imágenes: evita guardar páginas de error HTML como portada
                String tipo = response.headers().firstValue("Content-Type").orElse("").toLowerCase(java.util.Locale.ROOT);
                if (!tipo.isEmpty() && !tipo.startsWith("image/") && !tipo.startsWith("application/octet-stream")) {
                    return false;
                }
                long declarado = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                if (declarado > MAX_DESCARGA_BYTES) {
                    return false;
                }
                // Lectura con tope aunque el servidor mienta sobre el tamaño
                byte[] bytes = cuerpo.readNBytes(MAX_DESCARGA_BYTES + 1);
                if (bytes.length > MAX_DESCARGA_BYTES) {
                    return false;
                }
                // Validar que no sea un píxel transparente vacío (< 200 bytes) ni cuerpo corrupto
                if (bytes != null && bytes.length > 200) {
                    File parent = archivoDestino.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    // Nombre temporal único: dos vistas pueden descargar la misma portada a la vez
                    File tmp = new File(archivoDestino.getAbsolutePath() + "." + java.util.UUID.randomUUID() + ".tmp");
                    Files.write(tmp.toPath(), bytes);
                    try {
                        Files.move(tmp.toPath(), archivoDestino.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    } catch (IOException e) {
                        Files.move(tmp.toPath(), archivoDestino.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                    return true;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException ignored) {
            // URL mal formada o error de red: se usará la portada por defecto
        }
        return false;
    }

    /**
     * Carga una imagen de forma asíncrona en un ImageView, aplicando skeleton
     * loading mientras se procesa.Prioriza el uso de la caché en memoria para
 evitar recargas innecesarias.
     *
     * @param urlOrPath Ruta local o URL de la imagen a cargar.
     * @param target ImageView donde se mostrará la imagen.
     * @param w Ancho deseado para la imagen
     * @param h Alto deseado para la imagen
     */
    public static void load(String urlOrPath, ImageView target, double w, double h) {
        if (target == null) {
            return;
        }

        detenerAnimaciones(target);

        if (urlOrPath == null || urlOrPath.isEmpty() || urlOrPath.contains("default_cover")) {
            // Registrar la petición para que una carga anterior aún en curso no la pise
            target.getProperties().put(CLAVE_DESTINO, "DEFAULT");
            loadDefault(target, w, h);
            return;
        }

        // Tamaño de miniatura para la caché si no se especifica
        double loadW = (w > 0) ? w : 110;
        double loadH = (h > 0) ? h : 160;
        String memoryKey = claveMemoria(urlOrPath, loadW, loadH);
        target.getProperties().put(CLAVE_DESTINO, memoryKey);

        // 1. Respuesta instantánea desde caché en memoria (sin fundido: ya se vio antes)
        Image enMemoria = memoryCache.get(memoryKey);
        if (enMemoria != null) {
            target.setImage(enMemoria);
            return;
        }

        // 2. Iniciar skeleton loading mientras se procesa
        startSkeleton(target, loadW, loadH);

        // 3. Determinar si es una imagen web o local
        if (isValidUrl(urlOrPath)) {
            handleWebImage(urlOrPath, target, loadW, loadH, memoryKey);
        } else {
            handleLocalImage(urlOrPath, target, loadW, loadH, memoryKey);
        }
    }

    /**
     * Gestiona la carga de una imagen desde una URL remota. Primero verifica si
     * la imagen está en caché local (disco).
     *
     * @param url URL de la imagen remota.
     * @param target ImageView donde se mostrará la imagen.
     * @param w Ancho deseado para la imagen.
     * @param h Alto deseado para la imagen.
     * @param memoryKey Clave única para identificar la imagen en la caché en
     * memoria.
     */
    private static void handleWebImage(String url, ImageView target, double w, double h, String memoryKey) {
        if (cacheDir == null) {
            loadImageAsync(url, target, w, h, memoryKey);
            return;
        }

        String filename = hashUrl(url);
        File cacheFile = new File(cacheDir, filename);

        if (cacheFile.exists() && cacheFile.length() > 200) {
            handleLocalImage(cacheFile.getAbsolutePath(), target, w, h, memoryKey);
        } else {
            // Descargar en segundo plano con cliente HTTP robusto
            Task<Boolean> downloadTask = new Task<>() {
                @Override
                protected Boolean call() {
                    return descargarImagenWeb(url, cacheFile);
                }

                @Override
                protected void succeeded() {
                    // El ImageView pudo reutilizarse para otro libro durante la descarga
                    if (!esVigente(target, memoryKey)) {
                        return;
                    }
                    if (Boolean.TRUE.equals(getValue()) && cacheFile.exists()) {
                        handleLocalImage(cacheFile.getAbsolutePath(), target, w, h, memoryKey);
                    } else {
                        mostrarPorDefectoConFundido(target, w, h);
                    }
                }

                @Override
                protected void failed() {
                    if (esVigente(target, memoryKey)) {
                        mostrarPorDefectoConFundido(target, w, h);
                    }
                }
            };
            executor.submit(downloadTask);
        }
    }

    /**
     * Gestiona la carga de una imagen desde una ruta local. Si el archivo no
     * existe en la ruta dada ni en la carpeta de portadas, carga la imagen por
     * defecto.
     *
     * @param path Ruta local del archivo de imagen.
     * @param target ImageView donde se mostrará la imagen.
     * @param w Ancho deseado para la imagen.
     * @param h Alto deseado para la imagen.
     * @param memoryKey Clave única para identificar la imagen en la caché en
     * memoria.
     */
    private static void handleLocalImage(String path, ImageView target, double w, double h, String memoryKey) {
        File file = resolverArchivoLocal(path);
        if (file == null || !file.exists() || !file.isFile()) {
            detenerAnimaciones(target);
            loadDefault(target, w, h);
            return;
        }
        loadImageAsync(file.toURI().toString(), target, w, h, memoryKey);
    }

    /**
     * Muestra la portada por defecto con un fundido suave, para que el paso del
     * marcador de carga a la imagen final no sea brusco.
     */
    private static void mostrarPorDefectoConFundido(ImageView target, double w, double h) {
        detenerAnimaciones(target);
        Image img = imagenPorDefecto(w, h);
        if (img == null) {
            target.setImage(null);
        } else {
            mostrarConFundido(target, img);
        }
    }

    /**
     * Sustituye la imagen del ImageView y la hace aparecer con un fundido
     * corto (ease-out).
     */
    private static void mostrarConFundido(ImageView target, Image image) {
        detenerAnimaciones(target);
        target.setImage(image);
        target.setOpacity(0.0);
        FadeTransition ft = new FadeTransition(DURACION_FUNDIDO, target);
        ft.setFromValue(0.0);
        ft.setToValue(1.0);
        ft.setInterpolator(javafx.animation.Interpolator.EASE_OUT);
        ft.setOnFinished(e -> target.getProperties().remove(CLAVE_FUNDIDO));
        target.getProperties().put(CLAVE_FUNDIDO, ft);
        ft.play();
    }

    /**
     * Carga una imagen de forma asíncrona usando el motor nativo de JavaFX, sin
     * bloquear el hilo principal de la aplicación.
     *
     * @param uri URI o ruta de la imagen a cargar.
     * @param target ImageView donde se mostrará la imagen.
     * @param w Ancho deseado para la imagen.
     * @param h Alto deseado para la imagen.
     * @param memoryKey Clave única para almacenar la imagen en la caché en
     * memoria.
     */
    private static void loadImageAsync(String uri, ImageView target, double w, double h, String memoryKey) {
        Image image = new Image(uri, w, h, true, true, true);

        // Caso rápido: la imagen ya estaba lista al crearse (caché del SO)
        if (image.getProgress() >= 1.0 && !image.isError()) {
            detenerAnimaciones(target);
            memoryCache.put(memoryKey, image);
            target.setImage(image);
            return;
        }
        if (image.isError()) {
            mostrarPorDefectoConFundido(target, w, h);
            return;
        }

        // Caso asíncrono. Se escucha también el error: si la decodificación
        // falla, el progreso puede no llegar nunca a 1 y el marcador de carga
        // se quedaría parpadeando indefinidamente.
        java.util.concurrent.atomic.AtomicBoolean resuelta = new java.util.concurrent.atomic.AtomicBoolean(false);
        Runnable alTerminar = () -> {
            if (!resuelta.compareAndSet(false, true)) {
                return;
            }
            if (!image.isError()) {
                memoryCache.put(memoryKey, image);
            }
            if (!esVigente(target, memoryKey)) {
                return;
            }
            if (image.isError()) {
                mostrarPorDefectoConFundido(target, w, h);
            } else {
                mostrarConFundido(target, image);
            }
        };
        Runnable enHiloFx = () -> {
            if (javafx.application.Platform.isFxApplicationThread()) {
                alTerminar.run();
            } else {
                javafx.application.Platform.runLater(alTerminar);
            }
        };
        image.progressProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal.doubleValue() >= 1.0) {
                enHiloFx.run();
            }
        });
        image.errorProperty().addListener((obs, oldVal, newVal) -> {
            if (Boolean.TRUE.equals(newVal)) {
                enHiloFx.run();
            }
        });
        // Por si terminó entre la creación y el registro de los listeners
        if (image.getProgress() >= 1.0 || image.isError()) {
            enHiloFx.run();
        }
    }

    /**
     * Verifica si una cadena es una URL válida (http o https).
     *
     * @param url Cadena a verificar.
     * @return true si la cadena no es nula y comienza con "http://" o
     * "https://", false en caso contrario.
     */
    private static boolean isValidUrl(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }

    /**
     * Genera un hash SHA-256 de una URL y lo devuelve como una cadena
     * hexadecimal, añadiendo la extensión ".png" al final.
     *
     * @param url La URL de la que se generará el hash.
     * @return Cadena hexadecimal del hash SHA-256 de la URL, con extensión
     * ".png".
     */
    private static String hashUrl(String url) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString() + ".png";
        } catch (NoSuchAlgorithmException e) {
            return String.valueOf(url.hashCode()) + ".png";
        }
    }

    /**
     * Guarda una portada de libro localmente en la carpeta de usuario, ya sea
     * descargándola desde una URL o copiándola desde una ruta local.
     *
     * @param urlOrPath URL o ruta local de la portada original.
     * @param idLibro Identificador único del libro, usado como nombre de
     * archivo.
     * @param carpetaUsuario Ruta de la carpeta del usuario donde se guardará la
     * portada.
     * @return Ruta absoluta del archivo de portada guardado localmente, o la
     * ruta original si no se pudo procesar.
     */
    /**
     * Guarda una portada de libro localmente en la carpeta de usuario, ya sea
     * descargándola desde una URL o copiándola desde una ruta local.
     * Redimensiona automáticamente la imagen a un estándar de biblioteca
     * (máximo 600 px de ancho y 900 px de alto, manteniendo el ratio de
     * aspecto) y la guarda comprimida en JPEG con calidad al 85%.
     *
     * @param urlOrPath URL o ruta local de la portada original.
     * @param idLibro Identificador único del libro, usado como nombre de
     * archivo.
     * @param carpetaUsuario Ruta de la carpeta del usuario donde se guardará la
     * portada.
     * @return Ruta absoluta del archivo de portada guardado localmente, o la
     * ruta original si no se pudo procesar.
     */
    public static String hacerPortadaLocalOffline(String urlOrPath, String idLibro, String carpetaUsuario) {
        if (urlOrPath == null || urlOrPath.isEmpty() || urlOrPath.equals(DEFAULT_IMAGE_PATH) || urlOrPath.contains("default_cover")) {
            return urlOrPath;
        }

        if (carpetaUsuario == null || carpetaUsuario.isBlank()) {
            return urlOrPath;
        }

        File dirCovers = new File(carpetaUsuario, "covers");
        if (!dirCovers.exists()) {
            dirCovers.mkdirs();
        }

        // Seguridad: el id forma parte del nombre de archivo; uno manipulado
        // ("../../x") escribiría o borraría fuera de covers/.
        String safeId = RutasSeguras.idSeguro(idLibro);
        File archivoDestino = new File(dirCovers, safeId + ".jpg");

        try {
            if (isValidUrl(urlOrPath)) {
                File tmpDescarga = new File(dirCovers, safeId + "_download.tmp");
                // Si la vista previa ya la descargó a la caché, se reutiliza en
                // lugar de volver a pedirla por red (guardar es instantáneo).
                File enCache = cacheDir != null ? new File(cacheDir, hashUrl(urlOrPath)) : null;
                boolean descargado;
                if (enCache != null && enCache.isFile() && enCache.length() > 200) {
                    Files.copy(enCache.toPath(), tmpDescarga.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    descargado = true;
                } else {
                    descargado = descargarImagenWeb(urlOrPath, tmpDescarga);
                }
                if (descargado && tmpDescarga.exists()) {
                    boolean optimizado = redimensionarYComprimirPortada(tmpDescarga, archivoDestino);
                    try {
                        Files.deleteIfExists(tmpDescarga.toPath());
                    } catch (IOException ignored) {
                    }

                    if (optimizado && archivoDestino.exists() && archivoDestino.length() > 200) {
                        limpiarPortadasObsoletasConMismoId(dirCovers, safeId, ".jpg");
                        return archivoDestino.getAbsolutePath();
                    }
                }
                // Si la descarga u optimización falló pero ya existía un archivo válido con ese ID
                if (archivoDestino.exists() && archivoDestino.length() > 200) {
                    return archivoDestino.getAbsolutePath();
                }
                return urlOrPath;
            } else {
                File archivoOrigen = resolverArchivoLocal(urlOrPath);
                if (archivoOrigen != null && archivoOrigen.exists() && archivoOrigen.isFile()) {
                    // Si el archivo origen ya es exactamente el destino y ya está optimizado (< 120 KB), retornarlo directamente
                    try {
                        if (archivoOrigen.getCanonicalPath().equals(archivoDestino.getCanonicalPath()) && archivoOrigen.length() < 120_000) {
                            return archivoDestino.getAbsolutePath();
                        }
                    } catch (IOException ignored) {
                    }

                    // OWASP A01: Validación de extensión para evitar Arbitrary File Read/Copy
                    String name = archivoOrigen.getName().toLowerCase(java.util.Locale.ROOT);
                    // .gif incluido: el editor de libros lo ofrece y ImageIO lo
                    // decodifica; antes se rechazaba y la portada quedaba
                    // apuntando al archivo original fuera de la biblioteca.
                    if (!name.endsWith(".png") && !name.endsWith(".jpg") && !name.endsWith(".jpeg") && !name.endsWith(".webp") && !name.endsWith(".gif")) {
                        return urlOrPath;
                    }

                    // Firma binaria: un archivo renombrado a .jpg no es una portada
                    if (!RutasSeguras.esImagenReal(archivoOrigen)) {
                        return urlOrPath;
                    }

                    boolean optimizado = redimensionarYComprimirPortada(archivoOrigen, archivoDestino);
                    if (!optimizado) {
                        // Copia literal solo para WebP verificado (ImageIO no lo decodifica)
                        boolean esWebp = ".webp".equals(RutasSeguras.tipoImagen(leerCabecera(archivoOrigen)));
                        if (esWebp && !archivoOrigen.getCanonicalPath().equals(archivoDestino.getCanonicalPath())) {
                            Files.copy(archivoOrigen.toPath(), archivoDestino.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        }
                    }

                    if (archivoDestino.exists() && archivoDestino.length() > 200) {
                        limpiarPortadasObsoletasConMismoId(dirCovers, safeId, ".jpg");
                        return archivoDestino.getAbsolutePath();
                    }
                    return urlOrPath;
                } else {
                    // Verificar si ya existe en destino con cualquier extensión
                    for (String ext : new String[]{".jpg", ".png", ".jpeg", ".webp"}) {
                        File testFile = new File(dirCovers, safeId + ext);
                        if (testFile.exists() && testFile.isFile()) {
                            return testFile.getAbsolutePath();
                        }
                    }
                    return urlOrPath;
                }
            }
        } catch (IOException e) {
            return urlOrPath;
        }
    }

    /**
     * Redimensiona una imagen al tamaño estándar de portada (máximo 600px de
     * ancho y 900px de alto, conservando la relación de aspecto) y la guarda
     * comprimida en formato JPEG al 85%. Si la imagen original es menor a estas
     * dimensiones, no se escala hacia arriba.
     *
     * @param imagenOriginal Imagen en memoria a redimensionar y comprimir.
     * @param archivoDestino Archivo de destino donde se guardará.
     * @return true si la imagen fue procesada y escrita exitosamente.
     */
    public static boolean redimensionarYComprimirPortada(BufferedImage imagenOriginal, File archivoDestino) {
        if (imagenOriginal == null || archivoDestino == null) {
            return false;
        }

        int origWidth = imagenOriginal.getWidth();
        int origHeight = imagenOriginal.getHeight();
        if (origWidth <= 0 || origHeight <= 0) {
            return false;
        }

        int targetWidth = origWidth;
        int targetHeight = origHeight;

        // Escalar manteniendo aspect ratio únicamente si excede las dimensiones máximas
        if (origWidth > MAX_COVER_WIDTH || origHeight > MAX_COVER_HEIGHT) {
            double escala = Math.min((double) MAX_COVER_WIDTH / origWidth, (double) MAX_COVER_HEIGHT / origHeight);
            targetWidth = Math.max(1, (int) Math.round(origWidth * escala));
            targetHeight = Math.max(1, (int) Math.round(origHeight * escala));
        }

        // Crear imagen RGB para evitar colores erróneos al convertir canales alfa de PNG a JPEG
        BufferedImage imagenOptimizada = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = imagenOptimizada.createGraphics();
        try {
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Fondo blanco para portadas con transparencia
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, targetWidth, targetHeight);

            g2d.drawImage(imagenOriginal, 0, 0, targetWidth, targetHeight, null);
        } finally {
            g2d.dispose();
        }

        File parent = archivoDestino.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        File tmpFile = new File(archivoDestino.getAbsolutePath() + ".tmp");
        try {
            guardarJpegComprimido(imagenOptimizada, tmpFile, JPEG_COMPRESSION_QUALITY);

            try {
                Files.move(tmpFile.toPath(), archivoDestino.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(tmpFile.toPath(), archivoDestino.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException ex) {
            try {
                Files.deleteIfExists(tmpFile.toPath());
            } catch (IOException ignored) {
            }
            return false;
        }
    }

    /**
     * Carga un archivo de imagen desde disco, lo redimensiona y lo comprime en
     * formato JPEG al 85%.
     *
     * @param archivoOrigen Archivo de imagen original (JPEG, PNG, WebP, etc.).
     * @param archivoDestino Archivo final donde se guardará la portada
     * optimizada.
     * @return true si la operación se completó exitosamente.
     */
    public static boolean redimensionarYComprimirPortada(File archivoOrigen, File archivoDestino) {
        if (archivoOrigen == null || !archivoOrigen.exists() || archivoDestino == null) {
            return false;
        }
        if (archivoOrigen.length() > MAX_DESCARGA_BYTES) {
            return false;
        }
        try (ImageInputStream iis = ImageIO.createImageInputStream(archivoOrigen)) {
            BufferedImage img = leerImagenAcotada(iis);
            if (img != null) {
                return redimensionarYComprimirPortada(img, archivoDestino);
            }
        } catch (IOException ignored) {
        }
        return false;
    }

    /**
     * Número máximo de píxeles que se aceptan al decodificar una imagen
     * (25 megapíxeles). Protege frente a "bombas de píxeles": imágenes de pocos
     * KB que declaran 65000×65000 y agotan la memoria al decodificarse.
     */
    public static final long MAX_PIXELES_IMAGEN = 25_000_000L;

    /**
     * Decodifica una imagen comprobando antes sus dimensiones declaradas en la
     * cabecera, sin decodificar los píxeles, y su tamaño en disco.
     *
     * @param archivo Archivo de imagen.
     * @return La imagen, o null si no se reconoce o supera
     * {@link #MAX_PIXELES_IMAGEN}.
     * @throws IOException Si falla la lectura.
     */
    public static BufferedImage leerImagenSegura(File archivo) throws IOException {
        if (archivo == null || !archivo.isFile() || archivo.length() > MAX_DESCARGA_BYTES) {
            return null;
        }
        try (ImageInputStream iis = ImageIO.createImageInputStream(archivo)) {
            return leerImagenAcotada(iis);
        }
    }

    /**
     * Decodifica una imagen comprobando antes sus dimensiones (ver
     * {@link #leerImagenSegura(File)}).
     *
     * @param iis Flujo de imagen.
     * @return La imagen, o null si no se reconoce o es demasiado grande.
     * @throws IOException Si falla la lectura.
     */
    static BufferedImage leerImagenAcotada(ImageInputStream iis) throws IOException {
        if (iis == null) {
            return null;
        }
        Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
        if (!readers.hasNext()) {
            return null;
        }
        ImageReader reader = readers.next();
        try {
            reader.setInput(iis, true, true);
            long w = reader.getWidth(0);
            long h = reader.getHeight(0);
            if (w <= 0 || h <= 0 || w * h > MAX_PIXELES_IMAGEN) {
                LOGGER.log(java.util.logging.Level.WARNING, "Imagen rechazada por dimensiones excesivas: {0}x{1}", new Object[]{w, h});
                return null;
            }
            return reader.read(0);
        } finally {
            reader.dispose();
        }
    }

    /**
     * Decodifica y optimiza una portada a partir de bytes en memoria.
     *
     * @param bytes Bytes de la imagen.
     * @param archivoDestino Archivo JPEG de destino.
     * @return true si se pudo guardar.
     */
    public static boolean redimensionarYComprimirPortada(byte[] bytes, File archivoDestino) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_DESCARGA_BYTES || archivoDestino == null) {
            return false;
        }
        try (ImageInputStream iis = ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
            BufferedImage img = leerImagenAcotada(iis);
            if (img != null) {
                return redimensionarYComprimirPortada(img, archivoDestino);
            }
        } catch (IOException ignored) {
        }
        return false;
    }

    /**
     * Lee una imagen desde un flujo de entrada (InputStream), la redimensiona y
     * la comprime en formato JPEG al 85%.
     *
     * @param inputStream Flujo con los bytes de la imagen.
     * @param archivoDestino Archivo final donde se guardará la portada
     * optimizada.
     * @return true si la operación se completó exitosamente.
     */
    public static boolean redimensionarYComprimirPortada(InputStream inputStream, File archivoDestino) {
        if (inputStream == null || archivoDestino == null) {
            return false;
        }
        try {
            // Lectura acotada: un flujo descomprimido de un ZIP podría no tener fin
            byte[] bytes = inputStream.readNBytes(MAX_DESCARGA_BYTES + 1);
            return redimensionarYComprimirPortada(bytes, archivoDestino);
        } catch (IOException ignored) {
        }
        return false;
    }

    /**
     * Escribe un BufferedImage en disco en formato JPEG con el factor de
     * calidad indicado.
     *
     * @param imagen Imagen a persistir.
     * @param destino Archivo destino.
     * @param calidad Calidad entre 0.0f y 1.0f (ej. 0.85f).
     * @throws IOException Si ocurre un fallo de escritura en disco.
     */
    public static void guardarJpegComprimido(BufferedImage imagen, File destino, float calidad) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        if (!writers.hasNext()) {
            ImageIO.write(imagen, "jpg", destino);
            return;
        }

        ImageWriter writer = writers.next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(destino)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(calidad);
            }
            writer.write(null, new IIOImage(imagen, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    /**
     * Elimina archivos de portada anteriores con el mismo identificador pero
     * diferente extensión (por ejemplo, eliminando una versión previa .png de 8
     * MB al generar el nuevo .jpg de 50 KB).
     */
    private static void limpiarPortadasObsoletasConMismoId(File dirCovers, String safeId, String extensionActual) {
        for (String ext : new String[]{".png", ".jpeg", ".webp"}) {
            if (!ext.equalsIgnoreCase(extensionActual)) {
                File oldFile = new File(dirCovers, safeId + ext);
                if (oldFile.exists() && oldFile.isFile()) {
                    try {
                        Files.deleteIfExists(oldFile.toPath());
                    } catch (IOException ignored) {
                    }
                }
            }
        }
    }

    /**
     * Muestra un efecto de skeleton loading (animación de carga) en el
     * ImageView especificado.
     *
     * @param target ImageView donde se mostrará la animación de skeleton.
     * @param w Ancho deseado para el marcador de posición
     * @param h Alto deseado para el marcador de posición
     */
    private static void startSkeleton(ImageView target, double w, double h) {
        if (target.getProperties().containsKey(CLAVE_SKELETON)) {
            return;
        }

        int width = (w > 0) ? (int) w : 110;
        int height = (h > 0) ? (int) h : 160;

        // Un único marcador por tamaño, compartido por todas las tarjetas
        WritableImage placeholder = placeholders.computeIfAbsent(width + "x" + height, k -> {
            WritableImage img = new WritableImage(width, height);
            int[] buffer = new int[width * height];
            java.util.Arrays.fill(buffer, COLOR_SKELETON);
            img.getPixelWriter().setPixels(0, 0, width, height,
                    javafx.scene.image.PixelFormat.getIntArgbInstance(), buffer, 0, width);
            return img;
        });
        target.setImage(placeholder);

        FadeTransition ft = new FadeTransition(Duration.millis(900), target);
        ft.setFromValue(0.55);
        ft.setToValue(1.0);
        ft.setCycleCount(Animation.INDEFINITE);
        ft.setAutoReverse(true);
        ft.setInterpolator(javafx.animation.Interpolator.EASE_BOTH);
        ft.play();
        target.getProperties().put(CLAVE_SKELETON, ft);
    }

    /**
     * Detiene el marcador de carga y cualquier fundido en curso del ImageView,
     * restaurando su opacidad a 1.0.
     *
     * @param target ImageView cuyas animaciones se detienen.
     */
    private static void detenerAnimaciones(ImageView target) {
        for (String clave : new String[]{CLAVE_SKELETON, CLAVE_FUNDIDO}) {
            Object anim = target.getProperties().remove(clave);
            if (anim instanceof Animation a) {
                a.stop();
            }
        }
        target.setOpacity(1.0);
    }

    /**
     * Cancela lo que el ImageView estuviera cargando o animando (p. ej. al
     * reutilizarse una celda vacía): detiene el skeleton infinito, descarta la
     * carga pendiente para que no se aplique al terminar y quita la imagen.
     * Debe llamarse en el hilo FX.
     *
     * @param target ImageView a liberar.
     */
    public static void cancelar(ImageView target) {
        if (target == null) {
            return;
        }
        detenerAnimaciones(target);
        target.getProperties().remove(CLAVE_DESTINO);
        target.setImage(null);
    }

    /**
     * Apaga el ejecutor de hilos utilizado para las tareas asíncronas de carga
     * de imágenes. Si el ejecutor ya está apagado, no realiza ninguna acción.
     * Este método debe llamarse al cerrar la aplicación para liberar recursos.
     */
    public static void shutdown() {
        if (executor != null && !executor.isShutdown()) {
            executor.shutdownNow();
        }
    }
}
