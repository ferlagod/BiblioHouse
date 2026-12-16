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

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Validaciones de rutas e identificadores procedentes de datos no fiables
 * (JSON importados, bibliotecas sincronizadas desde NextCloud...).
 * <ul>
 * <li>El {@code id} de un libro se usa como nombre de archivo en
 * {@code covers/} y {@code ebooks/}: solo se aceptan caracteres seguros para
 * que no pueda escapar de esas carpetas ({@code ../../}).</li>
 * <li>Solo se abren con la aplicación del sistema archivos digitales con
 * extensiones de libro conocidas, nunca ejecutables ni rutas de red UNC.</li>
 * </ul>
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public final class RutasSeguras {

    private static final Pattern ID_VALIDO = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");

    /**
     * Extensiones de libro digital que se pueden abrir con la aplicación
     * predeterminada del sistema.
     */
    public static final Set<String> EXTENSIONES_DIGITALES = Set.of(
            ".pdf", ".epub", ".mobi", ".azw3", ".cbz", ".cbr", ".txt");

    private RutasSeguras() {
    }

    /**
     * Convierte un texto (p. ej. un nombre) en un nombre de archivo seguro:
     * sin separadores de ruta ni caracteres reservados en Windows/macOS.
     *
     * @param texto Texto de origen; puede ser {@code null}.
     * @param porDefecto Valor si el texto queda vacío.
     * @return Nombre apto para un archivo (máx. 80 caracteres).
     */
    public static String nombreArchivoSeguro(String texto, String porDefecto) {
        if (texto == null) {
            return porDefecto;
        }
        String limpio = texto.trim()
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "")
                .replaceAll("\\s+", "_")
                .replaceAll("^\\.+", "");
        if (limpio.length() > 80) {
            limpio = limpio.substring(0, 80);
        }
        return limpio.isEmpty() ? porDefecto : limpio;
    }

    /**
     * Indica si un identificador es seguro para usarlo como nombre de archivo.
     *
     * @param id Identificador.
     * @return true si solo contiene letras, dígitos, '-' o '_' (1-64).
     */
    public static boolean esIdValido(String id) {
        return id != null && ID_VALIDO.matcher(id).matches();
    }

    /**
     * Devuelve el identificador si es seguro, o un UUID nuevo si no lo es.
     *
     * @param id Identificador original.
     * @return Identificador apto para nombre de archivo.
     */
    public static String idSeguro(String id) {
        return esIdValido(id) ? id : UUID.randomUUID().toString();
    }

    /**
     * Indica si una ruta es una ruta de red UNC ({@code \\servidor\...} o
     * {@code //servidor/...}). Abrirlas en Windows filtra credenciales NTLM.
     *
     * @param ruta Ruta.
     * @return true si es UNC.
     */
    public static boolean esRutaUnc(String ruta) {
        return ruta != null && (ruta.startsWith("\\\\") || ruta.startsWith("//"));
    }

    /**
     * Indica si un archivo digital puede abrirse con la aplicación del
     * sistema: extensión de libro conocida y ruta local (no UNC).
     *
     * @param archivo Archivo.
     * @return true si está permitido.
     */
    public static boolean esArchivoDigitalPermitido(File archivo) {
        if (archivo == null || esRutaUnc(archivo.getPath())) {
            return false;
        }
        String nombre = archivo.getName().toLowerCase(Locale.ROOT);
        for (String ext : EXTENSIONES_DIGITALES) {
            if (nombre.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resuelve un nombre de archivo dentro de una carpeta, garantizando que el
     * resultado canónico no escapa de ella.
     *
     * @param base Carpeta base.
     * @param nombre Nombre (o ruta relativa) del archivo.
     * @return El archivo resuelto, o null si saldría de la carpeta base.
     */
    public static File resolverDentroDe(File base, String nombre) {
        if (base == null || nombre == null || nombre.isBlank()) {
            return null;
        }
        try {
            File baseCanonica = base.getCanonicalFile();
            File destino = new File(baseCanonica, nombre).getCanonicalFile();
            String prefijo = baseCanonica.getPath() + File.separator;
            return destino.getPath().startsWith(prefijo) ? destino : null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Indica si un archivo está dentro de la carpeta indicada (tras
     * canonicalizar ambas rutas).
     *
     * @param base Carpeta base.
     * @param archivo Archivo.
     * @return true si el archivo está dentro de la carpeta.
     */
    public static boolean estaDentroDe(File base, File archivo) {
        if (base == null || archivo == null) {
            return false;
        }
        try {
            String prefijo = base.getCanonicalPath() + File.separator;
            return archivo.getCanonicalPath().startsWith(prefijo);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Lee los primeros bytes de un archivo.
     */
    private static byte[] cabecera(File archivo, int n) {
        if (archivo == null || !archivo.isFile()) {
            return new byte[0];
        }
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(archivo.toPath())) {
            return in.readNBytes(n);
        } catch (IOException e) {
            return new byte[0];
        }
    }

    private static boolean empiezaPor(byte[] b, int desde, String ascii) {
        byte[] patron = ascii.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        if (b.length < desde + patron.length) {
            return false;
        }
        for (int i = 0; i < patron.length; i++) {
            if (b[desde + i] != patron[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Identifica el formato de una imagen por su firma binaria
     * (<i>magic bytes</i>), sin fiarse de la extensión.
     *
     * @param b Primeros bytes del archivo (al menos 12).
     * @return ".jpg", ".png", ".gif", ".webp" o null si no es una imagen
     * reconocida.
     */
    public static String tipoImagen(byte[] b) {
        if (b == null) {
            return null;
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && empiezaPor(b, 1, "PNG\r\n")) {
            return ".png";
        }
        if (empiezaPor(b, 0, "GIF87a") || empiezaPor(b, 0, "GIF89a")) {
            return ".gif";
        }
        if (empiezaPor(b, 0, "RIFF") && empiezaPor(b, 8, "WEBP")) {
            return ".webp";
        }
        return null;
    }

    /**
     * Comprueba por su firma binaria que un archivo es una imagen.
     *
     * @param archivo Archivo.
     * @return true si es JPEG, PNG, GIF o WebP.
     */
    public static boolean esImagenReal(File archivo) {
        return tipoImagen(cabecera(archivo, 16)) != null;
    }

    /**
     * Comprueba por su firma binaria que un archivo corresponde al formato de
     * libro digital que indica su extensión (EPUB/CBZ = ZIP, PDF, MOBI/AZW3,
     * CBR = RAR). Los .txt se aceptan siempre.
     *
     * @param archivo Archivo.
     * @return true si la firma coincide con la extensión.
     */
    public static boolean esEbookReal(File archivo) {
        if (archivo == null) {
            return false;
        }
        String nombre = archivo.getName().toLowerCase(Locale.ROOT);
        byte[] b = cabecera(archivo, 68);
        if (nombre.endsWith(".epub") || nombre.endsWith(".cbz")) {
            return empiezaPor(b, 0, "PK\u0003\u0004");
        }
        if (nombre.endsWith(".pdf")) {
            // La firma puede ir precedida de basura (la norma admite 1 KB)
            byte[] inicio = cabecera(archivo, 1024);
            return new String(inicio, java.nio.charset.StandardCharsets.ISO_8859_1).contains("%PDF-");
        }
        if (nombre.endsWith(".mobi") || nombre.endsWith(".azw3")) {
            return empiezaPor(b, 60, "BOOKMOBI") || empiezaPor(b, 60, "TEXtREAd");
        }
        if (nombre.endsWith(".cbr")) {
            return empiezaPor(b, 0, "Rar!");
        }
        return nombre.endsWith(".txt");
    }

    /**
     * Restringe los permisos de un archivo o carpeta al propietario (0600 /
     * 0700) en sistemas POSIX. En otros sistemas no hace nada.
     *
     * @param ruta Archivo o carpeta.
     */
    public static void restringirAlPropietario(java.nio.file.Path ruta) {
        if (ruta == null || !java.nio.file.Files.exists(ruta)
                || !java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        try {
            String permisos = java.nio.file.Files.isDirectory(ruta) ? "rwx------" : "rw-------";
            java.nio.file.Files.setPosixFilePermissions(ruta,
                    java.nio.file.attribute.PosixFilePermissions.fromString(permisos));
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            // No crítico: se mantienen los permisos por defecto
        }
    }
}
