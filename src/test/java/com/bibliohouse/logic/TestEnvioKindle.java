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

import com.bibliohouse.logic.EnvioKindle.Estado;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas de la preparación de e-books para enviarlos al Kindle.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
class TestEnvioKindle {

    @TempDir
    Path dir;

    private File archivo(String nombre, String contenido) throws IOException {
        return Files.writeString(dir.resolve(nombre), contenido).toFile();
    }

    @Test
    void soloAdmiteLosFormatosDeSendToKindle() throws IOException {
        assertEquals(Estado.VALIDO, EnvioKindle.comprobar(archivo("a.EPUB", "PK\u0003\u0004")));
        assertEquals(Estado.VALIDO, EnvioKindle.comprobar(archivo("a.pdf", "%PDF-1.7")));
        assertEquals(Estado.VALIDO, EnvioKindle.comprobar(archivo("a.txt", "hola")));
        assertEquals(Estado.FORMATO_NO_ADMITIDO, EnvioKindle.comprobar(archivo("a.mobi", "x")));
        assertEquals(Estado.FORMATO_NO_ADMITIDO, EnvioKindle.comprobar(archivo("a.command", "x")));
        assertEquals(Estado.FORMATO_NO_ADMITIDO, EnvioKindle.comprobar(null));
    }

    @Test
    void detectaArchivosAusentesDanadosYDemasiadoGrandes() throws IOException {
        assertEquals(Estado.NO_EXISTE, EnvioKindle.comprobar(dir.resolve("no.epub").toFile()));
        assertEquals(Estado.DANADO, EnvioKindle.comprobar(archivo("b.epub", "no es un zip")));

        File grande = archivo("grande.pdf", "%PDF-1.7");
        try (RandomAccessFile raf = new RandomAccessFile(grande, "rw")) {
            raf.setLength(EnvioKindle.TAMANO_MAXIMO);
            assertEquals(Estado.VALIDO, EnvioKindle.comprobar(grande));
            raf.setLength(EnvioKindle.TAMANO_MAXIMO + 1);
        }
        assertEquals(Estado.DEMASIADO_GRANDE, EnvioKindle.comprobar(grande));
    }

    @Test
    void laCopiaTieneNombreLegibleYEstaSolaEnSuCarpeta() throws IOException {
        File original = archivo("1234-abcd.epub", "PK\u0003\u0004");
        Libro libro = new Libro();
        libro.setTitulo("../¿Qué es: esto?");
        libro.setAutor("Ana Pérez");

        File copia = EnvioKindle.prepararCopia(libro, original);
        try {
            assertEquals("¿Qué es esto - Ana Pérez.epub", copia.getName());
            assertArrayEquals(new String[]{copia.getName()}, copia.getParentFile().list());
            assertArrayEquals(Files.readAllBytes(original.toPath()), Files.readAllBytes(copia.toPath()));
            assertTrue(original.exists(), "El e-book de la biblioteca no se mueve");
        } finally {
            Files.deleteIfExists(copia.toPath());
            Files.deleteIfExists(copia.getParentFile().toPath());
        }
    }
}
