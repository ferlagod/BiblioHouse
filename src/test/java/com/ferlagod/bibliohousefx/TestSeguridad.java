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
import java.io.File;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas de seguridad para validar el manejo de rutas en JsonManager: rutas
 * inválidas en el constructor e ids con path traversal en la biblioteca.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
class TestSeguridad {

    @TempDir
    File tempDir;

    /**
     * El constructor de JsonManager rechaza rutas nulas o vacías.
     */
    @Test
    @Tag("security")
    void testPathTraversalInConstructor() {
        assertThrows(IllegalArgumentException.class,
                () -> new JsonManager(null),
                "Debería lanzar excepción si la ruta es nula");

        assertThrows(IllegalArgumentException.class,
                () -> new JsonManager(""),
                "Debería lanzar excepción si la ruta está vacía");

    }

    /**
     * Un biblioteca.json (p. ej. recibido de NextCloud) con un id manipulado
     * y una ruta de e-book absoluta no puede escapar de la carpeta del
     * usuario.
     */
    @Test
    @Tag("security")
    void testBibliotecaConIdPathTraversalSeSanea() throws Exception {
        File userDir = new File(tempDir, "u");
        userDir.mkdirs();
        java.nio.file.Files.writeString(new File(userDir, "biblioteca.json").toPath(),
                "[{\"id\":\"../../../etc/x\",\"titulo\":\"T\",\"esDigital\":true,"
                + "\"rutaArchivoDigital\":\"/Applications/Calculator.app\"}]");
        JsonManager jm = new JsonManager(userDir.getAbsolutePath());
        java.util.List<com.bibliohouse.logic.Libro> libros = jm.cargarLibros();
        assertEquals(1, libros.size());
        assertTrue(com.bibliohouse.utils.RutasSeguras.esIdValido(libros.get(0).getId()));
        assertTrue(com.bibliohouse.utils.RutasSeguras.estaDentroDe(new File(userDir, "ebooks"),
                new File(libros.get(0).getRutaArchivoDigital())));
    }
}
