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
 * Compatibilidad de la librería BCrypt con los hashes generados por jBCrypt
 * 0.4 en versiones anteriores.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
class TestAutentificacionBcrypt {

    @Test
    void testVerificaHashesGeneradosConJbcrypt() {
        assertTrue(Autentificacion.checkPassword("contraseña larga ñ 123",
                "$2a$12$GMhIE1gb.BWpqCy2dafMQuHsAZLPhIJtQES0s3bfP0WlT24KaKCtW"));
        assertFalse(Autentificacion.checkPassword("otra",
                "$2a$12$GMhIE1gb.BWpqCy2dafMQuHsAZLPhIJtQES0s3bfP0WlT24KaKCtW"));
        // jBCrypt truncaba a 72 bytes: el hash de una contraseña de 80 debe seguir valiendo
        assertTrue(Autentificacion.checkPassword("x".repeat(80),
                "$2a$04$XC8R.jnkP8zGYMmWY.0sVOrttl4ZX844kAKTmYAclXZ2rDD8DUj4i"));
    }

    @Test
    void testHashNuevoSeVerifica() {
        String hash = Autentificacion.hashPassword("clave segura");
        assertTrue(hash.startsWith("$2a$12$"));
        assertTrue(Autentificacion.checkPassword("clave segura", hash));
        assertFalse(Autentificacion.checkPassword("clave seguraX", hash));
    }
}
