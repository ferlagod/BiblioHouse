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
import com.ferlagod.bibliohousefx.PaletaComandosDialog.PaletaItem;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.kordamp.ikonli.feather.Feather;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprueba los atajos que muestra la paleta de comandos y su búsqueda.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class TestPaletaComandos {

    @Test
    @DisplayName("Los atajos se muestran con ⌘ en macOS y Ctrl+ en Windows/Linux")
    public void testTextoAtajoSegunSistema() {
        assertEquals("⌘N", PaletaComandosDialog.textoAtajo("Shortcut+N", true));
        assertEquals("Ctrl+N", PaletaComandosDialog.textoAtajo("Shortcut+N", false));
        assertEquals("Ctrl+,", PaletaComandosDialog.textoAtajo("Shortcut+,", false));
        assertEquals("F1", PaletaComandosDialog.textoAtajo("F1", true));
        assertNull(PaletaComandosDialog.textoAtajo(null, false));
        assertNull(PaletaComandosDialog.textoAtajo(" ", true));
    }

    @Test
    @DisplayName("La búsqueda de la paleta ignora tildes y mayúsculas en comandos y libros")
    public void testFiltrarSinTildes() {
        List<PaletaItem> comandos = List.of(
                new PaletaItem(Feather.SETTINGS, "Configuración", "Tema e idioma", null, () -> { }),
                new PaletaItem(Feather.FILE_TEXT, "Exportar a PDF", "Informe", null, () -> { }));
        Libro libro = new Libro();
        libro.setTitulo("Cien años de soledad");
        libro.setAutor("Gabriel García Márquez");
        List<Libro> abiertos = new ArrayList<>();

        List<PaletaItem> porComando = PaletaComandosDialog.filtrar(comandos, List.of(libro), "CONFIGURACION", abiertos::add);
        assertEquals(1, porComando.size());
        assertEquals("Configuración", porComando.get(0).getTitulo());

        List<PaletaItem> porAutor = PaletaComandosDialog.filtrar(comandos, List.of(libro), "garcia marquez", abiertos::add);
        assertEquals(1, porAutor.size());
        assertEquals("Cien años de soledad", porAutor.get(0).getTitulo());
        porAutor.get(0).getAccion().run();
        assertEquals(List.of(libro), abiertos);

        assertEquals(2, PaletaComandosDialog.filtrar(comandos, List.of(libro), "", abiertos::add).size(),
                "Sin consulta se listan todos los comandos y ningún libro");
    }

    @Test
    @DisplayName("Como mucho se listan 15 libros")
    public void testLimiteLibros() {
        List<Libro> libros = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            Libro l = new Libro();
            l.setTitulo("Tomo " + i);
            libros.add(l);
        }
        assertEquals(15, PaletaComandosDialog.filtrar(List.of(), libros, "tomo", l -> { }).size());
    }
}
