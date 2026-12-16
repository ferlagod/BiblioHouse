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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Guardados concurrentes sin temporales compartidos y devolución de préstamos
 * antiguos sin identificador de libro.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
class TestConcurrenciaDatos {

    @TempDir
    File tempDir;

    @Test
    void testDosInstanciasGuardandoALaVezNoCorrompenNiDejanTemporales() throws Exception {
        File dir = new File(tempDir, "u");
        JsonManager a = new JsonManager(dir.getAbsolutePath());
        JsonManager b = new JsonManager(dir.getAbsolutePath());
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch inicio = new CountDownLatch(1);
        for (int i = 0; i < 40; i++) {
            final JsonManager jm = (i % 2 == 0) ? a : b;
            final int n = i;
            pool.submit(() -> {
                inicio.await();
                jm.guardarEstanterias(new ArrayList<>(List.of("E" + n)));
                jm.cargarEstanterias();
                return null;
            });
        }
        inicio.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        a.shutdown();
        b.shutdown();

        List<String> finales = new JsonManager(dir.getAbsolutePath()).cargarEstanterias();
        assertEquals(1, finales.size(), "El archivo final es un JSON válido y completo");
        String[] temporales = dir.list((d, nombre) -> nombre.endsWith(".tmp"));
        assertEquals(0, temporales == null ? 0 : temporales.length);
    }

    @Test
    void testDevolverPrestamoAntiguoSinLibroIdReponeStock() throws Exception {
        File dir = new File(tempDir, "p");
        JsonManager jm = new JsonManager(dir.getAbsolutePath());
        Libro libro = new Libro();
        libro.setTitulo("El Quijote");
        libro.setIsbn("9788437604947");
        libro.setCantidad(0);
        List<Libro> libros = new ArrayList<>(List.of(libro));

        Prestamo legado = new Prestamo("9788437604947", "El Quijote", 1, "Ana", java.time.LocalDate.now());
        List<Prestamo> prestamos = new ArrayList<>(List.of(legado));

        PrestamoService servicio = new PrestamoService(jm, prestamos, libros);
        servicio.marcarDevuelto(legado);
        assertEquals(1, libro.getCantidad());

        Prestamo soloTitulo = new Prestamo(null, "el quijote ", 1, "Ana", java.time.LocalDate.now());
        prestamos.add(soloTitulo);
        servicio.marcarDevuelto(soloTitulo);
        assertEquals(2, libro.getCantidad());
        jm.shutdown();
    }
}
