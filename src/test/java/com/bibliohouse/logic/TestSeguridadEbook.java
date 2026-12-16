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

import com.bibliohouse.utils.ImageLoader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas frente a archivos maliciosos: bombas de píxeles y XML de EPUB
 * desproporcionados.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
@Tag("security")
class TestSeguridadEbook {

    @TempDir
    File tempDir;

    /**
     * PNG mínimo que declara 50000×50000 píxeles en su cabecera IHDR.
     */
    private static byte[] pngBombaDePixeles() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(out);
        d.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        ByteArrayOutputStream ihdr = new ByteArrayOutputStream();
        DataOutputStream di = new DataOutputStream(ihdr);
        di.write("IHDR".getBytes(StandardCharsets.US_ASCII));
        di.writeInt(50_000);
        di.writeInt(50_000);
        di.write(new byte[]{8, 2, 0, 0, 0});
        byte[] chunk = ihdr.toByteArray();
        d.writeInt(13);
        d.write(chunk);
        CRC32 crc = new CRC32();
        crc.update(chunk);
        d.writeInt((int) crc.getValue());
        return out.toByteArray();
    }

    @Test
    void testRechazaBombaDePixeles() throws Exception {
        File destino = new File(tempDir, "salida.jpg");
        assertFalse(ImageLoader.redimensionarYComprimirPortada(pngBombaDePixeles(), destino),
                "Una imagen de 2.500 megapíxeles no debe decodificarse");
        assertFalse(destino.exists());
    }

    @Test
    void testRechazaOpfGiganteSinOutOfMemory() throws Exception {
        File epub = new File(tempDir, "bomba.epub");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(epub))) {
            zos.putNextEntry(new ZipEntry("content.opf"));
            byte[] bloque = new byte[1024 * 1024];
            java.util.Arrays.fill(bloque, (byte) ' ');
            for (int i = 0; i < 5; i++) {
                zos.write(bloque);
            }
            zos.closeEntry();
        }
        Libro libro = assertDoesNotThrow(() -> EbookMetadataService.crearLibroDesdeArchivo(epub, tempDir.getAbsolutePath()));
        assertNotNull(libro);
        assertEquals("bomba", libro.getTitulo(), "Sin metadatos válidos se usa el nombre del archivo");
    }

    @Test
    void testExtraerMetadatosNoCopiaYDescarteBorraSoloCopias(@org.junit.jupiter.api.io.TempDir java.io.File dir) throws Exception {
        java.io.File usuario = new java.io.File(dir, "u");
        usuario.mkdirs();
        java.io.File original = new java.io.File(dir, "libro.epub");
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(original))) {
            z.putNextEntry(new java.util.zip.ZipEntry("mimetype"));
            z.write("application/epub+zip".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            z.closeEntry();
        }
        Libro soloDatos = EbookMetadataService.extraerMetadatos(original, usuario.getAbsolutePath());
        org.junit.jupiter.api.Assertions.assertNotNull(soloDatos);
        java.io.File ebooks = new java.io.File(usuario, "ebooks");
        org.junit.jupiter.api.Assertions.assertTrue(!ebooks.exists() || ebooks.list().length == 0, "No debe copiar el e-book");

        Libro importado = EbookMetadataService.crearLibroDesdeArchivo(original, usuario.getAbsolutePath());
        java.io.File copia = new java.io.File(importado.getRutaArchivoDigital());
        org.junit.jupiter.api.Assertions.assertTrue(copia.exists());
        org.junit.jupiter.api.Assertions.assertTrue(copia.getName().startsWith(importado.getId()), "La copia se nombra con el id del libro");

        EbookMetadataService.descartarArchivosImportados(importado, usuario.getAbsolutePath());
        org.junit.jupiter.api.Assertions.assertFalse(copia.exists());
        org.junit.jupiter.api.Assertions.assertTrue(original.exists(), "El original nunca se borra");
    }
}
