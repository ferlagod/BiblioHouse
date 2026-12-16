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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Catálogo web exportado.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
class TestServicioExportarWeb {

    @TempDir
    File tempDir;

    @Test
    void testHtmlExportadoNoContieneCodigoJavaEnJs() throws Exception {
        Libro libro = new Libro("Título", "Autora", "Editorial", "2020", "Novela", "9788401337208", null);
        File destino = new File(tempDir, "catalogo.html");
        assertTrue(new ServicioExportarWeb().exportarCatalogoWeb(List.of(libro), destino, "Mi biblioteca",
                ServicioExportarWeb.ModoAgrupacion.GENERO));
        String html = Files.readString(destino.toPath(), StandardCharsets.UTF_8);
        int inicioScript = html.lastIndexOf("<script>");
        assertTrue(inicioScript >= 0);
        String js = html.substring(inicioScript);
        assertFalse(js.contains("java."), "El JavaScript generado no debe contener código Java");
        assertTrue(js.contains("toLowerCase()"));
    }
}
