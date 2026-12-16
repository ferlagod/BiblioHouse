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
import com.bibliohouse.logic.LanguageManager;
import com.bibliohouse.logic.JsonManager;
import com.bibliohouse.logic.Socio;
import com.bibliohouse.utils.CarnetGenerator;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.FileChooser;

/**
 * Controlador para la gestión general de la lista de socios. Muestra la tabla
 * de socios y permite añadir, editar o eliminarlos.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public class SociosManagerController {

    private static final java.util.logging.Logger LOGGER = java.util.logging.Logger.getLogger(SociosManagerController.class.getName());

    @FXML
    private TableView<Socio> tablaSocios;
    @FXML
    private TableColumn<Socio, Integer> colNumero;
    @FXML
    private TableColumn<Socio, String> colNombre;
    @FXML
    private TableColumn<Socio, String> colApellidos;
    @FXML
    private TableColumn<Socio, String> colDni;
    @FXML
    private TableColumn<Socio, String> colDomicilio;
    private ObservableList<Socio> listaSocios;
    private JsonManager jsonManager;
    private PrimaryController mainController; // Referencia al controlador principal para refrescar

    /**
     * Inicializa el controlador. Configura las columnas de la tabla de socios.
     */
    @FXML
    public void initialize() {
        // Configurar columnas
        colNumero.setCellValueFactory(new PropertyValueFactory<>("numeroSocio"));
        colNombre.setCellValueFactory(new PropertyValueFactory<>("nombre"));
        colApellidos.setCellValueFactory(new PropertyValueFactory<>("apellidos"));
        colDni.setCellValueFactory(new PropertyValueFactory<>("dni"));
        colDomicilio.setCellValueFactory(new PropertyValueFactory<>("domicilio"));

        // Permite doble clic para editar
        tablaSocios.setRowFactory(tv -> {
            TableRow<Socio> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    editarSocio(null);
                }
            });
            return row;
        });

        // Context Menu
        ContextMenu contextMenu = new ContextMenu();

        MenuItem itemPrestar = new MenuItem(LanguageManager.getString("ui.prestar_a_este_usuario", "Prestar a este usuario"));
        itemPrestar.setOnAction(e -> {
            Socio selected = tablaSocios.getSelectionModel().getSelectedItem();
            if (selected != null && mainController != null) {
                mainController.prepararPrestamoSocio(selected);
                cerrarVentana(null);
            }
        });

        MenuItem itemEditar = new MenuItem(LanguageManager.getString("ui.editar_2", "Editar"));
        itemEditar.setOnAction(e -> editarSocio(null));

        MenuItem itemImprimir = new MenuItem(LanguageManager.getString("ui.imprimir_carnet_pdf", "Imprimir Carnet (PDF)"));
        itemImprimir.setOnAction(e -> imprimirCarnets(null));

        MenuItem itemEliminar = new MenuItem(LanguageManager.getString("ui.eliminar", "Eliminar"));
        itemEliminar.getStyleClass().add("danger-menu-item");
        itemEliminar.setOnAction(e -> eliminarSocio(null));

        contextMenu.getItems().addAll(itemPrestar, new SeparatorMenuItem(), itemEditar, new SeparatorMenuItem(), itemImprimir, new SeparatorMenuItem(), itemEliminar);
        tablaSocios.setContextMenu(contextMenu);
    }

    /**
     * Inicializa los datos del controlador con la lista de socios y referencias
     * necesarias.
     *
     * @param socios Lista de socios a mostrar.
     * @param manager Gestor de JSON para guardar cambios.
     * @param controller Referencia al controlador principal.
     */
    public void initData(List<Socio> socios, JsonManager manager, PrimaryController controller) {
        this.jsonManager = manager;
        this.mainController = controller;
        // Creamos una observable list a partir de la lista que viene del controlador
        // principal (por referencia)
        this.listaSocios = FXCollections.observableArrayList(socios);
        tablaSocios.setItems(this.listaSocios);
        tablaSocios.refresh();
    }

    /**
     * Abre la ventana de edición para el socio seleccionado.
     *
     * @param event El evento del botón Editar.
     */
    @FXML
    private void editarSocio(ActionEvent event) {
        Socio socioSeleccionado = tablaSocios.getSelectionModel().getSelectedItem();
        if (socioSeleccionado == null) {
            mostrarAlerta(LanguageManager.getString("ui.seleccion_requerida", "Selección Requerida"), LanguageManager.getString("ui.por_favor_selecciona_un_socio_para", "Por favor, selecciona un socio para editar."));
            return;
        }

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("gestion_socios.fxml"));
            loader.setResources(App.getBundle());
            Parent root = loader.load();

            GestionSociosController controller = loader.getController();

            // Llama al método para configurar el controlador en modo EDICIÓN
            controller.setSocioToEdit(socioSeleccionado);

            Stage stage = new Stage();
            stage.setTitle(LanguageManager.getString("ui.editar_socio", "Editar Socio: ") + socioSeleccionado.getNombreCompleto());
            stage.setScene(GeometriaVentana.crearEscena(root));
            GeometriaVentana.ajustarAPantalla(stage);
            stage.initModality(Modality.WINDOW_MODAL);
            stage.initOwner(tablaSocios.getScene().getWindow());
            stage.showAndWait();

            // Al cerrar, si se guardó, refrescamos
            if (controller.isGuardado()) {
                // Como los objetos en Java se pasan por referencia, socioSeleccionado ya está
                // modificado.
                // Simplemente guardamos toda la lista en JSON y refrescamos la UI.
                jsonManager.guardarSocios(listaSocios);
                tablaSocios.refresh(); // Refresca la tabla
                mainController.recargarDatosPrestamos(); // Notifica al principal para refrescar combos/tablas
            }

        } catch (IOException e) {
            mostrarAlerta(LanguageManager.getString("ui.error", "Error"), LanguageManager.getString("ui.no_se_pudo_cargar_la_ventana", "No se pudo cargar la ventana de edición."));
        }
    }

    /**
     * Elimina el socio seleccionado de la lista. Verifica que no tenga
     * préstamos activos.
     *
     * @param event El evento del botón Eliminar.
     */
    @FXML
    private void eliminarSocio(ActionEvent event) {
        Socio socioSeleccionado = tablaSocios.getSelectionModel().getSelectedItem();
        if (socioSeleccionado == null) {
            mostrarAlerta(LanguageManager.getString("ui.seleccion_requerida", "Selección Requerida"), LanguageManager.getString("ui.por_favor_selecciona_un_socio_para_2", "Por favor, selecciona un socio para eliminar."));
            return;
        }

        // Comprobación de préstamos activos
        // Usamos el método getListaPrestamos() del PrimaryController
        boolean hasActiveLoans = mainController.getListaPrestamos().stream()
                .anyMatch(p -> p.getNumeroSocio() == socioSeleccionado.getNumeroSocio()
                && p.getFechaDevolucion() == null);

        if (hasActiveLoans) {
            mostrarAlerta(LanguageManager.getString("ui.error_de_eliminacion", "Error de Eliminación"),
                    LanguageManager.getString("ui.no_puedes_eliminar_a_este_socio", "No puedes eliminar a este socio porque tiene préstamos activos pendientes de devolución."));
            return;
        }

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(LanguageManager.getString("ui.confirmar_eliminacion", "Confirmar Eliminación"));
        alert.setHeaderText(LanguageManager.getString("ui.eliminar_a", "Eliminar a ") + socioSeleccionado.getNombreCompleto());
        alert.setContentText(LanguageManager.getString("ui.estas_seguro_de_que_quieres_eliminar", "¿Estás seguro de que quieres eliminar a este socio? Esta acción es permanente."));

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            listaSocios.remove(socioSeleccionado);
            jsonManager.guardarSocios(listaSocios);
            mainController.recargarDatosPrestamos(); // Notifica al principal
            mostrarAlerta(LanguageManager.getString("ui.eliminacion_completa", "Eliminación Completa"), LanguageManager.getString("ui.el_socio_ha_sido_eliminado_correctamente", "El socio ha sido eliminado correctamente."));
        }
    }

    /**
     * Genera un PDF con el carnet del socio seleccionado. Si no hay ninguno
     * seleccionado, avisa al usuario.
     *
     * * @param event El evento del botón.
     */
    @FXML
    private void imprimirCarnets(ActionEvent event) {
        // 1. Obtener el socio seleccionado en la tabla
        Socio socioSeleccionado = tablaSocios.getSelectionModel().getSelectedItem();

        // 2. Comprobar si hay selección
        if (socioSeleccionado == null) {
            mostrarAlerta(LanguageManager.getString("ui.seleccion_requerida", "Selección Requerida"), LanguageManager.getString("ui.por_favor_selecciona_un_socio_de", "Por favor, selecciona un socio de la lista para imprimir su carnet."));
            return;
        }

        // 3. Preparar el guardado del archivo
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(LanguageManager.getString("ui.guardar_carnet_en_pdf", "Guardar Carnet en PDF"));
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivos PDF", "*.pdf"));
        // Sugerir un nombre de archivo personalizado con el nombre del socio
        fileChooser.setInitialFileName("Carnet_" + com.bibliohouse.utils.RutasSeguras.nombreArchivoSeguro(socioSeleccionado.getNombre(), "socio") + ".pdf");

        File file = fileChooser.showSaveDialog(tablaSocios.getScene().getWindow());

        if (file != null) {
            CarnetGenerator generator = new CarnetGenerator();
            try {
                // 4. Crear una lista que contenga SOLO al socio seleccionado
                List<Socio> listaUnSocio = java.util.Collections.singletonList(socioSeleccionado);

                // Generar el PDF pasándole esa lista de uno solo
                generator.generarCarnetsPDF(listaUnSocio, file);

                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle(LanguageManager.getString("ui.exito", "Éxito"));
                alert.setHeaderText(LanguageManager.getString("ui.carnet_generado_correctamente", "Carnet generado correctamente"));
                alert.setContentText(LanguageManager.getString("ui.el_carnet_de", "El carnet de ") + socioSeleccionado.getNombreCompleto() + LanguageManager.getString("ui.se_ha_guardado_en_n", " se ha guardado en:\n") + file.getAbsolutePath());
                alert.showAndWait();

            } catch (IOException e) {
                LOGGER.log(java.util.logging.Level.WARNING, "Error mostrado al usuario", e);
                mostrarAlerta(LanguageManager.getString("ui.error", "Error"), LanguageManager.getString("ui.ocurrio_un_error_al_generar_el", "Ocurrió un error al generar el PDF: ") + MensajesError.amigable(e));
            }
        }
    }

    /**
     * Cierra la ventana de gestión de socios.
     *
     * @param event El evento del botón Cerrar.
     */
    @FXML
    private void cerrarVentana(ActionEvent event) {
        Stage stage = (Stage) tablaSocios.getScene().getWindow();
        stage.close();
    }

    /**
     * Muestra una alerta al usuario.
     *
     * @param titulo Título de la alerta.
     * @param contenido Mensaje de la alerta.
     */
    private void mostrarAlerta(String titulo, String contenido) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(contenido);
        alert.showAndWait();
    }
}
