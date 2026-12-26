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

import com.bibliohouse.utils.RutasSeguras;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Prepara un e-book para enviarlo al Kindle mediante la web "Send to Kindle"
 * de Amazon. BiblioHouse no sube nada: el usuario arrastra el archivo a la web.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public final class EnvioKindle {

    /** Página de Amazon para subir documentos al Kindle. */
    public static final URI URL_WEB = URI.create("https://www.amazon.com/sendtokindle");

    /** Tamaño máximo que admite la web de Amazon (200 MB). */
    static final long TAMANO_MAXIMO = 200L * 1024 * 1024;

    /** Resultado de comprobar si un archivo se puede enviar. */
    public enum Estado {
        VALIDO, NO_EXISTE, FORMATO_NO_ADMITIDO, DANADO, DEMASIADO_GRANDE
    }

    private EnvioKindle() {
    }

    /**
     * Comprueba si Amazon admite el archivo.
     *
     * @param archivo Archivo digital del libro.
     * @return El estado; {@link Estado#VALIDO} si se puede enviar.
     */
    public static Estado comprobar(File archivo) {
        if (archivo == null || !RutasSeguras.esArchivoDigitalPermitido(archivo)) {
            return Estado.FORMATO_NO_ADMITIDO;
        }
        if (!archivo.isFile()) {
            return Estado.NO_EXISTE;
        }
        String extension = extension(archivo);
        if (!extension.equals(".epub") && !extension.equals(".pdf") && !extension.equals(".txt")) {
            return Estado.FORMATO_NO_ADMITIDO;
        }
        if (!RutasSeguras.esEbookReal(archivo)) {
            return Estado.DANADO;
        }
        return archivo.length() > TAMANO_MAXIMO ? Estado.DEMASIADO_GRANDE : Estado.VALIDO;
    }

    /**
     * Copia el e-book, con el título y el autor como nombre, a una carpeta
     * temporal en la que es el único archivo. En la biblioteca los e-books se
     * llaman como el id del libro y serían difíciles de reconocer. La copia se
     * borra al cerrar la aplicación.
     *
     * @param libro Libro que se envía.
     * @param archivo Archivo digital del libro.
     * @return La copia creada.
     * @throws IOException Si no se puede copiar.
     */
    public static File prepararCopia(Libro libro, File archivo) throws IOException {
        Path carpeta = Files.createTempDirectory("bibliohouse-kindle-");
        // deleteOnExit borra en orden inverso: primero el archivo y luego la carpeta
        carpeta.toFile().deleteOnExit();
        Path copia = carpeta.resolve(nombreLegible(libro) + extension(archivo));
        copia.toFile().deleteOnExit();
        Files.copy(archivo.toPath(), copia);
        return copia.toFile();
    }

    private static String nombreLegible(Libro libro) {
        String titulo = libro.getTitulo() == null ? "" : libro.getTitulo().trim();
        String autor = libro.getAutor() == null ? "" : libro.getAutor().trim();
        String nombre = titulo.isEmpty() || autor.isEmpty() ? titulo + autor : titulo + " - " + autor;
        return RutasSeguras.nombreArchivoSeguro(nombre, "libro").replace('_', ' ').trim();
    }

    private static String extension(File archivo) {
        String nombre = archivo.getName().toLowerCase(Locale.ROOT);
        int punto = nombre.lastIndexOf('.');
        return punto < 0 ? "" : nombre.substring(punto);
    }
}
