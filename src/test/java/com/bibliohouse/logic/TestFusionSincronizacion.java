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

import com.github.sardine.DavResource;
import java.io.File;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Fusión multi-dispositivo de progreso de lectura, estanterías y socios, y
 * normalización de la URL de NextCloud.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
class TestFusionSincronizacion {

    @TempDir
    File tempDir;

    private static ProgresoLectura progreso(int pagina, String fecha) {
        ProgresoLectura p = new ProgresoLectura(pagina, 300);
        p.setFechaUltimaLectura(fecha);
        return p;
    }

    @Test
    void testFusionProgresoLecturaDeDosDispositivos() throws Exception {
        File dir = new File(tempDir, "u");
        JsonManager jm = new JsonManager(dir.getAbsolutePath());
        jm.guardarProgresoLectura("libroA", 50, 300);
        jm.guardarProgresoLectura("libroB", 10, 300);

        Map<String, ProgresoLectura> remoto = new HashMap<>();
        remoto.put("libroB", progreso(120, "2999-01-01T10:00:00")); // leído después en el otro equipo
        remoto.put("libroC", progreso(5, "2026-01-01T10:00:00"));   // solo en el otro equipo
        String json = new com.google.gson.Gson().toJson(remoto);

        assertTrue(jm.fusionarConRemoto("progreso_lectura.json", new StringReader(json)));
        Map<String, ProgresoLectura> fusion = jm.cargarProgresosLectura();
        assertEquals(50, fusion.get("libroA").getPaginaActual(), "No se pierde el libro leído solo aquí");
        assertEquals(120, fusion.get("libroB").getPaginaActual(), "Gana la sesión más reciente");
        assertEquals(5, fusion.get("libroC").getPaginaActual(), "Se añade el libro leído en el otro equipo");
    }

    @Test
    void testFusionEstanteriasRespetaBorrados() throws Exception {
        File dir = new File(tempDir, "e");
        JsonManager jm = new JsonManager(dir.getAbsolutePath());
        jm.guardarEstanterias(new ArrayList<>(List.of("Favoritos", "Clásicos")));
        jm.cargarEstanterias();
        jm.guardarEstanterias(new ArrayList<>(List.of("Favoritos"))); // borro "Clásicos"

        jm.fusionarConRemoto("estanterias.json", new StringReader("[\"Favoritos\",\"Clásicos\",\"Ensayo\"]"));
        List<String> fusion = jm.cargarEstanterias();
        assertEquals(List.of("Favoritos", "Ensayo"), fusion, "Unión sin resucitar la estantería borrada");
    }

    @Test
    void testSocioMasRecienteGana() throws Exception {
        File dir = new File(tempDir, "s");
        JsonManager jm = new JsonManager(dir.getAbsolutePath());
        Socio local = new Socio("Ana", "Pérez", "", "Calle vieja", 1);
        local.setUltimaModificacion(1000);
        jm.guardarSocios(new ArrayList<>(List.of(local)));

        Socio remoto = new Socio("Ana", "Pérez", "", "Calle nueva", 1);
        remoto.setUltimaModificacion(2000);
        jm.fusionarConRemoto("socios.json", new StringReader(new com.google.gson.Gson().toJson(List.of(remoto))));
        assertEquals("Calle nueva", jm.cargarSocios().get(0).getDomicilio());
    }

    @Test
    void testExtractBaseUrlConservaSubruta() {
        assertEquals("https://host.ejemplo.com/nextcloud",
                NextCloudSyncService.extractBaseUrl("https://host.ejemplo.com/nextcloud/"));
        assertEquals("https://host.ejemplo.com/nextcloud",
                NextCloudSyncService.extractBaseUrl("https://host.ejemplo.com/nextcloud/remote.php/dav/files/ana/"));
        assertEquals("https://host.ejemplo.com:8443",
                NextCloudSyncService.extractBaseUrl("HTTPS://host.ejemplo.com:8443"));
        assertDoesNotThrow(() -> new NextCloudSyncService("HTTPS://host.ejemplo.com/nextcloud", "ana", "clave"));
    }

    @Test
    void testCambioRemotoPorEtagSinDependerDelReloj() throws Exception {
        File local = new File(tempDir, "biblioteca.json");
        java.nio.file.Files.writeString(local.toPath(), "[]");
        DavResource res = mock(DavResource.class);
        // Fecha remota antigua (reloj del servidor atrasado) pero contenido nuevo
        when(res.getModified()).thenReturn(new java.util.Date(0));
        when(res.getEtag()).thenReturn("\"v2\"");
        assertTrue(NextCloudSyncService.haCambiadoEnRemoto(res, local, "\"v1\""));
        assertFalse(NextCloudSyncService.haCambiadoEnRemoto(res, local, "\"v2\""));
    }

    @Test
    void testAplicarSagasRespetaLasAsignadasPorElUsuario() {
        Libro sinSaga = new Libro();
        Libro yaAsignado = new Libro();
        yaAsignado.setSerie("Elegida por mí");
        Libro api = new Libro();
        api.setSerie("Saga API");
        api.setOrdenEnSerie(2);
        Map<Libro, Libro> encontrados = new java.util.LinkedHashMap<>();
        encontrados.put(sinSaga, api);
        encontrados.put(yaAsignado, api);
        assertEquals(1, BusquedaSagas.aplicarSagas(encontrados));
        assertEquals("Saga API", sinSaga.getSerie());
        assertEquals(2, sinSaga.getOrdenEnSerie());
        assertEquals("Elegida por mí", yaAsignado.getSerie());
    }

    @Test
    void testPosicionExactaEpubSeConservaEntreGuardados() throws Exception {
        File dir = new File(tempDir, "cfi");
        JsonManager jm = new JsonManager(dir.getAbsolutePath());
        jm.guardarProgresoLecturaDebounced("libroX", 10, 100, "epubcfi(/6/4!/4/2/1:0)");
        // Un guardado sin CFI (p. ej. desde la ficha) no borra la posición
        jm.guardarProgresoLecturaDebounced("libroX", 11, 100);
        jm.guardarProgresoLecturaDebounced("libroY", 1, 100, "javascript:alert(1)");
        jm.flushProgresoLectura();
        jm.shutdown();

        JsonManager otra = new JsonManager(dir.getAbsolutePath());
        assertEquals("epubcfi(/6/4!/4/2/1:0)", otra.obtenerCfi("libroX"));
        assertNull(otra.obtenerCfi("libroY"), "Solo se aceptan CFI válidos");
        otra.shutdown();
    }
}
