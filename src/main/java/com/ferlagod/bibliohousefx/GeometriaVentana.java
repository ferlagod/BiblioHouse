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

import java.util.List;
import java.util.prefs.Preferences;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * Tamaño y posición de las ventanas: recuerda dónde estaba la ventana
 * principal y evita que los diálogos sean más grandes que la pantalla (por
 * ejemplo en portátiles de 1366×768 o con escalado al 125 %).
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public final class GeometriaVentana {

    /** Tamaño mínimo de la ventana principal. */
    public static final double MIN_ANCHO_PRINCIPAL = 900;
    public static final double MIN_ALTO_PRINCIPAL = 600;

    private static final String X = "window.x";
    private static final String Y = "window.y";
    private static final String ANCHO = "window.width";
    private static final String ALTO = "window.height";

    /** Parte de la barra de título que debe verse para poder mover la ventana. */
    private static final double MARGEN_VISIBLE = 80;

    private GeometriaVentana() {
    }

    /**
     * Crea una escena con la hoja de estilos de la aplicación y la registra para
     * que siga el tema, el alto contraste y la densidad elegidos.
     *
     * @param root Raíz de la escena.
     * @return La escena preparada.
     */
    public static Scene crearEscena(Parent root) {
        return prepararEscena(new Scene(root));
    }

    /**
     * Igual que {@link #crearEscena(Parent)} con un tamaño inicial.
     */
    public static Scene crearEscena(Parent root, double ancho, double alto) {
        return prepararEscena(new Scene(root, ancho, alto));
    }

    private static Scene prepararEscena(Scene scene) {
        String css = GeometriaVentana.class.getResource("styles.css").toExternalForm();
        if (!scene.getStylesheets().contains(css)) {
            scene.getStylesheets().add(css);
        }
        App.registerScene(scene);
        return scene;
    }

    /**
     * Ajusta la ventana a la pantalla en la que aparece en cuanto se muestra:
     * reduce el tamaño (y el mínimo) si no cabe y la mueve para que no quede
     * fuera.
     *
     * @param stage Ventana a ajustar, antes de mostrarla.
     */
    public static void ajustarAPantalla(Stage stage) {
        stage.addEventHandler(WindowEvent.WINDOW_SHOWN, e -> {
            Rectangle2D zona = zonaVisible(stage);
            stage.setMinWidth(Math.min(stage.getMinWidth(), zona.getWidth()));
            stage.setMinHeight(Math.min(stage.getMinHeight(), zona.getHeight()));
            Rectangle2D actual = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
            Rectangle2D ajustada = encajar(actual, zona);
            if (!ajustada.equals(actual)) {
                stage.setWidth(ajustada.getWidth());
                stage.setHeight(ajustada.getHeight());
                stage.setX(ajustada.getMinX());
                stage.setY(ajustada.getMinY());
            }
        });
    }

    /**
     * Aplica a la ventana principal el tamaño mínimo y la última posición y
     * tamaño guardados, si siguen cayendo en alguna pantalla conectada.
     *
     * @param stage Ventana principal, antes de mostrarla.
     * @param prefs Preferencias donde se guardó la geometría.
     */
    public static void restaurarPrincipal(Stage stage, Preferences prefs) {
        Rectangle2D primaria = Screen.getPrimary().getVisualBounds();
        stage.setMinWidth(Math.min(MIN_ANCHO_PRINCIPAL, primaria.getWidth()));
        stage.setMinHeight(Math.min(MIN_ALTO_PRINCIPAL, primaria.getHeight()));

        double ancho = prefs.getDouble(ANCHO, -1);
        double alto = prefs.getDouble(ALTO, -1);
        if (ancho <= 0 || alto <= 0) {
            return;
        }
        Rectangle2D guardada = new Rectangle2D(prefs.getDouble(X, 0), prefs.getDouble(Y, 0), ancho, alto);
        List<Rectangle2D> zonas = Screen.getScreens().stream().map(Screen::getVisualBounds).toList();
        Rectangle2D zona = zonaDeTitulo(guardada, zonas);
        if (zona == null) {
            return; // La pantalla donde estaba ya no está conectada
        }
        Rectangle2D ajustada = encajar(guardada, zona);
        stage.setX(ajustada.getMinX());
        stage.setY(ajustada.getMinY());
        stage.setWidth(Math.max(ajustada.getWidth(), stage.getMinWidth()));
        stage.setHeight(Math.max(ajustada.getHeight(), stage.getMinHeight()));
    }

    /**
     * Guarda posición y tamaño de la ventana principal. Si está maximizada,
     * minimizada o a pantalla completa se conserva lo último guardado, que es el
     * tamaño al que debe volver.
     *
     * @param stage Ventana principal.
     * @param prefs Preferencias donde guardar.
     */
    public static void guardarPrincipal(Stage stage, Preferences prefs) {
        if (stage.isMaximized() || stage.isIconified() || stage.isFullScreen()
                || stage.getWidth() <= 0 || stage.getHeight() <= 0) {
            return;
        }
        prefs.putDouble(X, stage.getX());
        prefs.putDouble(Y, stage.getY());
        prefs.putDouble(ANCHO, stage.getWidth());
        prefs.putDouble(ALTO, stage.getHeight());
    }

    /**
     * Recorta la ventana para que quepa en la zona y la desplaza dentro de ella.
     *
     * @param ventana Posición y tamaño de la ventana.
     * @param zona Zona visible de la pantalla.
     * @return Posición y tamaño ajustados.
     */
    static Rectangle2D encajar(Rectangle2D ventana, Rectangle2D zona) {
        double ancho = Math.min(ventana.getWidth(), zona.getWidth());
        double alto = Math.min(ventana.getHeight(), zona.getHeight());
        double x = Math.max(zona.getMinX(), Math.min(ventana.getMinX(), zona.getMaxX() - ancho));
        double y = Math.max(zona.getMinY(), Math.min(ventana.getMinY(), zona.getMaxY() - alto));
        return new Rectangle2D(x, y, ancho, alto);
    }

    /**
     * Pantalla en la que se ve la barra de título de la ventana.
     *
     * @param ventana Posición y tamaño guardados.
     * @param zonas Zonas visibles de las pantallas conectadas.
     * @return La zona que contiene la barra de título, o {@code null} si
     * ninguna la muestra lo bastante para poder arrastrarla.
     */
    static Rectangle2D zonaDeTitulo(Rectangle2D ventana, List<Rectangle2D> zonas) {
        Rectangle2D titulo = new Rectangle2D(ventana.getMinX(), ventana.getMinY(), ventana.getWidth(), 30);
        for (Rectangle2D zona : zonas) {
            if (zona.intersects(titulo)) {
                double visible = Math.min(titulo.getMaxX(), zona.getMaxX()) - Math.max(titulo.getMinX(), zona.getMinX());
                if (visible >= Math.min(MARGEN_VISIBLE, ventana.getWidth())
                        && ventana.getMinY() >= zona.getMinY() - 10 && ventana.getMinY() < zona.getMaxY()) {
                    return zona;
                }
            }
        }
        return null;
    }

    private static Rectangle2D zonaVisible(Window w) {
        List<Screen> pantallas = Screen.getScreensForRectangle(w.getX(), w.getY(), Math.max(1, w.getWidth()), Math.max(1, w.getHeight()));
        Screen pantalla = pantallas.isEmpty() ? Screen.getPrimary() : pantallas.get(0);
        return pantalla.getVisualBounds();
    }
}
