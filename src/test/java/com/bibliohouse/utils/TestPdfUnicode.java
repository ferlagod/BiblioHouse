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

import com.bibliohouse.logic.Libro;
import com.bibliohouse.logic.ServicioEtiquetasFisicas;
import com.bibliohouse.logic.ServicioExportarPdf;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Exportaciones PDF con títulos en otros alfabetos, emojis y textos largos.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
class TestPdfUnicode {

    @TempDir
    File tempDir;

    private static final String JAPONES = "ノルウェイの森";
    private static final String ARABE = "ألف ليلة وليلة";
    private static final String EMOJI = "Libro 📚 con emoji 😀";

    @Test
    void testSanitizarConHelveticaNoLanza() {
        PDFont helvetica = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        String r = assertDoesNotThrow(() -> PdfFontHelper.sanitizarTexto(JAPONES + " " + EMOJI, helvetica));
        assertTrue(r.contains("Libro"));
    }

    @Test
    void testExportacionesConAlfabetosVariados() throws Exception {
        Libro a = new Libro(JAPONES, "村上春樹", "講談社", "1987", "小説", "9784062748681", null);
        Libro b = new Libro(ARABE, "مجهول", "", "", "", "", null);
        Libro c = new Libro(EMOJI + " y un título larguísimo que no cabe en una sola línea de la página A4 de ninguna manera posible",
                "Autora", "Editorial", "2020", "Novela", "", null);
        List<Libro> libros = List.of(a, b, c);
        Map<String, List<Libro>> porEstanteria = new HashMap<>();
        porEstanteria.put("Estantería 本棚", libros);

        File pdf = new File(tempDir, "informe.pdf");
        String filtros = "Géneros: " + "novela ".repeat(60);
        assertTrue(new ServicioExportarPdf().exportarLibrosPDF(libros, porEstanteria, pdf, filtros));
        assertTrue(pdf.length() > 0);
        boolean hayRespaldo;
        try (PDDocument d = new PDDocument()) {
            hayRespaldo = PdfFontHelper.cargarFuenteRespaldo(d) != null;
        }
        if (hayRespaldo) {
            // Con una fuente del sistema con CJK, el título japonés se conserva
            try (PDDocument leido = org.apache.pdfbox.Loader.loadPDF(pdf)) {
                String texto = new org.apache.pdfbox.text.PDFTextStripper().getText(leido);
                assertTrue(texto.contains(JAPONES), "Falta el título japonés en el PDF");
            }
        }

        File etiquetas = new File(tempDir, "etiquetas.pdf");
        ServicioEtiquetasFisicas.generarEtiquetasPDF(libros, etiquetas);
        assertTrue(etiquetas.length() > 0);
    }

    @Test
    void testAjusteDeLineaRespetaElAncho() throws Exception {
        try (PDDocument doc = new PDDocument()) {
            PDFont f = PdfFontHelper.loadRegularFont(doc);
            String largo = "palabra ".repeat(40) + "supercalifragilisticoespialidosoyalgomasquenocabe";
            List<String> lineas = PdfFontHelper.partirEnLineas(largo, f, null, 10, 120);
            assertTrue(lineas.size() > 3);
            for (String l : lineas) {
                assertTrue(PdfFontHelper.anchoTexto(l, f, null, 10) <= 120.01f, l);
            }
            String recortado = PdfFontHelper.ajustarAncho(largo, f, null, 10, 80);
            assertTrue(recortado.endsWith("..."));
            assertTrue(PdfFontHelper.anchoTexto(recortado, f, null, 10) <= 80.01f);
        }
    }

    @Test
    void testOrdenVisualHebreo() {
        assertEquals("abc", PdfFontHelper.ordenVisual("abc"));
        assertEquals("םולש", PdfFontHelper.ordenVisual("שלום"));
    }
}
