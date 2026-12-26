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

import com.bibliohouse.utils.MensajesError;
import java.util.List;
import com.bibliohouse.logic.Libro;
import com.bibliohouse.logic.EnvioKindle;
import com.bibliohouse.logic.EstadoLectura;
import com.bibliohouse.logic.LanguageManager;
import java.io.File;
import java.io.IOException;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.image.ImageView;
import javafx.stage.Modality;
import javafx.stage.Stage;

/**
 * Ventana para ver la info de un libro. Sale la portada, resumen y las
 * estrellitas.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public class DetalleLibroController {

    private static final java.util.logging.Logger LOGGER
            = java.util.logging.Logger.getLogger(DetalleLibroController.class.getName());

    @FXML
    private ImageView imgPortada;
    @FXML
    private Label lblEstadoLectura;
    @FXML
    private Label lblTitulo;
    @FXML
    private Label lblAutor;
    @FXML
    private Label lblEditorial;
    @FXML
    private Label lblAnio;
    @FXML
    private Label lblGenero;
    @FXML
    private Label lblIsbn;
    @FXML
    private Label lblEstrellas;
    @FXML
    private TextArea txtResena;
    @FXML
    private Label lblBadgeDigital;
    @FXML
    private Label lblFormatoLabel;
    @FXML
    private Label lblFormato;
    @FXML
    private Label lblArchivoLabel;
    @FXML
    private Label lblArchivo;
    @FXML
    private Button btnLeerDigital;
    @FXML
    private Button btnConvertirDigital;
    @FXML
    private Button btnEnviarKindle;
    @FXML
    private Label lblUbicacionLabel;
    @FXML
    private Label lblUbicacion;

    // --- DIARIO Y TRACKER ---
    @FXML
    private javafx.scene.control.TabPane tabPaneDetalles;
    @FXML
    private javafx.scene.layout.VBox boxProgreso;
    @FXML
    private Label lblPorcentajeProgreso;
    @FXML
    private javafx.scene.control.ProgressBar progressBarLectura;
    @FXML
    private javafx.scene.control.TextField txtPaginaActual;
    @FXML
    private Label lblPaginasTotalesProgreso;
    @FXML
    private javafx.scene.control.ListView<com.bibliohouse.logic.NotaLectura> listaDiario;

    private Runnable onSyncRequested;
    // Abre el lector desde la ventana principal (guarda la posición exacta)
    private java.util.function.Consumer<Libro> abridorLector;

    /**
     * Establece cómo abrir el lector EPUB integrado (normalmente el de la
     * ventana principal, que recuerda la posición exacta de lectura).
     *
     * @param abridorLector Acción que abre el lector para un libro.
     */
    public void setAbridorLector(java.util.function.Consumer<Libro> abridorLector) {
        this.abridorLector = abridorLector;
    }

    public void setOnSyncRequested(Runnable onSyncRequested) {
        this.onSyncRequested = onSyncRequested;
    }

    private List<String> listaGlobalEstanterias;
    private Libro libroActual;
    private String rutaUsuario;

    /**
     * Asigna el libro que se va a visualizar. Al recibirlo, rellena los datos
     * de la ventana automáticamente.
     *
     * @param libro El libro a mostrar.
     */
    public void setLibro(Libro libro) {
        this.libroActual = libro;
        cargarDatos();
    }

    /**
     * Carga los datos del libro actual en los componentes de la interfaz de
     * usuario. Rellena los campos de texto con la información del libro y
     * aplica estilos visuales según el estado de lectura y la calificación.
     *
     */
    private void cargarDatos() {
        if (libroActual == null) {
            return;
        }

        // Textos básicos
        lblTitulo.setText(libroActual.getTitulo());
        lblAutor.setText(libroActual.getAutor() != null ? libroActual.getAutor() : "");
        lblEditorial.setText(libroActual.getEditorial() != null ? libroActual.getEditorial() : "");
        lblAnio.setText(libroActual.getAño() != null ? libroActual.getAño() : "");
        lblGenero.setText(libroActual.getGenero() != null ? libroActual.getGenero() : "");
        lblIsbn.setText(libroActual.getIsbn() != null ? libroActual.getIsbn() : "");

        // Reseña personal
        if (txtResena != null) {
            String resena = libroActual.getReseña();
            txtResena.setText(resena != null ? resena : "");
        }

        // Estado de lectura desacoplado usando EstadoLectura
        EstadoLectura estadoLectura = libroActual.getEstadoLecturaEnum();
        lblEstadoLectura.setText(estadoLectura.getEtiqueta());
        lblEstadoLectura.setStyle(null);
        lblEstadoLectura.getStyleClass().removeAll(
                "reading-badge", "reading-badge-read", "reading-badge-reading", "reading-badge-abandoned", "reading-badge-pending");
        lblEstadoLectura.getStyleClass().addAll("reading-badge", switch (estadoLectura) {
            case LEIDO -> "reading-badge-read";
            case LEYENDO -> "reading-badge-reading";
            case ABANDONADO -> "reading-badge-abandoned";
            case PENDIENTE -> "reading-badge-pending";
        });
        lblEstadoLectura.setVisible(true);

        // Calificación (convertida a estrellas)
        int calif = libroActual.getCalificacion();
        lblEstrellas.setText(generarEstrellas(calif));

        // Cargar imagen de portada
        cargarImagenPortada(libroActual.getPortadaURL());

        // --- E-BOOK / DIGITAL ---
        boolean digital = libroActual.isEsDigital();
        if (lblBadgeDigital != null) {
            lblBadgeDigital.setVisible(digital);
            lblBadgeDigital.setManaged(digital);
        }
        if (lblFormatoLabel != null && lblFormato != null) {
            lblFormatoLabel.setVisible(digital);
            lblFormatoLabel.setManaged(digital);
            lblFormato.setVisible(digital);
            lblFormato.setManaged(digital);
            if (digital && libroActual.getFormatoDigital() != null) {
                lblFormato.setText(libroActual.getFormatoDigital());
            }
        }
        if (lblArchivoLabel != null && lblArchivo != null) {
            lblArchivoLabel.setVisible(digital);
            lblArchivoLabel.setManaged(digital);
            lblArchivo.setVisible(digital);
            lblArchivo.setManaged(digital);
            lblArchivo.setText(libroActual.getNombreArchivoDigital());
        }
        if (btnLeerDigital != null) {
            btnLeerDigital.setVisible(digital);
            btnLeerDigital.setManaged(digital);
        }
        if (btnConvertirDigital != null) {
            btnConvertirDigital.setVisible(digital);
            btnConvertirDigital.setManaged(digital);
        }
        if (btnEnviarKindle != null) {
            btnEnviarKindle.setVisible(digital);
            btnEnviarKindle.setManaged(digital);
        }

        // --- UBICACIÓN FÍSICA ---
        if (lblUbicacionLabel != null && lblUbicacion != null) {
            if (digital) {
                lblUbicacionLabel.setVisible(false);
                lblUbicacionLabel.setManaged(false);
                lblUbicacion.setVisible(false);
                lblUbicacion.setManaged(false);
            } else {
                lblUbicacionLabel.setVisible(true);
                lblUbicacionLabel.setManaged(true);
                lblUbicacion.setVisible(true);
                lblUbicacion.setManaged(true);
                lblUbicacion.setText(libroActual.getUbicacionFisica() != null && !libroActual.getUbicacionFisica().isEmpty() ? libroActual.getUbicacionFisica() : LanguageManager.getString("detail.location.none", "No especificada"));
            }
        }

        // --- PROGRESO DE LECTURA ---
        actualizarUIProgreso();

        // --- DIARIO DE LECTURA ---
        if (listaDiario != null) {
            listaDiario.getItems().setAll(libroActual.getDiario());
            listaDiario.setCellFactory(listView -> new javafx.scene.control.ListCell<com.bibliohouse.logic.NotaLectura>() {
                @Override
                protected void updateItem(com.bibliohouse.logic.NotaLectura nota, boolean empty) {
                    super.updateItem(nota, empty);
                    if (empty || nota == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        javafx.scene.layout.VBox celda = new javafx.scene.layout.VBox(5);
                        celda.setStyle("-fx-padding: 10; -fx-background-color: -color-bg-subtle; -fx-background-radius: 8; -fx-border-color: -color-border-default; -fx-border-radius: 8;");

                        javafx.scene.layout.HBox cabecera = new javafx.scene.layout.HBox(10);
                        Label lblTipo = new Label(nota.getTipo() == com.bibliohouse.logic.NotaLectura.TipoNota.CITA ? LanguageManager.getString("detail.note.quote", "📝 Cita") : LanguageManager.getString("detail.note.note", "💡 Nota"));
                        lblTipo.setStyle("-fx-font-weight: bold; -fx-text-fill: -color-accent-fg;");

                        Label lblPagina = new Label(LanguageManager.getString("detail.note.page", "Pág. ") + nota.getPaginaReferencia());
                        lblPagina.setStyle("-fx-text-fill: -color-fg-muted; -fx-font-size: 11px;");

                        String fechaSolo = nota.getFechaHora().split("T")[0];
                        Label lblFecha = new Label(fechaSolo);
                        lblFecha.setStyle("-fx-text-fill: -color-fg-muted; -fx-font-size: 11px;");

                        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
                        javafx.scene.layout.HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);

                        cabecera.getChildren().addAll(lblTipo, lblPagina, spacer, lblFecha);

                        Label lblTexto = new Label(nota.getTexto());
                        lblTexto.setWrapText(true);

                        if (nota.getTipo() == com.bibliohouse.logic.NotaLectura.TipoNota.CITA) {
                            lblTexto.setStyle("-fx-font-style: italic; -fx-border-color: transparent transparent transparent -color-accent-fg; -fx-border-width: 0 0 0 3; -fx-padding: 0 0 0 8;");
                        }

                        celda.getChildren().addAll(cabecera, lblTexto);
                        setGraphic(celda);
                        setText(null);
                    }
                }
            });
        }
    }

    private void actualizarUIProgreso() {
        if (boxProgreso == null || libroActual == null) {
            return;
        }

        EstadoLectura estado = libroActual.getEstadoLecturaEnum();
        if (estado != EstadoLectura.LEYENDO) {
            boxProgreso.setOpacity(0.5);
            progressBarLectura.setDisable(true);
            txtPaginaActual.setDisable(true);
        } else {
            boxProgreso.setOpacity(1.0);
            progressBarLectura.setDisable(false);
            txtPaginaActual.setDisable(false);
        }

        int actual = libroActual.getPaginaActual();
        int totales = libroActual.getPaginasTotales();

        double progreso = (totales > 0) ? (double) actual / totales : 0.0;
        if (progreso > 1.0) {
            progreso = 1.0;
        }
        if (progreso < 0.0) {
            progreso = 0.0;
        }

        progressBarLectura.setProgress(progreso);

        int porcentaje = (int) (progreso * 100);
        lblPorcentajeProgreso.setText(porcentaje + "%");

        txtPaginaActual.setText(String.valueOf(actual));
        lblPaginasTotalesProgreso.setText(LanguageManager.getString("detail.progress.of", "de ") + totales);
    }

    @FXML
    private void actualizarProgresoRapido(ActionEvent event) {
        if (txtPaginaActual == null || libroActual == null) {
            return;
        }

        try {
            int nuevaPagina = Integer.parseInt(txtPaginaActual.getText().trim());
            if (nuevaPagina < 0) {
                nuevaPagina = 0;
            }
            if (nuevaPagina > libroActual.getPaginasTotales()) {
                nuevaPagina = libroActual.getPaginasTotales();
            }

            libroActual.setPaginaActual(nuevaPagina);
            marcarModificado();

            actualizarUIProgreso();

            if (onSyncRequested != null) {
                onSyncRequested.run();
            }

        } catch (NumberFormatException e) {
            txtPaginaActual.setText(String.valueOf(libroActual.getPaginaActual()));
        }
    }

    /**
     * Convierte la puntuación numérica (0-5) en representación gráfica de
     * estrellas. ★ = llena, ☆ = vacía.
     *
     * @param valor Puntuación (0-5).
     * @return El string con los caracteres de estrellas.
     */
    private String generarEstrellas(int valor) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            if (i < valor) {
                sb.append("★");
            } else {
                sb.append("☆");
            }
        }
        return sb.toString();
    }

    /**
     * Carga la imagen de portada. Usa ImageLoader para hacerlo en segundo plano
     * y no congelar la ventana.
     *
     * @param ruta URL o ruta local.
     */
    private void cargarImagenPortada(String ruta) {
        // Usar el cargador asíncrono centralizado con dimensiones de detalle (400x600)
        // ImageLoader ya gestiona si rutas es null o vacía cargando el default.
        com.bibliohouse.utils.ImageLoader.load(ruta, imgPortada, 400, 600);
    }

    /**
     * Establece la lista global de estanterías disponibles por si se quisiera
     * editar el libro.
     *
     * @param lista Lista de nombres de estanterías.
     */
    public void setListaGlobalEstanterias(List<String> lista) {
        this.listaGlobalEstanterias = lista;
    }

    /**
     * Establece la ruta de datos del usuario, necesaria para guardar portadas
     * localmente.
     *
     * @param rutaUsuario Ruta al directorio del usuario.
     */
    public void setRutaUsuario(String rutaUsuario) {
        this.rutaUsuario = rutaUsuario;
    }

    /**
     * Abre la ventana de edición para el libro actual. Si se guardan cambios,
     * recarga los datos en esta ventana.
     *
     * @param event El evento del botón Editar.
     */
    @FXML
    private void editarLibro(ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("editar_libro.fxml"));

            // 1. PRIMERO cargamos el idioma y se lo pasamos al loader
            java.util.ResourceBundle bundle = java.util.ResourceBundle.getBundle(
                    "com.ferlagod.bibliohousefx.messages", App.getCurrentLocale());
            loader.setResources(bundle);

            // 2. LUEGO cargamos la vista (¡Este orden es obligatorio!)
            Parent root = loader.load();

            EditarLibroController controller = loader.getController();
            controller.setLibro(this.libroActual);
            // Pasar rutaUsuario para que la portada se guarde localmente correctamente
            if (this.rutaUsuario != null) {
                controller.setRutaUsuario(this.rutaUsuario);
            }

            if (this.listaGlobalEstanterias != null) {
                controller.setEstanteriasDisponibles(this.listaGlobalEstanterias);
            }

            Stage stage = new Stage();
            stage.setTitle(LanguageManager.getString("detail.edit.title", "Editar: ") + libroActual.getTitulo());
            stage.setScene(GeometriaVentana.crearEscena(root));
            GeometriaVentana.ajustarAPantalla(stage);
            stage.initModality(Modality.WINDOW_MODAL);
            stage.initOwner(lblTitulo.getScene().getWindow());
            stage.setMaximized(true);
            stage.showAndWait();

            // Si guardó los cambios, refrescamos la vista de detalles
            if (controller.isGuardado()) {
                cargarDatos();
                marcarModificado();
            }

        } catch (IOException e) {
            LOGGER.log(java.util.logging.Level.SEVERE,
                    "[DetalleLibroController] Error al abrir la ventana de edición", e);
        }
    }

    private boolean wasModified = false;

    /**
     * Indica si el libro ha sufrido alguna modificación (edición) durante la
     * visualización.
     *
     * @return true si se guardaron cambios, false en caso contrario.
     */
    public boolean isModified() {
        return wasModified;
    }

    /**
     * Cierra la ventana de detalles.
     *
     * @param event El evento del botón Cerrar.
     */
    @FXML
    private void cerrar(ActionEvent event) {
        if (onCerrar != null) {
            // Panel lateral: lo cierra la ventana principal
            onCerrar.run();
            return;
        }
        Stage stage = (Stage) lblTitulo.getScene().getWindow();
        stage.close();
    }

    private Runnable onCerrar;
    private Runnable onModificado;

    /**
     * Acción de cierre cuando la ficha se muestra en el panel lateral de la
     * ventana principal (en lugar de en una ventana propia).
     *
     * @param onCerrar Acción a ejecutar al pulsar «Cerrar».
     */
    public void setOnCerrar(Runnable onCerrar) {
        this.onCerrar = onCerrar;
    }

    /**
     * Acción que se ejecuta en cuanto el libro se modifica (edición, notas,
     * archivo digital...). En el panel lateral no hay un «al cerrar la
     * ventana» en el que guardar, así que se guarda en el momento.
     *
     * @param onModificado Acción a ejecutar tras cada modificación.
     */
    public void setOnModificado(Runnable onModificado) {
        this.onModificado = onModificado;
    }

    /**
     * Libro mostrado actualmente.
     *
     * @return El libro, o {@code null} si aún no se ha asignado.
     */
    public Libro getLibro() {
        return libroActual;
    }

    private void marcarModificado() {
        this.wasModified = true;
        if (onModificado != null) {
            onModificado.run();
        }
    }

    /**
     * Abre el archivo digital enlazado con el lector por defecto del sistema.
     *
     * @param event El evento del botón Leer.
     */
    @FXML
    private void abrirArchivoDigital(ActionEvent event) {
        if (libroActual == null || libroActual.getRutaArchivoDigital() == null) {
            return;
        }

        File archivo = new File(libroActual.getRutaArchivoDigital());
        if (!archivo.exists()) {
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.WARNING);
            alert.setTitle(LanguageManager.getString("config.alert.error.title"));
            alert.setHeaderText(null);
            alert.setContentText(LanguageManager.getString("detail.error.file_missing", "El archivo ya no existe en la ruta guardada:\n") + archivo.getAbsolutePath());
            alert.showAndWait();
            return;
        }

        if (archivo.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".epub") && abridorLector != null) {
            abridorLector.accept(libroActual);
            actualizarUIProgreso();
        } else if (archivo.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".epub")) {
            // Abrir con lector interno
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("lector_digital.fxml"));
                loader.setResources(LanguageManager.getBundle());
                Parent root = loader.load();
                LectorDigitalController controller = loader.getController();
                controller.setLibro(libroActual);

                if (libroActual.getEstadoLecturaEnum() != EstadoLectura.LEYENDO) {
                    libroActual.setEstadoLecturaEnum(EstadoLectura.LEYENDO);
                }

                controller.setOnSyncRequested(() -> {
                    actualizarUIProgreso();
                    if (onSyncRequested != null) {
                        onSyncRequested.run();
                    }
                    marcarModificado();
                });

                Stage stage = new Stage();
                stage.setTitle(LanguageManager.getString("detail.reader.title", "Lector: ") + libroActual.getTitulo());
                stage.setScene(GeometriaVentana.crearEscena(root, 900, 700));
                GeometriaVentana.ajustarAPantalla(stage);
                stage.centerOnScreen();
                stage.initOwner(lblTitulo.getScene().getWindow());
                stage.setOnHidden(e -> controller.cerrar());
                stage.show();
            } catch (Exception e) {
                LOGGER.log(java.util.logging.Level.WARNING, "Error al abrir lector interno", e);
                // fallback a externo
                abrirExterno(archivo);
            }
        } else {
            abrirExterno(archivo);
        }
    }

    private void abrirExterno(File archivo) {
        try {
            com.bibliohouse.utils.AbrirExterno.abrirArchivoDigital(archivo);
        } catch (IOException e) {
            LOGGER.log(java.util.logging.Level.WARNING, "No se pudo abrir el archivo digital", e);
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.WARNING);
            alert.setTitle(LanguageManager.getString("config.alert.error.title"));
            alert.setHeaderText(null);
            alert.setContentText(LanguageManager.getString("detail.error.cannot_open", "No se pudo abrir el archivo."));
            alert.showAndWait();
        }
    }

    /**
     * Abre la web "Send to Kindle" de Amazon y una carpeta con el e-book listo
     * para arrastrarlo a ella.
     *
     * @param event El evento del botón Enviar a Kindle.
     */
    @FXML
    private void enviarAKindle(ActionEvent event) {
        if (libroActual == null || libroActual.getRutaArchivoDigital() == null) {
            return;
        }
        Libro libro = libroActual;
        File archivo = new File(libro.getRutaArchivoDigital());

        String error = switch (EnvioKindle.comprobar(archivo)) {
            case VALIDO -> null;
            case NO_EXISTE -> LanguageManager.getString("detail.error.file_missing", "El archivo ya no existe en la ruta guardada:\n") + archivo.getAbsolutePath();
            case FORMATO_NO_ADMITIDO -> LanguageManager.getString("detail.kindle.error.format");
            case DANADO -> LanguageManager.getString("detail.kindle.error.damaged");
            case DEMASIADO_GRANDE -> LanguageManager.getString("detail.kindle.error.size");
        };
        if (error != null) {
            alertaKindle(javafx.scene.control.Alert.AlertType.WARNING, error).showAndWait();
            return;
        }

        boolean continuar = alertaKindle(javafx.scene.control.Alert.AlertType.CONFIRMATION,
                LanguageManager.getString("detail.kindle.content"))
                .showAndWait().filter(javafx.scene.control.ButtonType.OK::equals).isPresent();
        if (!continuar) {
            return;
        }

        javafx.concurrent.Task<File> task = new javafx.concurrent.Task<>() {
            @Override
            protected File call() throws Exception {
                return EnvioKindle.prepararCopia(libro, archivo);
            }
        };
        btnEnviarKindle.setDisable(true);
        task.setOnSucceeded(e -> {
            btnEnviarKindle.setDisable(false);
            com.bibliohouse.utils.AbrirExterno.paginaYCarpeta(EnvioKindle.URL_WEB, task.getValue().getParentFile());
        });
        task.setOnFailed(e -> {
            btnEnviarKindle.setDisable(false);
            LOGGER.log(java.util.logging.Level.WARNING, "No se pudo preparar el e-book para Kindle", task.getException());
            javafx.scene.control.Alert alerta = alertaKindle(javafx.scene.control.Alert.AlertType.WARNING,
                    LanguageManager.getString("detail.kindle.error.copy"));
            MensajesError.anadirDetalles(alerta, task.getException());
            alerta.show();
        });
        com.bibliohouse.utils.Hilos.ejecutar(task);
    }

    private javafx.scene.control.Alert alertaKindle(javafx.scene.control.Alert.AlertType tipo, String mensaje) {
        javafx.scene.control.Alert alerta = new javafx.scene.control.Alert(tipo);
        alerta.setTitle(LanguageManager.getString("btn.send_kindle"));
        alerta.setHeaderText(null);
        alerta.setContentText(mensaje);
        // Sin esto, los textos de varias líneas pueden salir recortados
        alerta.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        return alerta;
    }

    @FXML
    private void convertirFormato(ActionEvent event) {
        if (libroActual == null || libroActual.getRutaArchivoDigital() == null) {
            return;
        }

        File archivoOrig = new File(libroActual.getRutaArchivoDigital());
        if (!archivoOrig.exists()) {
            return;
        }

        String nombre = archivoOrig.getName().toLowerCase(java.util.Locale.ROOT);
        String targetExt = nombre.endsWith(".epub") ? "pdf" : "epub";

        javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION);
        confirm.setTitle(LanguageManager.getString("detail.convert.title", "Convertir Formato"));
        confirm.setHeaderText(LanguageManager.getString("detail.convert.header", "Conversión usando Calibre"));
        String formatMsg = LanguageManager.getString("detail.convert.content", "Vamos a intentar convertir el archivo a %s.\nEsto requiere que tengas Calibre instalado en tu ordenador y accesible ('ebook-convert' en el PATH).\n\n¿Deseas continuar?");
        confirm.setContentText(String.format(formatMsg, targetExt.toUpperCase(java.util.Locale.ROOT)));

        confirm.showAndWait().ifPresent(response -> {
            if (response == javafx.scene.control.ButtonType.OK) {
                realizarConversion(archivoOrig, targetExt);
            }
        });
    }

    private void realizarConversion(File archivoOrig, String targetExt) {
        javafx.concurrent.Task<File> task = new javafx.concurrent.Task<>() {
            @Override
            protected File call() throws Exception {
                String baseName = archivoOrig.getName();
                int dotIndex = baseName.lastIndexOf('.');
                if (dotIndex > 0) {
                    baseName = baseName.substring(0, dotIndex);
                }
                String targetName = baseName + "." + targetExt;
                File targetFile = new File(archivoOrig.getParentFile(), targetName);

                ProcessBuilder pb = new ProcessBuilder("ebook-convert", archivoOrig.getAbsolutePath(), targetFile.getAbsolutePath());
                pb.redirectErrorStream(true);
                Process process = pb.start();
                int exitCode = process.waitFor();

                if (exitCode != 0 || !targetFile.exists()) {
                    throw new Exception("Error en la conversión. Salida del proceso: " + exitCode);
                }
                return targetFile;
            }
        };

        task.setOnSucceeded(e -> {
            javafx.scene.control.Alert ok = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.INFORMATION);
            ok.setTitle(LanguageManager.getString("detail.convert.success.title", "Éxito"));
            ok.setHeaderText(null);
            String formatMsg = LanguageManager.getString("detail.convert.success.content", "Conversión completada. El archivo ha sido convertido a %s");
            ok.setContentText(String.format(formatMsg, targetExt.toUpperCase(java.util.Locale.ROOT)));
            ok.show();

            libroActual.setRutaArchivoDigital(task.getValue().getAbsolutePath());
            marcarModificado();
            if (onSyncRequested != null) {
                onSyncRequested.run();
            }
            cargarDatos();
        });

        task.setOnFailed(e -> {
            javafx.scene.control.Alert err = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING);
            err.setTitle(LanguageManager.getString("detail.convert.error.title", "Error de Conversión"));
            err.setHeaderText(LanguageManager.getString("detail.convert.error.header", "No pudimos realizar la conversión."));
            String formatMsg = LanguageManager.getString("detail.convert.error.content", "Asegúrate de tener Calibre instalado. Si ya lo tienes, el comando 'ebook-convert' no está en el PATH.\n\nDetalle: %s");
            err.setContentText(String.format(formatMsg, MensajesError.amigable(task.getException())));
            MensajesError.anadirDetalles(err, task.getException());
            err.show();
        });

        com.bibliohouse.utils.Hilos.ejecutar(task);
    }

    @FXML
    private void abrirDialogoNuevaNota(ActionEvent event) {
        javafx.scene.control.Dialog<com.bibliohouse.logic.NotaLectura> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle(LanguageManager.getString("detail.note.new.title", "Nueva Nota"));
        dialog.setHeaderText(LanguageManager.getString("detail.note.new.header", "Añadir al Diario de Lectura"));

        javafx.scene.control.ButtonType btnGuardar = new javafx.scene.control.ButtonType(LanguageManager.getString("ctx.save", "Guardar"), javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnGuardar, javafx.scene.control.ButtonType.CANCEL);

        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new javafx.geometry.Insets(20, 150, 10, 10));

        javafx.scene.control.ComboBox<com.bibliohouse.logic.NotaLectura.TipoNota> cmbTipo = new javafx.scene.control.ComboBox<>();
        cmbTipo.getItems().addAll(com.bibliohouse.logic.NotaLectura.TipoNota.values());
        cmbTipo.setValue(com.bibliohouse.logic.NotaLectura.TipoNota.CITA);

        javafx.scene.control.Spinner<Integer> spnPagina = new javafx.scene.control.Spinner<>(0, 10000, libroActual.getPaginaActual());
        spnPagina.setEditable(true);

        javafx.scene.control.TextArea txtContenido = new javafx.scene.control.TextArea();
        txtContenido.setPromptText(LanguageManager.getString("detail.note.new.placeholder", "Escribe aquí tu nota o cita..."));
        txtContenido.setPrefRowCount(4);
        txtContenido.setWrapText(true);

        grid.add(new Label(LanguageManager.getString("detail.note.new.type", "Tipo:")), 0, 0);
        grid.add(cmbTipo, 1, 0);
        grid.add(new Label(LanguageManager.getString("detail.note.new.page", "Página:")), 0, 1);
        grid.add(spnPagina, 1, 1);
        grid.add(new Label(LanguageManager.getString("detail.note.new.content", "Contenido:")), 0, 2);
        grid.add(txtContenido, 1, 2);

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == btnGuardar) {
                return new com.bibliohouse.logic.NotaLectura(cmbTipo.getValue(), txtContenido.getText(), spnPagina.getValue());
            }
            return null;
        });

        dialog.showAndWait().ifPresent(nota -> {
            libroActual.getDiario().add(nota);
            libroActual.setPaginaActual(spnPagina.getValue());
            actualizarUIProgreso();
            if (listaDiario != null) {
                listaDiario.getItems().setAll(libroActual.getDiario());
            }
            marcarModificado();
            if (onSyncRequested != null) {
                onSyncRequested.run();
            }
        });
    }
}
