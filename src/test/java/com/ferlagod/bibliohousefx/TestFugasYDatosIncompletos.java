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

import com.bibliohouse.logic.JsonManager;
import com.bibliohouse.logic.Libro;
import com.bibliohouse.logic.LibroService;
import com.bibliohouse.logic.Socio;
import com.bibliohouse.utils.CarnetGenerator;
import com.bibliohouse.utils.ImageLoader;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.image.ImageView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Libros con datos incompletos (sin autor, género o ISBN válido) y liberación
 * de animaciones y recursos.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
class TestFugasYDatosIncompletos {

    @TempDir
    File tempDir;

    @BeforeAll
    static void initJavaFX() {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
            // Toolkit ya inicializado
        }
    }

    private static Libro libro(String titulo, String autor, String isbn) {
        Libro l = new Libro();
        l.setTitulo(titulo);
        l.setAutor(autor);
        l.setIsbn(isbn);
        return l;
    }

    @Test
    void testEstadisticasConAutorYGeneroNulos() {
        Libro l = libro("Sin datos", null, null);
        l.setGenero(null);
        assertNotNull(EstadisticasController.autorDe(l));
        assertNotNull(EstadisticasController.generoDe(l));
        assertEquals("Ana", EstadisticasController.autorDe(libro("x", " Ana ", null)));
    }

    @Test
    void testDuplicadosNoFusionaIsbnInvalidos() throws Exception {
        List<Libro> libros = new ArrayList<>(List.of(
                libro("Uno", "A", "N/A"),
                libro("Dos", "B", "---"),
                libro("Tres", "C", "978-84-376-0494-7"),
                libro("Tres (otra edición)", "C", "9788437604947"),
                libro("Cuatro", "D", "843760494x"),
                libro("Cuatro bis", "D", "843760494X")));
        JsonManager jm = new JsonManager(new File(tempDir, "d").getAbsolutePath());
        LibroService servicio = new LibroService(jm, libros);
        servicio.buscarYFusionarDuplicados();
        jm.shutdown();
        assertEquals(4, libros.size(), "Solo se fusionan los ISBN válidos que coinciden (también con 'x' minúscula)");
        assertTrue(libros.stream().anyMatch(l -> "Uno".equals(l.getTitulo())));
        assertTrue(libros.stream().anyMatch(l -> "Dos".equals(l.getTitulo())));
    }

    @Test
    void testCarnetsVariasPaginas() throws Exception {
        List<Socio> socios = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            socios.add(new Socio("Nombre" + i, "Apellido", "", "", i));
        }
        File pdf = new File(tempDir, "carnets.pdf");
        new CarnetGenerator().generarCarnetsPDF(socios, pdf);
        assertTrue(pdf.length() > 0);
    }

    @Test
    void testCancelarDetieneSkeleton() throws Exception {
        CountDownLatch fin = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                ImageView iv = new ImageView();
                // URL no resoluble: la carga queda en marcha con el skeleton
                ImageLoader.load("https://bibliohouse.invalid/portada.jpg", iv, 28, 40);
                ImageLoader.cancelar(iv);
                assertNull(iv.getImage());
                assertEquals(1.0, iv.getOpacity());
                assertTrue(iv.getProperties().values().stream()
                        .noneMatch(v -> v instanceof javafx.animation.Animation));
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                fin.countDown();
            }
        });
        assertTrue(fin.await(10, TimeUnit.SECONDS));
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
    }
}
