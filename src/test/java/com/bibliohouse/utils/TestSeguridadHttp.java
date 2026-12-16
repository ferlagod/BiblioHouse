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
package com.bibliohouse.utils;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Peticiones HTTP: bloqueo de destinos locales (SSRF) y tamaño máximo.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
@Tag("security")
class TestSeguridadHttp {

    @TempDir
    File tempDir;

    @Test
    void testBloqueaDestinosLocales() {
        for (String url : new String[]{"http://127.0.0.1:8080/x.jpg", "http://169.254.169.254/latest/meta-data",
            "http://10.0.0.5/a.png", "http://192.168.1.1/a.png", "http://172.16.0.1/a.png", "http://[::1]/a.png",
            "http://[fd00::1]/a.png", "http://100.64.0.1/a.png", "http://0.0.0.0/a.png", "file:///etc/passwd"}) {
            assertFalse(HttpSeguro.esDestinoPublico(URI.create(url)), url);
        }
        assertTrue(HttpSeguro.esDestinoPublico(URI.create("https://8.8.8.8/portada.jpg")));
    }

    @Test
    void testDescargaHaciaLoopbackSeRechaza() {
        File destino = new File(tempDir, "p.jpg");
        assertFalse(ImageLoader.descargarImagenWeb("http://127.0.0.1:9/portada.jpg", destino));
        assertFalse(destino.exists());
    }

    @Test
    void testLecturaAcotadaYTruncado() throws IOException {
        assertEquals(3, HttpSeguro.leerAcotado(new ByteArrayInputStream(new byte[3]), 3).length);
        assertThrows(IOException.class, () -> HttpSeguro.leerAcotado(new ByteArrayInputStream(new byte[4]), 3));
        assertEquals("abc…", HttpSeguro.truncar("abcdef", 3));
    }
}
