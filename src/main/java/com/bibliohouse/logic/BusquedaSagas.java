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

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ProgressBar;

/**
 * Clase encargada de buscar y asignar sagas a libros que no tienen serie
 * asignada. Utiliza APIs externas como Google Books y OpenLibrary para obtener
 * información sobre las sagas de los libros, y permite actualizar la interfaz
 * de usuario mediante callbacks al finalizar el proceso.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class BusquedaSagas {

    private static final long TIMEOUT_API_SEGUNDOS = 15;


    /**
     * Busca y asigna sagas a los libros que no tienen serie asignada.Muestra un
     * diálogo de confirmación y una barra de progreso durante la búsqueda.
     *
     * @param listaLibros Lista completa de libros a analizar.
     * @param jsonManager Gestor de persistencia para guardar los cambios.
     * @param onComplete Callback opcional que se ejecuta al finalizar el
     * proceso. Se usa para actualizar la interfaz de usuario.
     */
    public void buscarSagasFaltantes(List<Libro> listaLibros, JsonManager jsonManager, Runnable onComplete) {
        List<Libro> librosSinSaga = listaLibros.stream()
                .filter(l -> l.getSerie() == null || l.getSerie().trim().isEmpty())
                .collect(Collectors.toList());

        if (librosSinSaga.isEmpty()) {
            mostrarAlerta(LanguageManager.getString("sagas.search.title", "Búsqueda de sagas"), LanguageManager.getString("sagas.search.done", "Búsqueda finalizada"), LanguageManager.getString("sagas.search.none_missing", "Todos tus libros ya tienen una saga asignada."));
            return;
        }

        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        confirmacion.setTitle(LanguageManager.getString("sagas.search.online_title", "Búsqueda de sagas online"));
        confirmacion.setHeaderText(String.format(LanguageManager.getString("sagas.search.analyzing", "Analizando %d libros sin saga."), librosSinSaga.size()));
        confirmacion.setContentText(LanguageManager.getString("sagas.search.confirm", "El programa consultará bases de datos externas para intentar deducir las series. ¿Deseas continuar?"));

        if (confirmacion.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }

        Alert dialogo = new Alert(Alert.AlertType.INFORMATION);
        dialogo.setTitle(LanguageManager.getString("sagas.search.progress_title", "Buscando sagas..."));
        dialogo.setHeaderText(LanguageManager.getString("sagas.search.progress", "Procesando colección, por favor espera."));
        // Un botón Cancelar: se conservan las sagas ya encontradas
        dialogo.getDialogPane().getButtonTypes().setAll(ButtonType.CANCEL);
        int total = librosSinSaga.size();
        ProgressBar progressBar = new ProgressBar(0);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        javafx.scene.control.Label lblProgreso = new javafx.scene.control.Label(
                String.format(LanguageManager.getString("sagas.search.count", "%d de %d libros"), 0, total));
        javafx.scene.layout.VBox contenido = new javafx.scene.layout.VBox(8, progressBar, lblProgreso);
        contenido.setPrefWidth(360);
        dialogo.getDialogPane().setContent(contenido);

        java.util.concurrent.atomic.AtomicBoolean cancelado = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean terminado = new java.util.concurrent.atomic.AtomicBoolean(false);

        Thread hilo = new Thread(() -> {
            // Los libros son objetos del modelo que la UI está mostrando: aquí
            // solo se consulta la red y los cambios se aplican en el hilo FX.
            Map<Libro, Libro> encontrados = new LinkedHashMap<>();
            int procesados = 0;
            for (Libro libro : librosSinSaga) {
                if (cancelado.get() || Thread.currentThread().isInterrupted()) {
                    break;
                }
                // Intentamos por Título + Autor
                String query = libro.getTitulo() + (libro.getAutor() != null ? " " + libro.getAutor() : "");
                Libro apiLibro = buscarSagaEnApisSilencioso(query);

                // Fallback por ISBN
                if (apiLibro == null && !cancelado.get() && libro.getIsbn() != null && !libro.getIsbn().isEmpty()) {
                    apiLibro = buscarSagaEnApisSilencioso(libro.getIsbn());
                }

                if (apiLibro != null && apiLibro.getSerie() != null && !apiLibro.getSerie().isEmpty()) {
                    encontrados.put(libro, apiLibro);
                }

                final int hechos = ++procesados;
                Platform.runLater(() -> {
                    progressBar.setProgress((double) hechos / total);
                    lblProgreso.setText(String.format(LanguageManager.getString("sagas.search.count", "%d de %d libros"), hechos, total));
                });

                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break; // Cancelación: dejar de consultar la API
                }
            }

            Platform.runLater(() -> {
                terminado.set(true);
                int totalAct = aplicarSagas(encontrados);
                // 1. Guardado en segundo plano (antes bloqueaba la ventana)
                if (totalAct > 0) {
                    List<Libro> copia = new ArrayList<>(listaLibros);
                    com.bibliohouse.utils.Hilos.ejecutar(() -> jsonManager.guardarLibros(copia));
                }

                dialogo.close();

                // 2. CALLBACK: Ejecutamos el refresco de la UI definido en el controlador
                if (onComplete != null) {
                    onComplete.run();
                }

                String resultado = cancelado.get()
                        ? String.format(LanguageManager.getString("sagas.search.cancelled", "Búsqueda cancelada. Se han asignado %d sagas nuevas."), totalAct)
                        : String.format(LanguageManager.getString("sagas.search.result", "Se han asignado %d sagas nuevas."), totalAct);
                mostrarAlerta(LanguageManager.getString("sagas.search.title", "Búsqueda de sagas"), LanguageManager.getString("sagas.search.done", "Búsqueda finalizada"), resultado);
            });
        });
        dialogo.setOnHidden(e -> {
            if (!terminado.get()) {
                cancelado.set(true);
                hilo.interrupt();
            }
        });
        dialogo.show();
        hilo.setDaemon(true);
        hilo.start();
    }

    /**
     * Aplica (en el hilo FX) las sagas encontradas a los libros del modelo.
     *
     * @param encontrados libro local → resultado de la API con saga.
     * @return número de libros actualizados.
     */
    static int aplicarSagas(Map<Libro, Libro> encontrados) {
        int actualizados = 0;
        for (Map.Entry<Libro, Libro> e : encontrados.entrySet()) {
            Libro libro = e.getKey();
            Libro api = e.getValue();
            // Si el usuario asignó una saga mientras tanto, se respeta
            if (libro.getSerie() != null && !libro.getSerie().isBlank()) {
                continue;
            }
            libro.setSerie(api.getSerie());
            libro.setOrdenEnSerie(api.getOrdenEnSerie());
            libro.marcarModificado();
            actualizados++;
        }
        return actualizados;
    }

    /**
     * Busca información de saga para un libro en Google Books y OpenLibrary.
     *
     * @param query El ISBN o título del libro a buscar.
     * @return El primer libro encontrado con información de saga, o null si no
     * se encuentra.
     */
    private Libro buscarSagaEnApisSilencioso(String query) {
        try {
            // Con tope de espera: una API colgada ya no bloquea el proceso entero
            var f1 = CompletableFuture.supplyAsync(() -> GoogleBooksCliente.buscarLibros(query))
                    .exceptionally(e -> List.of())
                    .completeOnTimeout(List.of(), TIMEOUT_API_SEGUNDOS, TimeUnit.SECONDS);
            var f2 = CompletableFuture.supplyAsync(() -> OpenLibraryCliente.buscarLibros(query))
                    .exceptionally(e -> List.of())
                    .completeOnTimeout(List.of(), TIMEOUT_API_SEGUNDOS, TimeUnit.SECONDS);

            List<Libro> resultados = new ArrayList<>();
            if (f1.get() != null) {
                resultados.addAll(f1.get());
            }
            if (f2.get() != null) {
                resultados.addAll(f2.get());
            }

            return resultados.stream()
                    .filter(l -> l.getSerie() != null && !l.getSerie().isEmpty())
                    .findFirst().orElse(null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException e) {
            return null;
        }
    }

    /**
     * Muestra una alerta informativa al usuario.
     *
     * @param titulo Título de la alerta.
     * @param cabecera Cabecera de la alerta.
     * @param mensaje Contenido del mensaje.
     */
    private void mostrarAlerta(String titulo, String cabecera, String mensaje) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle(titulo);
            alert.setHeaderText(cabecera);
            alert.setContentText(mensaje);
            alert.showAndWait();
        });
    }
}
