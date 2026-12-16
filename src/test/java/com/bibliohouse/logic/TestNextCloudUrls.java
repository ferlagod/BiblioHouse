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

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Codificación de los segmentos de URL WebDAV que usa
 * {@link NextCloudSyncService} (usuarios con '@', espacios, tildes...).
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
class TestNextCloudUrls {

    @Test
    void testCodificaSegmentosDeUsuarioYArchivo() {
        assertEquals("ana@ejemplo.com", NextCloudSyncService.encodeUrlSegment("ana@ejemplo.com"),
                "'@' es válido en una ruta y no debe codificarse");
        assertEquals("mi%20libro.epub", NextCloudSyncService.encodeUrlSegment("mi libro.epub"));
        assertEquals("ni%C3%B1o.jpg", NextCloudSyncService.encodeUrlSegment("niño.jpg"));
        assertEquals("a%23b%3F.json", NextCloudSyncService.encodeUrlSegment("a#b?.json"),
                "'#' y '?' cortarían la URL si no se codifican");
    }

    @Test
    void testRechazaServidorSinHttps() {
        assertThrows(IllegalArgumentException.class,
                () -> new NextCloudSyncService("http://nube.ejemplo.com", "ana@ejemplo.com", "clave"));
        assertDoesNotThrow(() -> new NextCloudSyncService("https://nube.ejemplo.com", "ana@ejemplo.com", "clave"));
    }

    @Test
    void testServidorQueNoRespondeNoBloqueaIndefinidamente() throws Exception {
        try (java.net.ServerSocket mudo = new java.net.ServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress())) {
            // Acepta conexiones pero nunca contesta
            Thread aceptador = new Thread(() -> {
                java.util.List<java.net.Socket> abiertos = new java.util.ArrayList<>();
                try {
                    while (!mudo.isClosed()) {
                        abiertos.add(mudo.accept());
                    }
                } catch (java.io.IOException fin) {
                    // cerrado
                }
            });
            aceptador.setDaemon(true);
            aceptador.start();
            com.github.sardine.Sardine cliente = NextCloudSyncService.crearCliente("u", "p", 1000, 1000);
            long inicio = System.nanoTime();
            org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class,
                    () -> cliente.exists("http://127.0.0.1:" + mudo.getLocalPort() + "/remote.php/dav/files/u/"));
            long ms = (System.nanoTime() - inicio) / 1_000_000;
            org.junit.jupiter.api.Assertions.assertTrue(ms < 10_000, "Tardó " + ms + " ms");
        }
    }
}
