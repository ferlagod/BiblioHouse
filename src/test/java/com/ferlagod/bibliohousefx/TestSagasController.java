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

import com.bibliohouse.logic.Libro;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.FlowPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * La vista de sagas tolera una lista nula y no acumula listeners al refrescar.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
class TestSagasController {

    @BeforeAll
    static void initJavaFX() {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
            // Toolkit ya inicializado
        }
    }

    private static void poner(Object destino, String campo, Object valor) throws Exception {
        Field f = SagasController.class.getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    private static void enHiloFx(Runnable r) throws Exception {
        CountDownLatch fin = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                error.set(t);
            } finally {
                fin.countDown();
            }
        });
        assertTrue(fin.await(10, TimeUnit.SECONDS));
        if (error.get() != null) {
            throw new AssertionError(error.get());
        }
    }

    @Test
    void testListaNulaYRefrescosSinListenersDuplicados() throws Exception {
        SagasController c = new SagasController();
        ListView<String> lista = new ListView<>();
        Label titulo = new Label();
        FlowPane panel = new FlowPane();
        poner(c, "listaSagas", lista);
        poner(c, "lblTituloSaga", titulo);
        poner(c, "lblResumenSaga", new Label());
        poner(c, "panelLibros", panel);

        Libro l = new Libro();
        l.setTitulo("Tomo 1");
        l.setSerie("Mi Saga");
        l.setOrdenEnSerie(1);
        List<Libro> libros = new ArrayList<>(List.of(l));
        AtomicInteger dibujados = new AtomicInteger();

        enHiloFx(() -> {
            c.initData(null);
            assertTrue(lista.getItems().isEmpty());
            for (int i = 0; i < 5; i++) {
                c.initData(libros);
            }
            panel.getChildren().addListener((ListChangeListener<Node>) ch -> {
                while (ch.next()) {
                    if (ch.wasAdded()) {
                        dibujados.addAndGet(ch.getAddedSize());
                    }
                }
            });
            lista.getSelectionModel().select("Mi Saga");
            assertEquals("Mi Saga", titulo.getText());
        });
        // El panel se rellena en un runLater posterior
        enHiloFx(() -> {
        });
        assertEquals(1, dibujados.get(), "La saga se dibuja una sola vez por selección");
    }
}
