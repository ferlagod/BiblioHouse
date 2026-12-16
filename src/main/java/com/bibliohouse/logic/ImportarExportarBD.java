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
package com.bibliohouse.logic;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * Clase encargada de gestionar la importación y exportación de la base de datos
 * de libros en formato JSON. Proporciona diálogos para seleccionar archivos y
 * opciones para añadir o reemplazar los datos existentes.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public class ImportarExportarBD {

    /**
     * Exporta la lista completa de libros a un archivo JSON seleccionado por el
     * usuario. Muestra un diálogo para guardar el archivo y notifica el
     * resultado de la operación.
     *
     * @param ownerWindow Ventana propietaria para el diálogo de guardado.
     * @param jsonManager Gestor de persistencia para realizar la exportación.
     * @param listaLibrosCompleta Lista completa de libros a exportar.
     */
    public void exportarBaseDatos(Window ownerWindow, JsonManager jsonManager, List<Libro> listaLibrosCompleta) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(LanguageManager.getString("io.export.title", "Exportar copia de seguridad"));
        fileChooser.setInitialFileName("biblioteca_backup.json");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON", "*.json"));
        File archivo = fileChooser.showSaveDialog(ownerWindow);

        if (archivo != null) {
            boolean ok = jsonManager.exportarLibros(archivo, new ArrayList<>(listaLibrosCompleta));
            if (ok) {
                mostrarAlerta(LanguageManager.getString("ui.exito", "Éxito"), LanguageManager.getString("io.export.ok", "Copia guardada correctamente."));
            } else {
                mostrarAlerta(LanguageManager.getString("ui.error", "Error"), LanguageManager.getString("io.export.error", "Fallo al exportar."));
            }
        }
    }

    /**
     * Importa libros desde un archivo JSON seleccionado por el usuario. Muestra
     * un diálogo para abrir el archivo y otro para elegir entre añadir los
     * libros a los existentes o reemplazarlos por completo. Finalmente, guarda
     * los cambios y actualiza la interfaz de usuario si se proporciona un
     * callback.
     *
     * @param ownerWindow Ventana propietaria para los diálogos.
     * @param jsonManager Gestor de persistencia para realizar la importación.
     * @param listaLibrosCompleta Lista observable de libros que se actualizará.
     * @param onUpdateUI Callback opcional para actualizar la interfaz de
     * usuario después de la importación.
     */
    public void importarBaseDatos(Window ownerWindow, JsonManager jsonManager,
            ObservableList<Libro> listaLibrosCompleta, Runnable onUpdateUI) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(LanguageManager.getString("io.import.title", "Importar base de datos"));
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON", "*.json"));
        File archivo = fileChooser.showOpenDialog(ownerWindow);

        if (archivo != null) {
            List<Libro> importados = jsonManager.importarLibrosDesdeArchivo(archivo);
            if (importados != null && !importados.isEmpty()) {
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                alert.setTitle(LanguageManager.getString("io.import.dialog", "Importar"));
                alert.setHeaderText(String.format(LanguageManager.getString("io.import.summary",
                        "El archivo contiene %d libros. Tu biblioteca tiene ahora %d."), importados.size(), listaLibrosCompleta.size()));
                alert.setContentText(LanguageManager.getString("io.import.question", "¿Añadir a los existentes o reemplazar todo?"));

                ButtonType btnAdd = new ButtonType(LanguageManager.getString("io.import.add", "Añadir"));
                ButtonType btnReplace = new ButtonType(LanguageManager.getString("io.import.replace", "Reemplazar"));
                ButtonType btnCancel = new ButtonType(LanguageManager.getString("common.cancel", "Cancelar"), ButtonBar.ButtonData.CANCEL_CLOSE);

                alert.getButtonTypes().setAll(btnAdd, btnReplace, btnCancel);

                Optional<ButtonType> res = alert.showAndWait();
                if (res.isPresent() && res.get() == btnReplace && !listaLibrosCompleta.isEmpty()
                        && !confirmarReemplazo(listaLibrosCompleta.size(), importados.size())) {
                    return;
                }
                if (res.isPresent()) {
                    if (res.get() == btnAdd) {
                        listaLibrosCompleta.addAll(importados);
                    } else if (res.get() == btnReplace) {
                        listaLibrosCompleta.setAll(importados);
                    }

                    if (res.get() != btnCancel) {
                        jsonManager.guardarLibros(new ArrayList<>(listaLibrosCompleta));
                        // Ejecutar callback para actualizar la interfaz
                        if (onUpdateUI != null) {
                            onUpdateUI.run();
                        }
                    }
                }
            } else {
                mostrarAlerta(LanguageManager.getString("io.import.dialog", "Importar"),
                        LanguageManager.getString("io.import.empty", "El archivo no contiene libros válidos. No se ha cambiado nada."));
            }
        }
    }

    /**
     * Pide una segunda confirmación antes de reemplazar la biblioteca, diciendo
     * cuántos libros se van a borrar. El botón por defecto es Cancelar.
     *
     * @param actuales Libros que hay ahora en la biblioteca.
     * @param nuevos Libros que se van a cargar.
     * @return {@code true} si el usuario confirma.
     */
    private boolean confirmarReemplazo(int actuales, int nuevos) {
        Alert aviso = new Alert(Alert.AlertType.WARNING);
        aviso.setTitle(LanguageManager.getString("io.import.replace", "Reemplazar"));
        aviso.setHeaderText(String.format(LanguageManager.getString("io.import.replace.header",
                "Se borrarán los %d libros de tu biblioteca"), actuales));
        aviso.setContentText(String.format(LanguageManager.getString("io.import.replace.body",
                "Se sustituirán por los %d libros del archivo. Esta acción no se puede deshacer."), nuevos));
        ButtonType btnSi = new ButtonType(LanguageManager.getString("io.import.replace.confirm", "Borrar y reemplazar"), ButtonBar.ButtonData.OK_DONE);
        ButtonType btnNo = new ButtonType(LanguageManager.getString("common.cancel", "Cancelar"), ButtonBar.ButtonData.CANCEL_CLOSE);
        aviso.getButtonTypes().setAll(btnNo, btnSi);
        ((javafx.scene.control.Button) aviso.getDialogPane().lookupButton(btnSi)).setDefaultButton(false);
        ((javafx.scene.control.Button) aviso.getDialogPane().lookupButton(btnNo)).setDefaultButton(true);
        return aviso.showAndWait().orElse(btnNo) == btnSi;
    }

    /**
     * Muestra una alerta informativa al usuario. Se ejecuta en el hilo de
     * JavaFX para garantizar que se muestre correctamente incluso si se llama
     * desde otro hilo.
     *
     * @param titulo Título de la alerta.
     * @param mensaje Contenido del mensaje a mostrar.
     */
    private void mostrarAlerta(String titulo, String mensaje) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle(titulo);
            alert.setHeaderText(null);
            alert.setContentText(mensaje);
            alert.showAndWait();
        });
    }
}
