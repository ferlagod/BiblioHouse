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

import com.bibliohouse.utils.PdfFontHelper;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Etiquetas físicas: el texto no tapa el QR y un libro sin título no rompe la
 * generación.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
class TestEtiquetasFisicas {

    @TempDir
    File tempDir;

    @Test
    void testTextoDebajoDelQrYTituloNulo() throws Exception {
        Libro sinTitulo = new Libro();
        sinTitulo.setTitulo(null);
        sinTitulo.setAutor("Autora con un nombre larguísimo que no cabe 📚📚📚");
        File pdf = new File(tempDir, "etiquetas.pdf");
        ServicioEtiquetasFisicas.generarEtiquetasPDF(List.of(sinTitulo), pdf);

        List<Float> alturas = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper() {
                @Override
                protected void writeString(String text, List<TextPosition> posiciones) throws IOException {
                    for (TextPosition p : posiciones) {
                        alturas.add(p.getYDirAdj());
                    }
                }
            };
            stripper.getText(doc);
            float altoPagina = doc.getPage(0).getMediaBox().getHeight();
            // El QR ocupa desde y=615 hasta y=735 (coordenadas PDF): medido desde arriba
            float bordeInferiorQr = altoPagina - (750 - 135);
            assertFalse(alturas.isEmpty());
            for (float y : alturas) {
                assertTrue(y > bordeInferiorQr, "Texto en y=" + y + " solapa el QR");
            }
        }
    }

    @Test
    void testTruncarNoParteEmojis() {
        String t = PdfFontHelper.truncar("Libro 📚📚📚📚📚📚", 9);
        assertTrue(t.endsWith("..."));
        assertEquals(t, new String(t.codePoints().toArray(), 0, (int) t.codePoints().count()));
        assertFalse(Character.isHighSurrogate(t.charAt(t.length() - 4)));
        assertEquals("corto", PdfFontHelper.truncar("corto", 9));
        assertEquals("", PdfFontHelper.truncar(null, 9));
    }
}
