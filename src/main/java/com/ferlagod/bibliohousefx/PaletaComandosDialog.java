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
import com.bibliohouse.utils.TextoUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Paleta de comandos flotante y búsqueda global rápida (estilo Spotlight /
 * Raycast). Se activa mediante el atajo universal Shortcut+K (Cmd+K en macOS /
 * Ctrl+K en Windows/Linux).
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public class PaletaComandosDialog {

    /** Libros como máximo que se listan bajo los comandos. */
    private static final int MAX_LIBROS = 15;

    public static class PaletaItem {

        private final Ikon icono;
        private final String titulo;
        private final String subtitulo;
        private final String atajo;
        private final Runnable accion;

        /**
         * @param icono Icono Feather de la fila.
         * @param titulo Texto principal.
         * @param subtitulo Texto secundario.
         * @param atajo Atajo ya listo para mostrar (ver
         * {@link PaletaComandosDialog#textoAtajo(String)}), o {@code null}.
         * @param accion Acción a ejecutar al elegir la fila.
         */
        public PaletaItem(Ikon icono, String titulo, String subtitulo, String atajo, Runnable accion) {
            this.icono = icono;
            this.titulo = titulo;
            this.subtitulo = subtitulo;
            this.atajo = atajo;
            this.accion = accion;
        }

        public Ikon getIcono() {
            return icono;
        }

        public String getTitulo() {
            return titulo;
        }

        public String getSubtitulo() {
            return subtitulo;
        }

        public String getAtajo() {
            return atajo;
        }

        public Runnable getAccion() {
            return accion;
        }

        /**
         * Indica si la fila encaja con la consulta, sin distinguir mayúsculas
         * ni tildes.
         *
         * @param consultaNormalizada Consulta pasada por
         * {@link TextoUtil#normalizarBusqueda(String)}.
         * @return {@code true} si el título o el subtítulo la contienen.
         */
        public boolean coincide(String consultaNormalizada) {
            return TextoUtil.contiene(titulo, consultaNormalizada) || TextoUtil.contiene(subtitulo, consultaNormalizada);
        }
    }

    /**
     * Convierte una combinación en formato JavaFX ({@code Shortcut+N},
     * {@code F1}) al texto que se ve en el sistema actual.
     *
     * @param combinacion Combinación de teclas.
     * @return «⌘N» en macOS o «Ctrl+N» en Windows/Linux.
     */
    public static String textoAtajo(String combinacion) {
        return textoAtajo(combinacion, System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac"));
    }

    static String textoAtajo(String combinacion, boolean mac) {
        if (combinacion == null || combinacion.isBlank()) {
            return null;
        }
        String prefijo = "Shortcut+";
        if (combinacion.startsWith(prefijo)) {
            String tecla = combinacion.substring(prefijo.length());
            return mac ? "⌘" + tecla : "Ctrl+" + tecla;
        }
        return combinacion;
    }

    /**
     * Comandos fijos de la aplicación. Los atajos son los mismos que registran
     * el menú principal y {@code PrimaryController}.
     */
    static List<PaletaItem> comandos(PrimaryController c) {
        List<PaletaItem> lista = new ArrayList<>();
        lista.add(comando(Feather.SEARCH, "palette.cmd.search", "Buscar en mi biblioteca", "Filtrar el catálogo por título, autor o género", "Shortcut+F", c::buscarEnBiblioteca));
        lista.add(comando(Feather.PLUS_CIRCLE, "palette.cmd.add", "Añadir nuevo libro", "Buscar en internet o registrar manualmente", "Shortcut+N", c::irAGestionLibros));
        lista.add(comando(Feather.CAMERA, "palette.cmd.scan", "Escanear código de barras", "Usar la cámara para capturar el ISBN", null, c::abrirEscaner));
        lista.add(comando(Feather.SETTINGS, "palette.cmd.config", "Configuración y preferencias", "Tema, idioma, NextCloud y opciones", "Shortcut+,", c::abrirConfiguracion));
        lista.add(comando(Feather.BAR_CHART_2, "palette.cmd.stats", "Estadísticas de la biblioteca", "Gráficos de géneros y estados de lectura", null, c::mostrarEstadisticas));
        lista.add(comando(Feather.FILE_TEXT, "palette.cmd.pdf", "Exportar a PDF", "Generar un informe para imprimir o compartir", null, c::exportarPDF));
        lista.add(comando(Feather.GLOBE, "palette.cmd.web", "Exportar catálogo web", "Crear una página HTML con tu biblioteca", null, c::exportarWeb));
        lista.add(comando(Feather.COPY, "palette.cmd.duplicates", "Buscar duplicados", "Libros repetidos por ISBN o título", null, c::buscarDuplicados));
        lista.add(comando(Feather.BOOK, "palette.cmd.my_books", "Ir a Mis libros", "Explorar el catálogo principal", "Shortcut+1", () -> c.seleccionarPestanaDirecta(0)));
        lista.add(comando(Feather.USERS, "palette.cmd.loans", "Ir a Préstamos", "Gestionar los préstamos a socios", "Shortcut+L", () -> c.seleccionarPestanaDirecta(2)));
        lista.add(comando(Feather.CLOCK, "palette.cmd.history", "Ir al Historial", "Préstamos devueltos", "Shortcut+4", () -> c.seleccionarPestanaDirecta(3)));
        lista.add(comando(Feather.STAR, "palette.cmd.wishlist", "Ir a la Lista de deseos", "Tus próximas lecturas", "Shortcut+5", () -> c.seleccionarPestanaDirecta(4)));
        lista.add(comando(Feather.LAYERS, "palette.cmd.sagas", "Ir a Sagas y series", "Colecciones agrupadas", "Shortcut+6", () -> c.seleccionarPestanaDirecta(5)));
        lista.add(comando(Feather.HELP_CIRCLE, "palette.cmd.manual", "Manual de usuario", "Ayuda y guía de uso", "F1", c::mostrarAyudaManual));
        return lista;
    }

    private static PaletaItem comando(Ikon icono, String clave, String titulo, String subtitulo, String atajo, Runnable accion) {
        return new PaletaItem(icono,
                LanguageManager.getString(clave + ".title", titulo),
                LanguageManager.getString(clave + ".sub", subtitulo),
                textoAtajo(atajo), accion);
    }

    /**
     * Filtra comandos y libros con la consulta, sin distinguir mayúsculas ni
     * tildes.
     *
     * @param comandos Comandos fijos.
     * @param libros Libros de la biblioteca (puede ser {@code null}).
     * @param consulta Texto tal cual lo escribe el usuario.
     * @param abrirLibro Acción que abre la ficha de un libro.
     * @return Comandos que coinciden seguidos de, como mucho,
     * {@value #MAX_LIBROS} libros.
     */
    static List<PaletaItem> filtrar(List<PaletaItem> comandos, List<Libro> libros, String consulta,
            java.util.function.Consumer<Libro> abrirLibro) {
        String q = TextoUtil.normalizarBusqueda(consulta);
        List<PaletaItem> items = new ArrayList<>();
        for (PaletaItem cmd : comandos) {
            if (cmd.coincide(q)) {
                items.add(cmd);
            }
        }
        if (libros != null && !q.isEmpty()) {
            int encontrados = 0;
            for (Libro l : libros) {
                if (TextoUtil.contiene(l.getTitulo(), q) || TextoUtil.contiene(l.getAutor(), q) || TextoUtil.contiene(l.getGenero(), q)) {
                    String autor = l.getAutor() != null && !l.getAutor().isBlank()
                            ? l.getAutor() : LanguageManager.getString("palette.author_unknown", "Autor desconocido");
                    items.add(new PaletaItem(Feather.BOOK_OPEN, l.getTitulo(), autor + " • " + l.getEstadoLecturaEnum().getEtiqueta(),
                            null, () -> abrirLibro.accept(l)));
                    if (++encontrados >= MAX_LIBROS) {
                        break;
                    }
                }
            }
        }
        return items;
    }

    public static void mostrar(PrimaryController mainController) {
        if (mainController == null) {
            return;
        }
        Window owner = mainController.getWindow();

        Stage stage = new Stage();
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            stage.initOwner(owner);
        }

        VBox root = new VBox(10);
        root.setPrefWidth(580);
        root.setMaxWidth(580);
        root.setStyle("-fx-background-color: -color-bg-default; -fx-background-radius: 14; -fx-border-color: -color-border-default; -fx-border-radius: 14; -fx-border-width: 1px; -fx-effect: dropshadow(gaussian, rgba(0, 0, 0, 0.35), 24, 0, 0, 8); -fx-padding: 16;");

        // Fila de búsqueda
        HBox boxBusqueda = new HBox(10);
        boxBusqueda.setAlignment(Pos.CENTER_LEFT);
        boxBusqueda.setStyle("-fx-padding: 4 6;");

        FontIcon iconLupa = new FontIcon(Feather.SEARCH);
        iconLupa.setIconSize(16);
        iconLupa.setStyle("-fx-icon-color: -color-fg-muted;");

        TextField txtBusqueda = new TextField();
        txtBusqueda.setPromptText(LanguageManager.getString("ui.buscar_libro_autor_o_comando_ej", "Buscar libro, autor o comando (ej. 'Quijote', 'Añadir', 'PDF', 'Configuración')..."));
        txtBusqueda.setAccessibleText(LanguageManager.getString("menu.command_palette", "Paleta de comandos"));
        txtBusqueda.setStyle("-fx-background-color: transparent; -fx-font-size: 14px; -fx-padding: 4; -fx-border-width: 0;");
        HBox.setHgrow(txtBusqueda, Priority.ALWAYS);

        Label badgeK = new Label(LanguageManager.getString("ui.esc_para_cerrar", "ESC para cerrar"));
        badgeK.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-fg-muted; -fx-background-color: -color-bg-subtle; -fx-padding: 2 6; -fx-background-radius: 6;");

        boxBusqueda.getChildren().addAll(iconLupa, txtBusqueda, badgeK);

        Separator sep = new Separator();

        // Lista de resultados
        ListView<PaletaItem> listaResultados = new ListView<>();
        listaResultados.setPrefHeight(320);
        listaResultados.setStyle("-fx-background-color: transparent; -fx-border-width: 0;");

        listaResultados.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(PaletaItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setAccessibleText(null);
                } else {
                    HBox fila = new HBox(12);
                    fila.setAlignment(Pos.CENTER_LEFT);
                    fila.setPadding(new Insets(6, 8, 6, 8));

                    FontIcon icono = new FontIcon(item.getIcono());
                    icono.setIconSize(16);
                    icono.setStyle("-fx-icon-color: -color-accent-fg;");

                    VBox textos = new VBox(2);
                    Label lblTitulo = new Label(item.getTitulo());
                    lblTitulo.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: -color-fg-default;");

                    Label lblSub = new Label(item.getSubtitulo());
                    lblSub.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-fg-muted;");
                    textos.getChildren().addAll(lblTitulo, lblSub);
                    HBox.setHgrow(textos, Priority.ALWAYS);

                    fila.getChildren().addAll(icono, textos);

                    if (item.getAtajo() != null) {
                        Label lblAtajo = new Label(item.getAtajo());
                        lblAtajo.setStyle("-fx-font-size: 10px; -fx-text-fill: -color-fg-muted; -fx-background-color: -color-bg-subtle; -fx-padding: 2 6; -fx-background-radius: 6; -fx-border-color: -color-border-subtle; -fx-border-radius: 6;");
                        fila.getChildren().add(lblAtajo);
                    }

                    setGraphic(fila);
                    setText(null);
                    setAccessibleText(item.getTitulo() + ", " + item.getSubtitulo());
                }
            }
        });

        List<PaletaItem> comandosBase = comandos(mainController);

        Runnable actualizarFiltro = () -> {
            List<PaletaItem> items = filtrar(comandosBase, mainController.getListaLibrosCompleta(),
                    txtBusqueda.getText(), mainController::abrirDetalleLibroDirecto);
            listaResultados.setItems(FXCollections.observableArrayList(items));
            if (!items.isEmpty()) {
                listaResultados.getSelectionModel().select(0);
            }
        };

        txtBusqueda.textProperty().addListener((obs, oldVal, newVal) -> actualizarFiltro.run());
        actualizarFiltro.run();

        // Ejecutar selección
        Runnable ejecutarSeleccion = () -> {
            PaletaItem seleccionado = listaResultados.getSelectionModel().getSelectedItem();
            if (seleccionado != null) {
                stage.close();
                Platform.runLater(() -> seleccionado.getAccion().run());
            }
        };

        txtBusqueda.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) {
                listaResultados.getSelectionModel().selectNext();
                e.consume();
            } else if (e.getCode() == KeyCode.UP) {
                listaResultados.getSelectionModel().selectPrevious();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                ejecutarSeleccion.run();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                stage.close();
                e.consume();
            }
        });

        listaResultados.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                ejecutarSeleccion.run();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                stage.close();
                e.consume();
            }
        });

        listaResultados.setOnMouseClicked(e -> {
            if (e.getClickCount() == 1) {
                ejecutarSeleccion.run();
            }
        });

        // Pie informativo
        HBox pie = new HBox(15);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setStyle("-fx-padding: 4 6 0 6;");

        Label hintFlechas = new Label(LanguageManager.getString("ui.para_navegar", "↑↓ para navegar"));
        hintFlechas.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-fg-muted;");
        Label hintEnter = new Label(LanguageManager.getString("ui.enter_para_abrir", "↵ Enter para abrir"));
        hintEnter.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-fg-muted;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label hintSpotlight = new Label(LanguageManager.getString("ui.bibliohouse_spotlight", "BiblioHouse Spotlight"));
        hintSpotlight.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-accent-fg; -fx-font-weight: bold;");

        pie.getChildren().addAll(hintFlechas, hintEnter, spacer, hintSpotlight);

        root.getChildren().addAll(boxBusqueda, sep, listaResultados, pie);

        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        if (owner != null && owner.getScene() != null) {
            scene.getStylesheets().addAll(owner.getScene().getStylesheets());
        }
        // Mismo tema, alto contraste y densidad que la ventana principal
        App.registerScene(scene);

        stage.setScene(scene);
        if (owner != null) {
            // Centrada en horizontal sobre la ventana principal, en su tercio superior
            stage.setOnShown(e -> {
                stage.setX(owner.getX() + (owner.getWidth() - stage.getWidth()) / 2);
                stage.setY(owner.getY() + Math.max(40, (owner.getHeight() - stage.getHeight()) / 4));
            });
        }
        stage.show();
        txtBusqueda.requestFocus();
    }
}
