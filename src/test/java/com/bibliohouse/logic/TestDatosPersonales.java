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
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Protección de los datos personales de socios y préstamos.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
@Tag("security")
class TestDatosPersonales {

    @TempDir
    File tempDir;

    @Test
    void testExclusionDeSociosYPrestamosEnNextCloud() {
        NextCloudSyncService s = new NextCloudSyncService("https://nube.ejemplo.com", "usuario", "clave");
        List<String> todos = Arrays.asList(s.archivosASincronizar());
        assertTrue(todos.contains("socios.json") && todos.contains("prestamos.json"));
        s.setSincronizarDatosPersonales(false);
        List<String> sinPersonales = Arrays.asList(s.archivosASincronizar());
        assertFalse(sinPersonales.contains("socios.json"));
        assertFalse(sinPersonales.contains("prestamos.json"));
        assertTrue(sinPersonales.contains("biblioteca.json"));
    }

    @Test
    void testPermisosRestringidosEnPosix() throws Exception {
        Assumptions.assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
        File userDir = new File(tempDir, "usuario");
        JsonManager jm = new JsonManager(userDir.getAbsolutePath());
        jm.guardarSocios(new ArrayList<>());
        assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(userDir.toPath())));
        assertEquals("rw-------", PosixFilePermissions.toString(
                Files.getPosixFilePermissions(new File(userDir, "socios.json").toPath())));
    }

    @Test
    void testOcultaUsuarioEnUrlWebDav() {
        assertEquals("https://nube.ejemplo.com/remote.php/dav/files/***/",
                NextCloudSyncService.ocultarUsuario("https://nube.ejemplo.com/remote.php/dav/files/ana@ejemplo.com/"));
    }
}
