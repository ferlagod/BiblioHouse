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
import javafx.geometry.Rectangle2D;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprueba cómo se encajan las ventanas en la pantalla y cuándo se descarta
 * una posición guardada.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class TestGeometriaVentana {

    private static final Rectangle2D PORTATIL = new Rectangle2D(0, 25, 1366, 713);
    private static final Rectangle2D EXTERNA = new Rectangle2D(1366, 0, 1920, 1050);

    @Test
    @DisplayName("Un diálogo más alto que la pantalla se recorta y queda dentro")
    public void testDialogoDemasiadoAlto() {
        Rectangle2D r = GeometriaVentana.encajar(new Rectangle2D(300, 40, 820, 900), PORTATIL);
        assertEquals(713, r.getHeight());
        assertEquals(25, r.getMinY());
        assertEquals(820, r.getWidth());
        assertEquals(300, r.getMinX());
    }

    @Test
    @DisplayName("Una ventana que se sale por la derecha o por abajo se desplaza dentro")
    public void testVentanaFueraDeLosBordes() {
        Rectangle2D r = GeometriaVentana.encajar(new Rectangle2D(1200, 600, 500, 400), PORTATIL);
        assertEquals(866, r.getMinX());
        assertEquals(338, r.getMinY());
        Rectangle2D dentro = new Rectangle2D(100, 100, 400, 300);
        assertEquals(dentro, GeometriaVentana.encajar(dentro, PORTATIL), "Si ya cabe no se toca");
    }

    @Test
    @DisplayName("Se reconoce la pantalla donde estaba la ventana y se descarta si ya no está conectada")
    public void testPantallaDeLaPosicionGuardada() {
        Rectangle2D enExterna = new Rectangle2D(1500, 100, 1200, 800);
        assertEquals(EXTERNA, GeometriaVentana.zonaDeTitulo(enExterna, List.of(PORTATIL, EXTERNA)));
        assertNull(GeometriaVentana.zonaDeTitulo(enExterna, List.of(PORTATIL)),
                "Con el monitor externo desconectado la posición no sirve");
        assertNull(GeometriaVentana.zonaDeTitulo(new Rectangle2D(100, -500, 800, 600), List.of(PORTATIL)),
                "Con la barra de título por encima de la pantalla no se podría mover");
        assertEquals(PORTATIL, GeometriaVentana.zonaDeTitulo(new Rectangle2D(-700, 100, 800, 600), List.of(PORTATIL)),
                "Basta con que se vea parte de la barra de título");
    }
}
