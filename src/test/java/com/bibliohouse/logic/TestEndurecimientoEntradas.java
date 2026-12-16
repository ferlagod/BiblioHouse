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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Límite de intentos de inicio de sesión e importación CSV robusta.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
@Tag("security")
class TestEndurecimientoEntradas {

    @TempDir
    File tempDir;

    @Test
    void testRetardoExponencialTrasCincoFallos() {
        LimitadorIntentos l = new LimitadorIntentos();
        long t = 1_000_000;
        for (int i = 0; i < 4; i++) {
            l.registrarFallo("Ana", t);
        }
        assertEquals(0, l.esperaRestante("ana", t), "Los 4 primeros fallos no bloquean");
        l.registrarFallo("ana", t);
        assertEquals(2000, l.esperaRestante("ana", t));
        l.registrarFallo("ana", t);
        assertEquals(4000, l.esperaRestante("ana", t));
        for (int i = 0; i < 30; i++) {
            l.registrarFallo("ana", t);
        }
        assertEquals(LimitadorIntentos.ESPERA_MAXIMA_MS, l.esperaRestante("ana", t));
        assertEquals(0, l.esperaRestante("otro", t));
        l.registrarExito("ana");
        assertEquals(0, l.esperaRestante("ana", t));
    }

    @Test
    void testCsvRfc4180ConComillasYSaltosDeLinea() throws Exception {
        List<String[]> r = ImportadorCSV.parsearCsv("Title,Author\n\"Uno, dos\",\"Ana \"\"la\"\" B\"\n\"Multi\nlínea\",C\r\n", ',');
        assertEquals(3, r.size());
        assertArrayEquals(new String[]{"Uno, dos", "Ana \"la\" B"}, r.get(1));
        assertArrayEquals(new String[]{"Multi\nlínea", "C"}, r.get(2));

        File csv = new File(tempDir, "goodreads.csv");
        Files.writeString(csv.toPath(), "﻿Title,Author,ISBN13\n\"El nombre, del viento\",Patrick Rothfuss,\"=\"\"9788401337208\"\"\"\n",
                StandardCharsets.UTF_8);
        List<Libro> libros = ImportadorCSV.importar(csv);
        assertEquals(1, libros.size());
        assertEquals("El nombre, del viento", libros.get(0).getTitulo());
        assertEquals("9788401337208", libros.get(0).getIsbn());
    }

    @Test
    @Timeout(5)
    void testCsvConMilesDeComillasEsLineal() {
        String patologico = "a,b\n" + "\"".repeat(200_001) + ",x\n";
        assertDoesNotThrow(() -> ImportadorCSV.parsearCsv(patologico, ','));
    }
}
