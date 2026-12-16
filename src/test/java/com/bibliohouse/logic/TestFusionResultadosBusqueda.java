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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Fusión de resultados de varias fuentes que describen el mismo libro.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
class TestFusionResultadosBusqueda {

    @Test
    void testIsbn10Y13SonElMismo() {
        assertEquals("9780306406157", BusquedaService.isbn13("0-306-40615-2"));
        assertEquals("9780306406157", BusquedaService.isbn13("978-0-306-40615-7"));
        assertNull(BusquedaService.isbn13("N/A"));
    }

    @Test
    void testFusionCompletaCamposVacios() {
        Libro ol = new Libro();
        ol.setTitulo("Libro");
        ol.setIsbn("0306406152");
        Libro gb = new Libro();
        gb.setTitulo("Libro (GB)");
        gb.setIsbn("9780306406157");
        gb.setPortadaURL("https://ejemplo.org/portada.jpg");
        gb.setEditorial("Editorial");
        gb.setPaginasTotales(320);
        Libro otro = new Libro();
        otro.setTitulo("Sin ISBN");

        List<Libro> fusion = BusquedaService.fusionarResultados(new ArrayList<>(List.of(ol, gb, otro)));
        assertEquals(2, fusion.size());
        Libro primero = fusion.get(0);
        assertSame(ol, primero);
        assertEquals("Libro", primero.getTitulo(), "No se sobrescribe lo que ya tenía");
        assertEquals("https://ejemplo.org/portada.jpg", primero.getPortadaURL());
        assertEquals("Editorial", primero.getEditorial());
        assertEquals(320, primero.getPaginasTotales());
        assertSame(otro, fusion.get(1));
    }
}
