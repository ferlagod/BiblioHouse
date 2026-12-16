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
}
