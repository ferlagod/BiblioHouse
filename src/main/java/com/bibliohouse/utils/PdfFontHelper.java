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
import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/**
 * Utilidad centralizada para la carga de fuentes tipográficas y sanitización de
 * texto en documentos PDF generados con Apache PDFBox.
 * 
 * Permite cargar tipografías TrueType (como Roboto) mediante
 * {@link PDType0Font} con soporte Unicode nativo, evitando mutilar textos con
 * acentos, tildes, eñes y caracteres internacionales, y proporcionando un
 * fallback robusto en caso de ausencia de recursos.
 * 
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public final class PdfFontHelper {

    private static final Logger LOGGER = Logger.getLogger(PdfFontHelper.class.getName());

    public static final String FONT_REGULAR_PATH = "/fonts/Roboto-Regular.ttf";
    public static final String FONT_BOLD_PATH = "/fonts/Roboto-Bold.ttf";

    private PdfFontHelper() {
        // Clase de utilidad no instanciable
    }

    /**
     * Carga la fuente estándar regular en formato TrueType (Unicode) para el
     * documento PDF. Si no se encuentra el recurso o falla la carga, recurre a
     * HELVETICA.
     *
     * @param document El documento {@link PDDocument} en el que se incrustará
     * la fuente.
     * @return La fuente {@link PDFont} lista para su uso.
     */
    public static PDFont loadRegularFont(PDDocument document) {
        try (InputStream is = PdfFontHelper.class.getResourceAsStream(FONT_REGULAR_PATH)) {
            if (is != null) {
                return PDType0Font.load(document, is);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "No se pudo cargar la fuente TrueType regular (" + FONT_REGULAR_PATH + "), usando Helvetica como fallback.", e);
        }
        return new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    }

    /**
     * Carga la fuente estándar en negrita en formato TrueType (Unicode) para el
     * documento PDF. Si no se encuentra el recurso o falla la carga, recurre a
     * HELVETICA_BOLD.
     *
     * @param document El documento {@link PDDocument} en el que se incrustará
     * la fuente.
     * @return La fuente {@link PDFont} en negrita lista para su uso.
     */
    public static PDFont loadBoldFont(PDDocument document) {
        try (InputStream is = PdfFontHelper.class.getResourceAsStream(FONT_BOLD_PATH)) {
            if (is != null) {
                return PDType0Font.load(document, is);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "No se pudo cargar la fuente TrueType negrita (" + FONT_BOLD_PATH + "), usando Helvetica Bold como fallback.", e);
        }
        return new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    }

    /**
     * Sanitiza el texto eliminando caracteres de control incompatibles con PDF
     * y garantizando que cualquier carácter sin glifo en la fuente dada no
     * provoque una excepción {@link IllegalArgumentException}.
     *
     * @param texto El texto original que se desea renderizar.
     * @param font La fuente tipográfica utilizada para el renderizado.
     * @return Texto seguro para invocar en
     * {@code contentStream.showText(texto)}.
     */
    public static String sanitizarTexto(String texto, PDFont font) {
        return sanitizarTextoInterno(texto, font);
    }

    /**
     * Recorta un texto a un máximo de caracteres visibles (puntos de código),
     * añadiendo "..." si se recorta. A diferencia de {@code substring}, nunca
     * parte un emoji ni otro carácter fuera del plano básico.
     *
     * @param texto Texto original; {@code null} se trata como vacío.
     * @param max Número máximo de caracteres del resultado (incluidos los
     * puntos suspensivos).
     * @return Texto recortado.
     */
    public static String truncar(String texto, int max) {
        if (texto == null) {
            return "";
        }
        int total = texto.codePointCount(0, texto.length());
        if (total <= max) {
            return texto;
        }
        int corte = Math.max(0, max - 3);
        int fin = texto.offsetByCodePoints(0, corte);
        return texto.substring(0, fin).stripTrailing() + "...";
    }

    private static String sanitizarTextoInterno(String texto, PDFont font) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }

        // 1. Eliminar caracteres de control excepto saltos de línea y tabulaciones
        String limpio = texto.replaceAll("[\\p{Cntrl}&&[^\n\t]]", "");

        if (font == null) {
            return limpio;
        }

        // 2. Verificar compatibilidad de glifos en la fuente para evitar IllegalArgumentException
        StringBuilder sb = new StringBuilder(limpio.length());
        for (int i = 0; i < limpio.length(); i++) {
            int codePoint = limpio.codePointAt(i);
            String charStr = new String(Character.toChars(codePoint));
            try {
                font.encode(charStr);
                sb.append(charStr);
            } catch (IOException | IllegalArgumentException ex) {
                // Las fuentes Type0/Type1 señalan el glifo ausente con
                // IllegalArgumentException: antes abortaba la exportación.
                // Carácter no soportado en la fuente (ej. emoji exótico): sustituir por espacio
                sb.append(' ');
            }
            if (Character.isSupplementaryCodePoint(codePoint)) {
                i++;
            }
        }

        return sb.toString();
    }

    // =====================================================================
    //  Fuente de respaldo y maquetación de texto Unicode
    // =====================================================================
    /**
     * Fuentes del sistema con amplia cobertura (CJK, árabe, hebreo, cirílico,
     * griego...) que se usan, si existen, para los caracteres que Roboto no
     * tiene. Primero archivos TrueType sueltos y después colecciones.
     */
    private static final String[] FUENTES_RESPALDO_TTF = {
        "/System/Library/Fonts/Supplemental/Arial Unicode.ttf",
        "/Library/Fonts/Arial Unicode.ttf",
        "C:/Windows/Fonts/arialuni.ttf",
        "/usr/share/fonts/truetype/arphic/uming.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/dejavu/DejaVuSans.ttf",
        "C:/Windows/Fonts/seguisym.ttf"
    };
    private static final String[] FUENTES_RESPALDO_TTC = {
        "/System/Library/Fonts/PingFang.ttc",
        "/System/Library/Fonts/Hiragino Sans GB.ttc",
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/google-noto-cjk/NotoSansCJK-Regular.ttc",
        "C:/Windows/Fonts/msyh.ttc",
        "C:/Windows/Fonts/msgothic.ttc"
    };

    /**
     * Carga, si el sistema la tiene, una fuente con amplia cobertura Unicode
     * para usarla con los caracteres que la fuente principal no puede
     * dibujar. Se incrusta solo el subconjunto de glifos usado.
     *
     * @param document Documento en el que se incrustará.
     * @return La fuente, o {@code null} si no hay ninguna disponible.
     */
    public static PDFont cargarFuenteRespaldo(PDDocument document) {
        for (String ruta : FUENTES_RESPALDO_TTF) {
            java.io.File f = new java.io.File(ruta);
            if (f.isFile()) {
                try {
                    return PDType0Font.load(document, f);
                } catch (IOException | RuntimeException e) {
                    LOGGER.log(Level.FINE, "Fuente de respaldo no utilizable: " + ruta, e);
                }
            }
        }
        for (String ruta : FUENTES_RESPALDO_TTC) {
            java.io.File f = new java.io.File(ruta);
            if (!f.isFile()) {
                continue;
            }
            try {
                org.apache.fontbox.ttf.TrueTypeCollection ttc = new org.apache.fontbox.ttf.TrueTypeCollection(f);
                org.apache.fontbox.ttf.TrueTypeFont[] primera = new org.apache.fontbox.ttf.TrueTypeFont[1];
                ttc.processAllFonts(ttf -> {
                    if (primera[0] == null) {
                        primera[0] = ttf;
                    }
                });
                if (primera[0] != null) {
                    // La colección debe seguir abierta hasta guardar el PDF
                    return PDType0Font.load(document, primera[0], true);
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.log(Level.FINE, "Colección de fuentes no utilizable: " + ruta, e);
            }
        }
        return null;
    }

    /**
     * Carga la fuente de respaldo solo si algún texto tiene caracteres que la
     * fuente principal no puede dibujar (evita leer fuentes grandes del
     * sistema en cada exportación).
     *
     * @param document Documento.
     * @param principal Fuente principal.
     * @param textos Textos que se van a dibujar.
     * @return Fuente de respaldo, o {@code null} si no hace falta o no hay.
     */
    public static PDFont cargarFuenteRespaldoSiHaceFalta(PDDocument document, PDFont principal, Iterable<String> textos) {
        java.util.Set<Integer> vistos = new java.util.HashSet<>();
        for (String t : textos) {
            if (t == null) {
                continue;
            }
            for (int i = 0; i < t.length(); ) {
                int cp = t.codePointAt(i);
                i += Character.charCount(cp);
                if (cp < 0x250 || !vistos.add(cp)) {
                    continue; // latín básico/extendido: Roboto lo cubre
                }
                if (!puedeCodificar(principal, new String(Character.toChars(cp)))) {
                    return cargarFuenteRespaldo(document);
                }
            }
        }
        return null;
    }

    private static boolean puedeCodificar(PDFont font, String caracter) {
        if (font == null) {
            return false;
        }
        try {
            font.encode(caracter);
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Reordena visualmente el texto que contiene escritura de derecha a
     * izquierda (árabe, hebreo) para que se lea en el orden correcto al
     * dibujarlo de izquierda a derecha.
     *
     * @param texto Texto lógico.
     * @return Texto en orden visual (el mismo si no hay RTL).
     */
    public static String ordenVisual(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        char[] chars = texto.toCharArray();
        if (!java.text.Bidi.requiresBidi(chars, 0, chars.length)) {
            return texto;
        }
        java.text.Bidi bidi = new java.text.Bidi(texto, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
        int runs = bidi.getRunCount();
        String[] trozos = new String[runs];
        byte[] niveles = new byte[runs];
        for (int i = 0; i < runs; i++) {
            String trozo = texto.substring(bidi.getRunStart(i), bidi.getRunLimit(i));
            niveles[i] = (byte) bidi.getRunLevel(i);
            // Los tramos RTL se invierten por puntos de código (sin partir pares)
            trozos[i] = (niveles[i] % 2 == 1)
                    ? new StringBuilder(trozo).reverse().toString() : trozo;
        }
        java.text.Bidi.reorderVisually(niveles, 0, trozos, 0, runs);
        return String.join("", trozos);
    }

    /**
     * Divide el texto en tramos que una misma fuente puede dibujar. Los
     * caracteres que ninguna fuente tiene (p. ej. emojis de color) se
     * sustituyen por un espacio.
     */
    private static java.util.List<Object[]> tramos(String texto, PDFont principal, PDFont respaldo) {
        java.util.List<Object[]> res = new java.util.ArrayList<>();
        String limpio = texto.replaceAll("[\\p{Cntrl}]", " ");
        StringBuilder actual = new StringBuilder();
        PDFont fuenteActual = null;
        for (int i = 0; i < limpio.length(); ) {
            int cp = limpio.codePointAt(i);
            String c = new String(Character.toChars(cp));
            i += Character.charCount(cp);
            PDFont f;
            if (puedeCodificar(principal, c)) {
                f = principal;
            } else if (puedeCodificar(respaldo, c)) {
                f = respaldo;
            } else {
                f = principal;
                c = " ";
            }
            if (f != fuenteActual && actual.length() > 0) {
                res.add(new Object[]{fuenteActual, actual.toString()});
                actual.setLength(0);
            }
            fuenteActual = f;
            actual.append(c);
        }
        if (actual.length() > 0) {
            res.add(new Object[]{fuenteActual, actual.toString()});
        }
        return res;
    }

    /**
     * Ancho en puntos que ocupará el texto con esas fuentes y tamaño.
     *
     * @param texto Texto (en orden visual).
     * @param principal Fuente principal.
     * @param respaldo Fuente de respaldo (puede ser {@code null}).
     * @param tam Tamaño de fuente.
     * @return Ancho en puntos.
     */
    public static float anchoTexto(String texto, PDFont principal, PDFont respaldo, float tam) {
        float ancho = 0;
        for (Object[] t : tramos(texto == null ? "" : texto, principal, respaldo)) {
            try {
                ancho += ((PDFont) t[0]).getStringWidth((String) t[1]) / 1000f * tam;
            } catch (IOException | IllegalArgumentException e) {
                ancho += ((String) t[1]).length() * tam * 0.5f;
            }
        }
        return ancho;
    }

    /**
     * Dibuja el texto (ya dentro de un bloque {@code beginText}) cambiando a
     * la fuente de respaldo para los caracteres que la principal no tiene.
     *
     * @param cs Flujo de contenido en modo texto.
     * @param texto Texto lógico; se reordena si contiene RTL.
     * @param principal Fuente principal.
     * @param respaldo Fuente de respaldo (puede ser {@code null}).
     * @param tam Tamaño de fuente.
     * @throws IOException Si falla la escritura.
     */
    public static void mostrarTexto(org.apache.pdfbox.pdmodel.PDPageContentStream cs, String texto,
            PDFont principal, PDFont respaldo, float tam) throws IOException {
        for (Object[] t : tramos(ordenVisual(texto == null ? "" : texto), principal, respaldo)) {
            cs.setFont((PDFont) t[0], tam);
            cs.showText((String) t[1]);
        }
    }

    /**
     * Recorta el texto con "..." para que no supere el ancho indicado.
     *
     * @param texto Texto original.
     * @param principal Fuente principal.
     * @param respaldo Fuente de respaldo (puede ser {@code null}).
     * @param tam Tamaño de fuente.
     * @param maxAncho Ancho máximo en puntos.
     * @return Texto que cabe en el ancho.
     */
    public static String ajustarAncho(String texto, PDFont principal, PDFont respaldo, float tam, float maxAncho) {
        if (texto == null) {
            return "";
        }
        if (anchoTexto(ordenVisual(texto), principal, respaldo, tam) <= maxAncho) {
            return texto;
        }
        int total = texto.codePointCount(0, texto.length());
        for (int n = total - 1; n > 0; n--) {
            String candidato = texto.substring(0, texto.offsetByCodePoints(0, n)).stripTrailing() + "...";
            if (anchoTexto(ordenVisual(candidato), principal, respaldo, tam) <= maxAncho) {
                return candidato;
            }
        }
        return "...";
    }

    /**
     * Ajuste de línea real: reparte el texto en líneas que no superan el
     * ancho indicado, respetando los saltos de línea y partiendo por
     * caracteres las palabras que no caben solas.
     *
     * @param texto Texto original.
     * @param principal Fuente principal.
     * @param respaldo Fuente de respaldo (puede ser {@code null}).
     * @param tam Tamaño de fuente.
     * @param maxAncho Ancho máximo en puntos.
     * @return Líneas resultantes.
     */
    public static java.util.List<String> partirEnLineas(String texto, PDFont principal, PDFont respaldo,
            float tam, float maxAncho) {
        java.util.List<String> lineas = new java.util.ArrayList<>();
        if (texto == null) {
            return lineas;
        }
        for (String parrafo : texto.split("\n", -1)) {
            StringBuilder linea = new StringBuilder();
            for (String palabra : parrafo.split(" ")) {
                String prueba = linea.length() == 0 ? palabra : linea + " " + palabra;
                if (anchoTexto(ordenVisual(prueba), principal, respaldo, tam) <= maxAncho) {
                    linea.setLength(0);
                    linea.append(prueba);
                    continue;
                }
                if (linea.length() > 0) {
                    lineas.add(linea.toString());
                    linea.setLength(0);
                }
                // Palabra más ancha que la línea: se parte por caracteres
                String resto = palabra;
                while (!resto.isEmpty() && anchoTexto(ordenVisual(resto), principal, respaldo, tam) > maxAncho) {
                    int n = resto.codePointCount(0, resto.length());
                    int corte = n - 1;
                    while (corte > 1 && anchoTexto(ordenVisual(resto.substring(0, resto.offsetByCodePoints(0, corte))),
                            principal, respaldo, tam) > maxAncho) {
                        corte--;
                    }
                    int fin = resto.offsetByCodePoints(0, Math.max(1, corte));
                    lineas.add(resto.substring(0, fin));
                    resto = resto.substring(fin);
                }
                linea.append(resto);
            }
            lineas.add(linea.toString());
        }
        return lineas;
    }
}
