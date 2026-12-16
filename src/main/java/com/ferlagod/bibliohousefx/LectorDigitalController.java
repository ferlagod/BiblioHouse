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
package com.ferlagod.bibliohousefx;


import com.bibliohouse.logic.LanguageManager;
import com.bibliohouse.logic.Libro;
import com.bibliohouse.utils.EpubStreamServer;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.web.WebView;
import java.util.logging.Level;
import netscape.javascript.JSObject;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.concurrent.CompletableFuture;

/**
 * Controlador del lector digital de libros electrónicos. Permite abrir y
 * visualizar archivos EPUB directamente dentro de la aplicación usando un
 * {@link WebView} con un visor HTML/JS integrado. Soporta navegación entre
 * páginas, ajuste del tamaño de fuente y seguimiento del progreso de lectura,
 * que se sincroniza de vuelta al modelo del libro.
 *
 * La comunicación entre JavaFX y el visor JavaScript se realiza mediante un
 * puente {@code javaBridge} inyectado en el contexto del WebView, lo que
 * permite que el JS llame a métodos como {@link #updateProgress(int)} y
 * {@link #logError(String)} directamente.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class LectorDigitalController {

    private static final java.util.logging.Logger LOGGER = java.util.logging.Logger.getLogger(LectorDigitalController.class.getName());

    @FXML
    private Label lblTituloLector;
    @FXML
    private WebView webViewLector;
    @FXML
    private Label lblProgreso;

    private Libro libroActual;
    private Runnable onSyncRequested;
    private int currentPercentage = 0;
    private int fontSizePercent = 100;
    private EpubStreamServer streamServer;

    /**
     * Objeto expuesto a JavaScript. Solo ofrece los métodos que usa el visor
     * (no el controlador entero). Se guarda en un campo porque el WebView solo
     * mantiene una referencia débil y podría recolectarse.
     */
    private final PuenteLector puente = new PuenteLector();

    /**
     * Puente mínimo entre el visor EPUB (JavaScript) y Java.
     */
    public final class PuenteLector {

        /**
         * Actualiza el progreso de lectura.
         *
         * @param percentage Porcentaje (0-100).
         */
        public void updateProgress(int percentage) {
            LectorDigitalController.this.updateProgress(percentage);
        }

        /**
         * Actualiza el progreso con la posición exacta (epubcfi).
         *
         * @param percentage Porcentaje (0-100).
         * @param cfi Posición exacta en el libro.
         */
        public void actualizarPosicion(int percentage, String cfi) {
            if (cfi != null && cfi.startsWith("epubcfi(") && cfi.length() < 2048) {
                ultimoCfi = cfi;
            }
            LectorDigitalController.this.updateProgress(percentage);
        }

        /**
         * El EPUB no se pudo abrir (dañado o no compatible).
         *
         * @param detalle Mensaje técnico (solo para el registro).
         */
        public void errorCarga(String detalle) {
            LOGGER.log(Level.WARNING, "No se pudo abrir el EPUB: {0}", detalle);
            javafx.application.Platform.runLater(LectorDigitalController.this::mostrarErrorCarga);
        }

        /**
         * Registra un mensaje de diagnóstico del visor.
         *
         * @param message Mensaje.
         */
        public void logError(String message) {
            LectorDigitalController.this.logError(message);
        }

        /**
         * Guarda en caché las localizaciones calculadas por epub.js para no
         * recalcularlas (operación lenta) cada vez que se abre el libro.
         *
         * @param json Localizaciones serializadas por epub.js.
         */
        public void guardarLocalizaciones(String json) {
            guardarLocalizacionesEnCache(json);
        }
    }

    /**
     * Posición exacta (epubcfi) en la que abrir el libro, si se guardó una.
     * Debe llamarse antes de {@link #setLibro(Libro)}.
     *
     * @param cfi CFI guardado o {@code null}.
     */
    public void setCfiInicial(String cfi) {
        this.cfiInicial = cfi;
        this.ultimoCfi = cfi;
    }

    /**
     * Última posición exacta notificada por el visor.
     *
     * @return CFI o {@code null}.
     */
    public String getUltimoCfi() {
        return ultimoCfi;
    }

    /**
     * Libera el visor al cerrar la ventana (también si se cierra a mitad de la
     * carga): detiene el servidor local y descarga la página para que WebKit
     * deje de procesar el libro en segundo plano.
     */
    public void cerrar() {
        detenerServidor();
        if (listenerCarga != null) {
            webViewLector.getEngine().getLoadWorker().stateProperty().removeListener(listenerCarga);
            listenerCarga = null;
        }
        webViewLector.getEngine().getLoadWorker().cancel();
        webViewLector.getEngine().load("about:blank");
    }

    /**
     * Mensaje claro cuando el EPUB está dañado, en lugar del error técnico.
     */
    private void mostrarErrorCarga() {
        javafx.scene.control.Alert alerta = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR);
        alerta.setTitle(LanguageManager.getString("ui.error", "Error"));
        alerta.setHeaderText(LanguageManager.getString("reader.error.corrupt.header", "No se pudo abrir el libro"));
        alerta.setContentText(LanguageManager.getString("reader.error.corrupt",
                "El archivo EPUB parece dañado o no es compatible. Prueba a abrirlo con otra aplicación o a volver a descargarlo."));
        if (webViewLector.getScene() != null && webViewLector.getScene().getWindow() != null) {
            alerta.initOwner(webViewLector.getScene().getWindow());
        }
        alerta.showAndWait();
        if (webViewLector.getScene() != null && webViewLector.getScene().getWindow() instanceof javafx.stage.Stage st) {
            st.close();
        }
    }

    /**
     * Establece el libro que se va a leer en el visor. Actualiza el título
     * mostrado en la cabecera y carga el contenido EPUB en el WebView.
     *
     * @param libro El libro a visualizar. Si es {@code null}, no se realiza
     * ninguna acción.
     */
    public void setLibro(Libro libro) {
        detenerServidor();
        this.libroActual = libro;
        if (libro != null) {
            lblTituloLector.setText(libro.getTitulo());
            cargarLector();
        }
    }

    /**
     * Registra un callback que se ejecutará cada vez que el progreso de lectura
     * cambie y deba sincronizarse (por ejemplo, para guardar en JSON).
     *
     * @param onSyncRequested Acción a ejecutar cuando se solicite
     * sincronización.
     */
    public void setOnSyncRequested(Runnable onSyncRequested) {
        this.onSyncRequested = onSyncRequested;
    }

    /**
     * Inicia un mini servidor HTTP local en loopback (127.0.0.1) con puerto
     * efímero para transmitir el archivo EPUB por bloques (streaming) al visor
     * webkit, evitando cargar archivos de decenas de megabytes en memoria RAM o
     * convertirlos a Base64.
     *
     * @param archivo Archivo EPUB físico en disco.
     * @return URL local para que el visor JavaScript cargue el EPUB.
     * @throws IOException Si ocurre un error de bind en localhost.
     */
    public synchronized String iniciarServidorLocal(File archivo) throws IOException {
        if (streamServer != null) {
            detenerServidor();
        }
        streamServer = new EpubStreamServer(archivo);
        return streamServer.start();
    }

    /**
     * Detiene el servidor HTTP local y libera los sockets y recursos asociados.
     */
    public synchronized void detenerServidor() {
        if (streamServer != null) {
            streamServer.stop();
            streamServer = null;
        }
    }

    /**
     * Carga el visor EPUB en el WebView. Transmite el archivo digital mediante
     * el servidor HTTP local ligero. Si el streaming falla por restricciones
     * del sistema, recurre a un fallback asíncrono fuera del hilo de interfaz.
     */
    private void cargarLector() {
        if (libroActual.getRutaArchivoDigital() == null) {
            return;
        }

        File archivo = new File(libroActual.getRutaArchivoDigital());
        if (!archivo.exists()) {
            return;
        }

        URL urlHTML = getClass().getResource("/com/ferlagod/bibliohousefx/reader/epub_reader.html");
        if (urlHTML == null) {
            LOGGER.severe("No se encontró epub_reader.html");
            return;
        }

        // Un único listener vivo: cada setLibro() añadía otro y, al cargar,
        // se abrían a la vez el libro nuevo y todos los anteriores.
        if (listenerCarga != null) {
            webViewLector.getEngine().getLoadWorker().stateProperty().removeListener(listenerCarga);
        }
        listenerCarga = (obs, oldState, newState) -> {
            if (newState == javafx.concurrent.Worker.State.SUCCEEDED) {
                JSObject window = (JSObject) webViewLector.getEngine().executeScript("window");
                window.setMember("javaBridge", puente);
                String locsCache = leerLocalizacionesDeCache(archivo);
                window.setMember("cachedLocations", locsCache != null ? locsCache : "");
                window.setMember("cfiInicial", cfiInicial != null ? cfiInicial : "");

                double startPercent = 0;
                if (libroActual.getPaginasTotales() > 0) {
                    startPercent = ((double) libroActual.getPaginaActual() / libroActual.getPaginasTotales()) * 100;
                }
                final double finalStartPercent = startPercent;

                try {
                    String epubUrl = iniciarServidorLocal(archivo);
                    webViewLector.getEngine().executeScript("openEpubUrl('" + epubUrl + "', " + finalStartPercent + ", window.cachedLocations, window.cfiInicial)");
                } catch (IOException e) {
                    LOGGER.log(Level.WARNING, "No se pudo iniciar streaming HTTP local, recurriendo a fallback asíncrono: {0}", e.getMessage());
                    CompletableFuture.runAsync(() -> {
                        try {
                            byte[] fileContent = java.nio.file.Files.readAllBytes(archivo.toPath());
                            String base64 = java.util.Base64.getEncoder().encodeToString(fileContent);
                            javafx.application.Platform.runLater(() -> {
                                window.setMember("epubBase64", base64);
                                webViewLector.getEngine().executeScript("openEpubBase64(window.epubBase64, " + finalStartPercent + ", window.cachedLocations, window.cfiInicial)");
                            });
                        } catch (IOException ex) {
                            LOGGER.log(Level.WARNING, "Error en fallback Base64: {0}", ex.getMessage());
                        }
                    });
                }
            }
        };
        webViewLector.getEngine().getLoadWorker().stateProperty().addListener(listenerCarga);

        protegerNavegacion(urlHTML.toExternalForm());
        webViewLector.getEngine().load(urlHTML.toExternalForm());
    }

    private boolean navegacionProtegida;
    private javafx.beans.value.ChangeListener<javafx.concurrent.Worker.State> listenerCarga;
    private volatile String cfiInicial;
    private volatile String ultimoCfi;

    /**
     * Impide que el contenido del EPUB abra ventanas emergentes o saque al
     * visor de su página: cualquier navegación a otra dirección se anula y se
     * vuelve a cargar el visor.
     */
    private void protegerNavegacion(String urlVisor) {
        if (navegacionProtegida) {
            return;
        }
        navegacionProtegida = true;
        javafx.scene.web.WebEngine engine = webViewLector.getEngine();
        engine.setCreatePopupHandler(config -> null);
        engine.locationProperty().addListener((obs, anterior, nueva) -> {
            if (nueva != null && !nueva.isEmpty() && !nueva.equals(urlVisor) && !nueva.equals("about:blank")) {
                LOGGER.log(Level.WARNING, "Navegación bloqueada en el lector EPUB: {0}", nueva);
                javafx.application.Platform.runLater(() -> {
                    engine.getLoadWorker().cancel();
                    if (libroActual != null) {
                        cargarLector();
                    }
                });
            }
        });
    }

    /**
     * Avanza a la página siguiente del EPUB invocando la función JavaScript
     * {@code nextPage()} en el visor.
     *
     * @param event El evento del botón pulsado.
     */
    @FXML
    private void paginaSiguiente(ActionEvent event) {
        webViewLector.getEngine().executeScript("nextPage()");
    }

    /**
     * Retrocede a la página anterior del EPUB invocando la función JavaScript
     * {@code prevPage()} en el visor.
     *
     * @param event El evento del botón pulsado.
     */
    @FXML
    private void paginaAnterior(ActionEvent event) {
        webViewLector.getEngine().executeScript("prevPage()");
    }

    /**
     * Aumenta el tamaño de la fuente del visor en un 10%. El cambio se aplica
     * invocando la función JavaScript {@code setFontSize()} con el nuevo
     * porcentaje.
     *
     * @param event El evento del botón pulsado.
     */
    @FXML
    private void aumentarLetra(ActionEvent event) {
        fontSizePercent += 10;
        webViewLector.getEngine().executeScript("setFontSize('" + fontSizePercent + "%')");
    }

    /**
     * Disminuye el tamaño de la fuente del visor en un 10%, con un mínimo del
     * 50% para evitar que el texto sea ilegible.
     *
     * @param event El evento del botón pulsado.
     */
    @FXML
    private void disminuirLetra(ActionEvent event) {
        if (fontSizePercent > 50) {
            fontSizePercent -= 10;
            webViewLector.getEngine().executeScript("setFontSize('" + fontSizePercent + "%')");
        }
    }

    /**
     * Callback invocado desde JavaScript a través del puente {@code javaBridge}
     * para actualizar el progreso de lectura. Actualiza la etiqueta de progreso
     * en la UI y sincroniza la página actual en el modelo del libro. Si se ha
     * registrado un callback de sincronización, lo ejecuta.
     *
     * @param percentage El porcentaje de progreso (0-100).
     */
    public void updateProgress(int percentage) {
        this.currentPercentage = percentage;

        // Actualizar UI
        javafx.application.Platform.runLater(() -> {
            lblProgreso.setText(LanguageManager.getString("ui.progreso", "Progreso: ") + percentage + "%");
        });

        // Actualizar en el modelo
        if (libroActual != null) {
            if (libroActual.getPaginasTotales() <= 0) {
                libroActual.setPaginasTotales(100);
            }
            int pagina = (int) ((percentage / 100.0) * libroActual.getPaginasTotales());
            libroActual.setPaginaActual(pagina);
            if (onSyncRequested != null) {
                onSyncRequested.run();
            }
        }
    }

    /**
     * Callback invocado desde JavaScript para registrar errores del visor EPUB
     * en la consola de errores estándar.
     *
     * @param message El mensaje de error a registrar.
     */
    public void logError(String message) {
        LOGGER.log(Level.FINE, "[Visor EPUB] {0}", message);
    }

    /**
     * Archivo oculto junto al EPUB donde se guardan sus localizaciones. Al
     * empezar por punto, la sincronización con NextCloud lo ignora.
     */
    private static File archivoCacheLocalizaciones(File epub) {
        return new File(epub.getParentFile(), "." + epub.getName() + ".loc.json");
    }

    /**
     * Firma del EPUB (tamaño y fecha) para invalidar la caché si cambia.
     */
    private static String firmaEpub(File epub) {
        return epub.length() + ":" + epub.lastModified();
    }

    private String leerLocalizacionesDeCache(File epub) {
        File cache = archivoCacheLocalizaciones(epub);
        if (!cache.isFile()) {
            return null;
        }
        try {
            String contenido = java.nio.file.Files.readString(cache.toPath(), java.nio.charset.StandardCharsets.UTF_8);
            int salto = contenido.indexOf('\n');
            if (salto > 0 && contenido.substring(0, salto).equals(firmaEpub(epub))) {
                return contenido.substring(salto + 1);
            }
        } catch (IOException e) {
            LOGGER.log(Level.FINE, "No se pudo leer la caché de localizaciones", e);
        }
        return null;
    }

    /**
     * Tamaño máximo de la caché de localizaciones (2 MB).
     */
    static final int MAX_BYTES_LOCALIZACIONES = 2 * 1024 * 1024;

    /**
     * Comprueba que unas localizaciones recibidas desde el visor son un
     * array JSON de tamaño razonable antes de escribirlas en disco.
     *
     * @param json Texto recibido desde JavaScript.
     * @return true si se pueden guardar.
     */
    static boolean localizacionesValidas(String json) {
        if (json == null || json.isBlank() || json.length() > MAX_BYTES_LOCALIZACIONES) {
            return false;
        }
        try {
            return com.google.gson.JsonParser.parseString(json).isJsonArray();
        } catch (com.google.gson.JsonParseException e) {
            return false;
        }
    }

    private void guardarLocalizacionesEnCache(String json) {
        if (!localizacionesValidas(json) || libroActual == null || libroActual.getRutaArchivoDigital() == null) {
            return;
        }
        File epub = new File(libroActual.getRutaArchivoDigital());
        // Solo junto a un EPUB real de la carpeta ebooks/ de la biblioteca
        File carpeta = epub.getParentFile();
        if (!epub.isFile() || carpeta == null || !"ebooks".equals(carpeta.getName())) {
            return;
        }
        String contenido = firmaEpub(epub) + "\n" + json;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                java.nio.file.Files.writeString(archivoCacheLocalizaciones(epub).toPath(), contenido,
                        java.nio.charset.StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOGGER.log(Level.FINE, "No se pudo guardar la caché de localizaciones", e);
            }
        });
    }
}
