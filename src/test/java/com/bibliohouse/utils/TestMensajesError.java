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

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.file.AccessDeniedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprueba que los errores técnicos se traducen a mensajes comprensibles.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public class TestMensajesError {

    @Test
    @DisplayName("Se reconoce la causa aunque venga envuelta en otra excepción")
    public void testCausaEnvuelta() {
        IOException envuelta = new IOException("Error de red con NextCloud: nube.ejemplo", new UnknownHostException("nube.ejemplo"));
        assertEquals("error.friendly.no_connection", claveDe(envuelta));
        assertEquals("error.friendly.timeout", claveDe(new IOException(new SocketTimeoutException("Read timed out"))));
        assertEquals("error.friendly.permission", claveDe(new AccessDeniedException("/datos")));
        assertEquals("error.friendly.disk_full", claveDe(new IOException("No space left on device")));
    }

    @Test
    @DisplayName("Los códigos HTTP de NextCloud dan mensajes de usuario y contraseña o de servidor")
    public void testCodigosHttp() {
        assertEquals("error.friendly.auth", MensajesError.clave(new com.github.sardine.impl.SardineException("x", 401, "Unauthorized")));
        assertEquals("error.friendly.not_found_remote", MensajesError.clave(new com.github.sardine.impl.SardineException("x", 404, "Not Found")));
        assertEquals("error.friendly.server", MensajesError.clave(new com.github.sardine.impl.SardineException("x", 502, "Bad Gateway")));
    }

    @Test
    @DisplayName("Un error desconocido da un mensaje genérico, nunca el texto técnico")
    public void testErrorDesconocido() {
        String texto = MensajesError.amigable(new IllegalStateException("NullPointer en com.x.Y:42"));
        assertFalse(texto.contains("com.x.Y"));
        assertFalse(texto.isBlank());
        assertFalse(MensajesError.amigable(null).isBlank());
    }

    private static String claveDe(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            String clave = MensajesError.clave(c);
            if (clave != null) {
                return clave;
            }
        }
        return null;
    }
}
