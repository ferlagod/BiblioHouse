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
import com.bibliohouse.utils.RutasSeguras;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas de seguridad de la importación de JSON de terceros: ids con path
 * traversal, rutas absolutas arbitrarias y archivos ejecutables.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
@Tag("security")
class TestSeguridadImportacion {

    @TempDir
    File tempDir;

    @Test
    void testImportarJsonConIdPathTraversalYEjecutable() throws Exception {
        File userDir = new File(tempDir, "user");
        userDir.mkdirs();
        JsonManager jm = new JsonManager(userDir.getAbsolutePath());

        File json = new File(tempDir, "import.json");
        Files.writeString(json.toPath(), "[{\"id\":\"../../objetivo\",\"titulo\":\"X\",\"esDigital\":true,"
                + "\"rutaArchivoDigital\":\"/ruta/a/script.command\","
                + "\"portadaURL\":\"/Users/victima/privado.jpg\"}]", StandardCharsets.UTF_8);

        List<Libro> libros = jm.importarLibrosDesdeArchivo(json);
        assertEquals(1, libros.size());
        Libro l = libros.get(0);
        assertTrue(RutasSeguras.esIdValido(l.getId()), "El id manipulado debe regenerarse");

        File covers = new File(userDir, "covers");
        File ebooks = new File(userDir, "ebooks");
        assertTrue(RutasSeguras.estaDentroDe(covers, new File(l.getPortadaURL())),
                "La portada debe quedar confinada a covers/");
        assertTrue(RutasSeguras.estaDentroDe(ebooks, new File(l.getRutaArchivoDigital())),
                "El e-book debe quedar confinado a ebooks/");

        assertFalse(RutasSeguras.esArchivoDigitalPermitido(new File(l.getRutaArchivoDigital())),
                "Un .command no debe poder abrirse con la aplicación del sistema");
        assertFalse(RutasSeguras.esArchivoDigitalPermitido(new File("\\\\servidor\\share\\libro.pdf")));
        assertTrue(RutasSeguras.esArchivoDigitalPermitido(new File(ebooks, "abc.epub")));
    }

    @Test
    void testImageLoaderNoEscribeFueraDeCovers() throws Exception {
        File userDir = new File(tempDir, "u2");
        userDir.mkdirs();
        File origen = new File(tempDir, "portada.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(50, 80,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "png", origen);

        String ruta = ImageLoader.hacerPortadaLocalOffline(origen.getAbsolutePath(), "../../victima",
                userDir.getAbsolutePath());
        assertFalse(new File(tempDir, "victima.jpg").exists(), "No debe escribir fuera de covers/");
        assertTrue(RutasSeguras.estaDentroDe(new File(userDir, "covers"), new File(ruta)));
    }

    @Test
    void testResolverDentroDe() {
        assertNull(RutasSeguras.resolverDentroDe(tempDir, "../fuera.txt"));
        assertNotNull(RutasSeguras.resolverDentroDe(tempDir, "dentro.txt"));
    }

    @Test
    void testValidacionPorFirmaBinaria() throws Exception {
        File falsoJpg = new File(tempDir, "script.jpg");
        Files.writeString(falsoJpg.toPath(), "#!/bin/sh\necho hola\n");
        assertFalse(RutasSeguras.esImagenReal(falsoJpg), "Un script renombrado a .jpg no es una imagen");

        File png = new File(tempDir, "real.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4, 4,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "png", png);
        assertTrue(RutasSeguras.esImagenReal(png));

        File falsoEpub = new File(tempDir, "falso.epub");
        Files.writeString(falsoEpub.toPath(), "no soy un zip");
        assertFalse(EbookMetadataService.esArchivoEbook(falsoEpub));

        File pdf = new File(tempDir, "doc.pdf");
        Files.writeString(pdf.toPath(), "%PDF-1.7\n...");
        assertTrue(EbookMetadataService.esArchivoEbook(pdf));

        File portadaFalsa = new File(tempDir, "cubierta.png");
        Files.writeString(portadaFalsa.toPath(), "x".repeat(500));
        File userDir = new File(tempDir, "u3");
        userDir.mkdirs();
        ImageLoader.hacerPortadaLocalOffline(portadaFalsa.getAbsolutePath(), "abc", userDir.getAbsolutePath());
        assertFalse(new File(userDir, "covers/abc.jpg").exists(), "Un no-imagen no se copia a covers/");
    }

    @Test
    void testNombreArchivoSeguro() {
        assertEquals("socio", com.bibliohouse.utils.RutasSeguras.nombreArchivoSeguro(null, "socio"));
        assertEquals("socio", com.bibliohouse.utils.RutasSeguras.nombreArchivoSeguro(" ../ ", "socio"));
        assertEquals("Ana_María", com.bibliohouse.utils.RutasSeguras.nombreArchivoSeguro("Ana María", "socio"));
        String limpio = com.bibliohouse.utils.RutasSeguras.nombreArchivoSeguro("..\\..\\x:y*z?\"<>|/w", "socio");
        assertFalse(limpio.matches(".*[\\\\/:*?\"<>|].*"), limpio);
        assertFalse(limpio.startsWith("."));
    }

    @Test
    void testResolucionDeRutasConListadoDeCarpetas(@org.junit.jupiter.api.io.TempDir File dir) throws Exception {
        File covers = new File(dir, "covers");
        File ebooks = new File(dir, "ebooks");
        covers.mkdirs();
        ebooks.mkdirs();
        Libro conPng = new Libro();
        conPng.setTitulo("A");
        conPng.setPortadaURL("covers/no-existe.jpg");
        java.nio.file.Files.write(new File(covers, conPng.getId() + ".png").toPath(), new byte[]{1});
        Libro digital = new Libro();
        digital.setTitulo("B");
        digital.setEsDigital(true);
        digital.setRutaArchivoDigital("ebooks/otro-nombre.epub");
        java.nio.file.Files.write(new File(ebooks, digital.getId() + ".epub").toPath(), new byte[]{1});

        JsonManager jm = new JsonManager(dir.getAbsolutePath());
        jm.guardarLibros(new java.util.ArrayList<>(java.util.List.of(conPng, digital)));
        java.util.List<Libro> cargados = jm.cargarLibros();
        jm.shutdown();
        Libro a = cargados.stream().filter(l -> "A".equals(l.getTitulo())).findFirst().orElseThrow();
        Libro b = cargados.stream().filter(l -> "B".equals(l.getTitulo())).findFirst().orElseThrow();
        assertEquals(new File(covers, conPng.getId() + ".png").getAbsolutePath(), a.getPortadaURL());
        assertEquals(new File(ebooks, digital.getId() + ".epub").getAbsolutePath(), b.getRutaArchivoDigital());
    }
}
