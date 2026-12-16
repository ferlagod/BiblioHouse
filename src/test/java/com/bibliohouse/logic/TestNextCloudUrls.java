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
 * @version 2.3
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
}
