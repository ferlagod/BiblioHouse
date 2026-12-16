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

import com.bibliohouse.utils.ImageLoader;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Servicio para extraer metadatos y portadas de archivos de e-books (EPUB, PDF,
 * MOBI). Utiliza APIs estándar de Java (ZIP + XML) para EPUB y PDFBox para PDF.
 * No requiere dependencias externas adicionales.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class EbookMetadataService {

    /**
     * Límites de lectura de entradas del ZIP de un EPUB, para que un archivo
     * malicioso no agote la memoria.
     */
    private static final int MAX_XHTML_BYTES = 5 * 1024 * 1024;
    /**
     * Límites frente a "zip bombs": número de entradas del EPUB y tamaño
     * descomprimido máximo de los XML de metadatos (container.xml, .opf).
     */
    private static final int MAX_ENTRADAS_ZIP = 10_000;
    private static final int MAX_XML_BYTES = 2 * 1024 * 1024;
    /**
     * Lado mayor máximo (px) al renderizar la primera página de un PDF.
     */
    private static final int MAX_LADO_RENDER_PDF = 1200;
    private static final int MAX_PORTADA_BYTES = 15 * 1024 * 1024;

    private static final Logger LOGGER = Logger.getLogger(EbookMetadataService.class.getName());

    /**
     * Extensiones de archivo aceptadas como e-books.
     */
    private static final String[] EXTENSIONES_EBOOK = {".epub", ".pdf", ".mobi"};

    /**
     * Copia el archivo del e-book a la carpeta local "ebooks" dentro del
     * directorio de la base de datos del usuario, de forma similar a las
     * portadas.
     *
     * @param rutaOriginal Ruta original del archivo.
     * @param idLibro ID único del libro (usado para el nombre del archivo).
     * @param carpetaUsuario Carpeta base de datos del usuario.
     * @return La nueva ruta absoluta, o la original si falla.
     */
    public static String hacerEbookLocalOffline(String rutaOriginal, String idLibro, String carpetaUsuario) {
        if (rutaOriginal == null || rutaOriginal.isEmpty() || idLibro == null) {
            return rutaOriginal;
        }

        File dirEbooks = new File(carpetaUsuario, "ebooks");
        if (!dirEbooks.exists()) {
            dirEbooks.mkdirs();
        }

        File archivoOrigen = new File(rutaOriginal);
        if (!archivoOrigen.exists()) {
            return rutaOriginal;
        }

        // Extraer extensión original
        String name = archivoOrigen.getName().toLowerCase(java.util.Locale.ROOT);
        String extension = "";
        if (name.endsWith(".epub")) {
            extension = ".epub";
        } else if (name.endsWith(".pdf")) {
            extension = ".pdf";
        } else if (name.endsWith(".mobi")) {
            extension = ".mobi";
        } else {
            int lastDot = name.lastIndexOf(".");
            if (lastDot > 0) {
                extension = name.substring(lastDot);
            }
        }

        if (!extension.matches("\\.[a-z0-9]{1,8}")) {
            extension = "";
        }
        File archivoDestino = new File(dirEbooks, com.bibliohouse.utils.RutasSeguras.idSeguro(idLibro) + extension);

        try {
            if (!archivoOrigen.getCanonicalPath().equals(archivoDestino.getCanonicalPath())) {
                Files.copy(archivoOrigen.toPath(), archivoDestino.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            return archivoDestino.getAbsolutePath();
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "No se pudo copiar el ebook a local: " + e.getMessage());
            return rutaOriginal;
        }
    }

    /**
     * Comprueba si un archivo es un e-book soportado por su extensión y su
     * firma binaria.
     *
     * @param archivo El archivo a comprobar.
     * @return true si la extensión es .epub, .pdf o .mobi.
     */
    public static boolean esArchivoEbook(File archivo) {
        if (archivo == null || !archivo.isFile()) {
            return false;
        }
        String nombre = archivo.getName().toLowerCase(java.util.Locale.ROOT);
        for (String ext : EXTENSIONES_EBOOK) {
            if (nombre.endsWith(ext)) {
                // Además de la extensión se comprueba la firma binaria: un
                // archivo cualquiera renombrado no se trata como e-book.
                return com.bibliohouse.utils.RutasSeguras.esEbookReal(archivo);
            }
        }
        return false;
    }

    /**
     * Crea un objeto Libro a partir de un archivo de e-book. Extrae metadatos y
     * portada según el formato del archivo.
     *
     * @param archivo El archivo EPUB, PDF o MOBI.
     * @param rutaUsuario Ruta del directorio del usuario para guardar portadas.
     * @return Un nuevo Libro con los datos extraídos y marcado como digital.
     */
    public static Libro crearLibroDesdeArchivo(File archivo, String rutaUsuario) {
        Libro libro = extraerMetadatos(archivo, rutaUsuario);
        if (libro != null) {
            String rutaCopiada = hacerEbookLocalOffline(archivo.getAbsolutePath(), libro.getId(), rutaUsuario);
            libro.setRutaArchivoDigital(rutaCopiada);
        }
        return libro;
    }

    /**
     * Extrae metadatos y portada de un e-book <b>sin</b> copiar el archivo a
     * {@code ebooks/}. Útil cuando solo se quiere la portada o los datos (p.
     * ej. en el formulario de edición, donde el archivo se copia al guardar) y
     * así no quedan copias huérfanas si el usuario cancela.
     *
     * @param archivo El archivo EPUB, PDF o MOBI.
     * @param rutaUsuario Ruta del directorio del usuario para guardar portadas.
     * @return Libro con los metadatos (su ruta digital apunta al original), o
     * {@code null} si el archivo no existe o no es un e-book soportado.
     */
    public static Libro extraerMetadatos(File archivo, String rutaUsuario) {
        if (archivo == null || !archivo.exists()) {
            return null;
        }

        String nombre = archivo.getName().toLowerCase(java.util.Locale.ROOT);
        Libro libro;

        if (nombre.endsWith(".epub")) {
            libro = extraerDesdeEpub(archivo, rutaUsuario);
        } else if (nombre.endsWith(".pdf")) {
            libro = extraerDesdePdf(archivo, rutaUsuario);
        } else if (nombre.endsWith(".mobi")) {
            libro = extraerDesdeMobi(archivo);
        } else {
            return null;
        }

        if (libro != null) {
            libro.setEsDigital(true);
            libro.setRutaArchivoDigital(archivo.getAbsolutePath());
            libro.setPoseido(true);
        }

        return libro;
    }

    /**
     * Borra las copias que {@link #crearLibroDesdeArchivo} dejó en
     * {@code ebooks/} y {@code covers/} para un libro que finalmente no se
     * añade (p. ej. porque ya existía). Solo toca archivos dentro de esas
     * carpetas del usuario; nunca el original.
     *
     * @param libro Libro importado y descartado.
     * @param rutaUsuario Carpeta del usuario.
     */
    public static void descartarArchivosImportados(Libro libro, String rutaUsuario) {
        if (libro == null || rutaUsuario == null) {
            return;
        }
        borrarSiEstaEn(libro.getRutaArchivoDigital(), new File(rutaUsuario, "ebooks"));
        borrarSiEstaEn(libro.getPortadaURL(), new File(rutaUsuario, "covers"));
    }

    private static void borrarSiEstaEn(String ruta, File carpeta) {
        if (ruta == null || ruta.isBlank() || ruta.startsWith("http")) {
            return;
        }
        File f = new File(ruta);
        if (com.bibliohouse.utils.RutasSeguras.estaDentroDe(carpeta, f)) {
            try {
                Files.deleteIfExists(f.toPath());
            } catch (IOException e) {
                LOGGER.log(Level.FINE, "No se pudo borrar la copia descartada: " + f.getName(), e);
            }
        }
    }

    // ==================== EPUB ====================
    /**
     * Extrae metadatos y portada de un archivo EPUB. Un EPUB es un ZIP que
     * contiene un archivo OPF con metadatos Dublin Core y referencias a la
     * portada.
     */
    private static Libro extraerDesdeEpub(File archivo, String rutaUsuario) {
        Libro libro = new Libro();

        try (ZipFile zip = new ZipFile(archivo)) {
            comprobarTamanoZip(zip);
            // 1. Localizar el archivo OPF (content.opf) desde container.xml
            String opfPath = encontrarOpfPath(zip);
            if (opfPath == null) {
                // Fallback: intentar content.opf directamente
                opfPath = "content.opf";
            }

            ZipEntry opfEntry = zip.getEntry(opfPath);
            if (opfEntry == null) {
                // Segundo fallback: buscar cualquier .opf en el ZIP
                opfPath = buscarEntradaConExtension(zip, ".opf");
                if (opfPath != null) {
                    opfEntry = zip.getEntry(opfPath);
                }
            }

            if (opfEntry != null) {
                // El directorio base del OPF para resolver rutas relativas
                String opfDir = "";
                int lastSlash = opfPath.lastIndexOf('/');
                if (lastSlash >= 0) {
                    opfDir = opfPath.substring(0, lastSlash + 1);
                }

                Document doc = parsearXmlEntrada(zip, opfEntry);
                if (doc != null) {
                    extraerMetadatosDublinCore(doc, libro);
                    extraerPortadaEpub(zip, doc, opfDir, libro, rutaUsuario);
                }
            }

            // Si no se pudo extraer el título, usar el nombre del archivo
            if (libro.getTitulo() == null || libro.getTitulo().isEmpty()) {
                libro.setTitulo(nombreSinExtension(archivo.getName()));
            }

        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Error al leer EPUB: " + archivo.getName(), e);
            libro.setTitulo(nombreSinExtension(archivo.getName()));
        }

        return libro;
    }

    /**
     * Busca la ruta del archivo OPF dentro del container.xml estándar.
     */
    private static String encontrarOpfPath(ZipFile zip) {
        ZipEntry container = zip.getEntry("META-INF/container.xml");
        if (container == null) {
            return null;
        }

        try {
            Document doc = parsearXmlEntrada(zip, container);
            if (doc == null) {
                return null;
            }

            NodeList rootfiles = doc.getElementsByTagName("rootfile");
            for (int i = 0; i < rootfiles.getLength(); i++) {
                Element el = (Element) rootfiles.item(i);
                String fullPath = el.getAttribute("full-path");
                if (fullPath != null && !fullPath.isEmpty()) {
                    return fullPath;
                }
            }
        } catch (IOException e) {
            LOGGER.log(Level.FINE, "Error leyendo container.xml", e);
        }

        return null;
    }

    /**
     * Busca la primera entrada en el ZIP con la extensión dada.
     */
    private static String buscarEntradaConExtension(ZipFile zip, String extension) {
        return zip.stream()
                .filter(e -> e.getName().toLowerCase(java.util.Locale.ROOT).endsWith(extension))
                .map(ZipEntry::getName)
                .findFirst()
                .orElse(null);
    }

    /**
     * Extrae metadatos Dublin Core del documento OPF.
     */
    private static void extraerMetadatosDublinCore(Document doc, Libro libro) {
        // Título
        String titulo = obtenerTextoElemento(doc, "dc:title");
        if (titulo == null) {
            titulo = obtenerTextoElemento(doc, "title");
        }
        if (titulo != null) {
            libro.setTitulo(titulo.trim());
        }

        // Autor
        String autor = obtenerTextoElemento(doc, "dc:creator");
        if (autor == null) {
            autor = obtenerTextoElemento(doc, "creator");
        }
        if (autor != null) {
            libro.setAutor(autor.trim());
        }

        // Editorial
        String editorial = obtenerTextoElemento(doc, "dc:publisher");
        if (editorial == null) {
            editorial = obtenerTextoElemento(doc, "publisher");
        }
        if (editorial != null) {
            libro.setEditorial(editorial.trim());
        }

        // Fecha (año)
        String fecha = obtenerTextoElemento(doc, "dc:date");
        if (fecha == null) {
            fecha = obtenerTextoElemento(doc, "date");
        }
        if (fecha != null) {
            // Puede ser "2020-01-15" o solo "2020"
            String anio = fecha.trim();
            if (anio.length() >= 4) {
                libro.setAño(anio.substring(0, 4));
            }
        }

        // Género/Categoría
        String genero = obtenerTextoElemento(doc, "dc:subject");
        if (genero == null) {
            genero = obtenerTextoElemento(doc, "subject");
        }
        if (genero != null) {
            libro.setGenero(genero.trim());
        }

        // ISBN (buscar en dc:identifier con esquema ISBN)
        NodeList identifiers = doc.getElementsByTagName("dc:identifier");
        if (identifiers.getLength() == 0) {
            identifiers = doc.getElementsByTagName("identifier");
        }
        for (int i = 0; i < identifiers.getLength(); i++) {
            Element el = (Element) identifiers.item(i);
            String scheme = el.getAttribute("opf:scheme");
            String text = el.getTextContent();
            if ("ISBN".equalsIgnoreCase(scheme)
                    || (text != null && text.replaceAll("[^0-9X]", "").length() >= 10)) {
                String isbn = text.trim().replaceAll("^(urn:isbn:|ISBN:?\\s*)", "");
                libro.setIsbn(isbn);
                break;
            }
        }
    }

    /**
     * Intenta extraer la portada embebida del EPUB localizando la entrada a
     * través del manifiesto OPF (EPUB 2 y 3) o mediante búsqueda de
     * contingencia.
     */
    private static void extraerPortadaEpub(ZipFile zip, Document opfDoc, String opfDir,
            Libro libro, String rutaUsuario) {
        try {
            ZipEntry coverEntry = buscarCoverEntryEnOpf(zip, opfDoc, opfDir);

            // Fallback: buscar directamente en el ZIP si hay una imagen nombrada "cover"
            if (coverEntry == null) {
                coverEntry = zip.stream()
                        .filter(e -> {
                            String n = e.getName().toLowerCase(java.util.Locale.ROOT);
                            return (n.endsWith("/cover.jpg") || n.endsWith("/cover.jpeg")
                                    || n.endsWith("/cover.png") || n.endsWith("/cover.webp")
                                    || n.equals("cover.jpg") || n.equals("cover.jpeg")
                                    || n.equals("cover.png") || n.equals("cover.webp"));
                        })
                        .findFirst()
                        .orElse(null);
            }

            if (coverEntry != null) {
                try (InputStream is = zip.getInputStream(coverEntry)) {
                    guardarPortadaDesdeStream(is, libro, rutaUsuario);
                }
            }
        } catch (IOException e) {
            LOGGER.log(Level.FINE, "No se pudo extraer portada del EPUB", e);
        }
    }

    /**
     * Localiza la entrada ZipEntry de la portada analizando el manifiesto OPF.
     */
    private static ZipEntry buscarCoverEntryEnOpf(ZipFile zip, Document opfDoc, String opfDir) {
        try {
            String coverHref = null;

            // 1. Buscar en <meta name="cover" content="xxx"/> (EPUB 2)
            String coverId = null;
            NodeList metaNodes = opfDoc.getElementsByTagName("meta");
            for (int i = 0; i < metaNodes.getLength(); i++) {
                Element meta = (Element) metaNodes.item(i);
                if ("cover".equalsIgnoreCase(meta.getAttribute("name"))) {
                    coverId = meta.getAttribute("content");
                    break;
                }
            }

            // 2. Buscar el item con ese ID en el manifest
            NodeList items = opfDoc.getElementsByTagName("item");
            if (coverId != null && !coverId.isBlank()) {
                for (int i = 0; i < items.getLength(); i++) {
                    Element item = (Element) items.item(i);
                    if (coverId.equals(item.getAttribute("id"))) {
                        coverHref = item.getAttribute("href");
                        break;
                    }
                }
            }

            // 3. Fallback: buscar item con properties="cover-image" (EPUB 3)
            if (coverHref == null || coverHref.isBlank()) {
                for (int i = 0; i < items.getLength(); i++) {
                    Element item = (Element) items.item(i);
                    String props = item.getAttribute("properties");
                    if (props != null && props.contains("cover-image")) {
                        coverHref = item.getAttribute("href");
                        break;
                    }
                }
            }

            // 4. Fallback: buscar item con media-type de imagen y "cover" en el id o href
            if (coverHref == null || coverHref.isBlank()) {
                for (int i = 0; i < items.getLength(); i++) {
                    Element item = (Element) items.item(i);
                    String mediaType = item.getAttribute("media-type");
                    String id = item.getAttribute("id");
                    String href = item.getAttribute("href");
                    if (mediaType != null && mediaType.toLowerCase(java.util.Locale.ROOT).startsWith("image/")) {
                        if ((id != null && id.toLowerCase(java.util.Locale.ROOT).contains("cover"))
                                || (href != null && href.toLowerCase(java.util.Locale.ROOT).contains("cover"))) {
                            coverHref = href;
                            break;
                        }
                    }
                }
            }

            // 5. Fallback: buscar en <guide><reference type="cover" href="..."/>
            if (coverHref == null || coverHref.isBlank()) {
                NodeList refs = opfDoc.getElementsByTagName("reference");
                for (int i = 0; i < refs.getLength(); i++) {
                    Element ref = (Element) refs.item(i);
                    if ("cover".equalsIgnoreCase(ref.getAttribute("type"))) {
                        String refHref = ref.getAttribute("href");
                        if (refHref != null && !refHref.isBlank()) {
                            String lower = refHref.toLowerCase(java.util.Locale.ROOT);
                            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) {
                                coverHref = refHref;
                                break;
                            } else {
                                String imgHref = extraerImagenDePaginaXhtml(zip, opfDir, refHref);
                                if (imgHref != null) {
                                    coverHref = imgHref;
                                    break;
                                }
                            }
                        }
                    }
                }
            }

            // 6. Resolver ruta relativa al directorio del OPF
            if (coverHref != null && !coverHref.isBlank()) {
                String fullCoverPath = resolverRutaZip(opfDir, coverHref);
                ZipEntry coverEntry = zip.getEntry(fullCoverPath);
                if (coverEntry == null) {
                    coverEntry = zip.getEntry(coverHref);
                }
                return coverEntry;
            }
        } catch (Exception e) {
            LOGGER.log(Level.FINE, "Error analizando manifiesto OPF para portada", e);
        }
        return null;
    }

    /**
     * Extrae la referencia a una imagen dentro de un documento XHTML de portada
     * en un EPUB.
     */
    private static String extraerImagenDePaginaXhtml(ZipFile zip, String opfDir, String xhtmlHref) {
        try {
            String path = resolverRutaZip(opfDir, xhtmlHref);
            ZipEntry xhtmlEntry = zip.getEntry(path);
            if (xhtmlEntry == null) {
                xhtmlEntry = zip.getEntry(xhtmlHref);
            }
            if (xhtmlEntry != null) {
                try (InputStream is = zip.getInputStream(xhtmlEntry)) {
                    // Tope de lectura: un EPUB manipulado podría declarar entradas gigantes (zip bomb)
                    String contenido = new String(is.readNBytes(MAX_XHTML_BYTES), StandardCharsets.UTF_8);
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                            "(?i)<(?:img|image)[^>]+(?:src|href)=[\"']([^\"']+\\.(?:jpg|jpeg|png|webp))[\"']"
                    ).matcher(contenido);
                    if (m.find()) {
                        String relImg = m.group(1);
                        int lastSlash = xhtmlHref.lastIndexOf('/');
                        String xhtmlDir = lastSlash >= 0 ? xhtmlHref.substring(0, lastSlash + 1) : "";
                        return xhtmlDir + relImg;
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    /**
     * Resuelve y normaliza una ruta relativa dentro de un archivo ZIP.
     */
    private static String resolverRutaZip(String baseDir, String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return null;
        }
        try {
            relativePath = java.net.URLDecoder.decode(relativePath, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
        if (baseDir == null || baseDir.isBlank() || relativePath.startsWith("/")) {
            return relativePath.startsWith("/") ? relativePath.substring(1) : relativePath;
        }
        String combined = baseDir + relativePath;
        try {
            return java.nio.file.Paths.get(combined).normalize().toString().replace('\\', '/');
        } catch (Exception e) {
            return combined;
        }
    }

    // ==================== PDF ====================
    /**
     * Extrae la primera página de un PDF como portada y usa el nombre del
     * archivo como título. Renderiza la primera página a 72 DPI (dimensión
     * estándar ~600 px) ejecutándose en ~20-30 ms y guardándola optimizada en
     * JPEG al 85%.
     */
    private static Libro extraerDesdePdf(File archivo, String rutaUsuario) {
        Libro libro = new Libro();
        libro.setTitulo(nombreSinExtension(archivo.getName()));

        try (PDDocument pdf = Loader.loadPDF(archivo, org.apache.pdfbox.io.IOUtils.createTempFileOnlyStreamCache())) {
            // Intentar extraer título y autor del metadato PDF
            if (pdf.getDocumentInformation() != null) {
                String titulo = pdf.getDocumentInformation().getTitle();
                if (titulo != null && !titulo.isBlank()) {
                    libro.setTitulo(titulo.trim());
                }
                String autor = pdf.getDocumentInformation().getAuthor();
                if (autor != null && !autor.isBlank()) {
                    libro.setAutor(autor.trim());
                }
            }

            int paginasTotales = pdf.getNumberOfPages();
            if (paginasTotales > 0) {
                libro.setPaginasTotales(paginasTotales);
            }

            // Renderizar primera página como portada (72 DPI = ultrarrápido ~20-30 ms y ~600 px de ancho)
            if (paginasTotales > 0 && rutaUsuario != null) {
                BufferedImage firstPage = renderizarPrimeraPagina(pdf);

                File coversDir = new File(rutaUsuario, "covers");
                if (!coversDir.exists()) {
                    coversDir.mkdirs();
                }
                File archivoDestino = new File(coversDir, com.bibliohouse.utils.RutasSeguras.idSeguro(libro.getId()) + ".jpg");
                boolean ok = ImageLoader.redimensionarYComprimirPortada(firstPage, archivoDestino);
                if (ok && archivoDestino.exists() && archivoDestino.length() > 200) {
                    libro.setPortadaURL(archivoDestino.getAbsolutePath());
                }
            }

        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Error al leer PDF: " + archivo.getName(), e);
        }

        return libro;
    }

    /**
     * Extrae la portada de un archivo e-book (.epub o .pdf) y la guarda
     * directamente en la carpeta covers/ del usuario en formato JPEG comprimido
     * y optimizado.
     *
     * @param archivoEbook Archivo del libro digital.
     * @param idLibro ID único del libro para nombrar la portada.
     * @param rutaUsuario Carpeta de datos del usuario donde está covers/.
     * @return Ruta absoluta del archivo de portada guardado (.jpg), o null si
     * falló.
     */
    public static String extraerPortadaEbook(File archivoEbook, String idLibro, String rutaUsuario) {
        if (archivoEbook == null || !archivoEbook.exists() || idLibro == null || idLibro.isBlank()
                || rutaUsuario == null || rutaUsuario.isBlank()) {
            return null;
        }

        String nombre = archivoEbook.getName().toLowerCase(java.util.Locale.ROOT);
        File coversDir = new File(rutaUsuario, "covers");
        if (!coversDir.exists()) {
            coversDir.mkdirs();
        }
        File archivoDestino = new File(coversDir, com.bibliohouse.utils.RutasSeguras.idSeguro(idLibro) + ".jpg");

        if (nombre.endsWith(".epub")) {
            try (ZipFile zip = new ZipFile(archivoEbook)) {
                comprobarTamanoZip(zip);
                String opfPath = encontrarOpfPath(zip);
                if (opfPath == null) {
                    opfPath = "content.opf";
                }
                ZipEntry opfEntry = zip.getEntry(opfPath);
                if (opfEntry == null) {
                    opfPath = buscarEntradaConExtension(zip, ".opf");
                    if (opfPath != null) {
                        opfEntry = zip.getEntry(opfPath);
                    }
                }

                ZipEntry coverEntry = null;
                if (opfEntry != null) {
                    String opfDir = "";
                    int lastSlash = opfPath.lastIndexOf('/');
                    if (lastSlash >= 0) {
                        opfDir = opfPath.substring(0, lastSlash + 1);
                    }
                    Document doc = parsearXmlEntrada(zip, opfEntry);
                    if (doc != null) {
                        coverEntry = buscarCoverEntryEnOpf(zip, doc, opfDir);
                    }
                }

                if (coverEntry == null) {
                    coverEntry = zip.stream()
                            .filter(e -> {
                                String n = e.getName().toLowerCase(java.util.Locale.ROOT);
                                return (n.endsWith("/cover.jpg") || n.endsWith("/cover.jpeg")
                                        || n.endsWith("/cover.png") || n.endsWith("/cover.webp")
                                        || n.equals("cover.jpg") || n.equals("cover.jpeg")
                                        || n.equals("cover.png") || n.equals("cover.webp"));
                            })
                            .findFirst()
                            .orElse(null);
                }

                if (coverEntry != null) {
                    try (InputStream is = zip.getInputStream(coverEntry)) {
                        boolean ok = ImageLoader.redimensionarYComprimirPortada(is, archivoDestino);
                        if (ok && archivoDestino.exists() && archivoDestino.length() > 200) {
                            return archivoDestino.getAbsolutePath();
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.log(Level.FINE, "Error extrayendo portada de EPUB", e);
            }
        } else if (nombre.endsWith(".pdf")) {
            try (PDDocument pdf = Loader.loadPDF(archivoEbook, org.apache.pdfbox.io.IOUtils.createTempFileOnlyStreamCache())) {
                if (pdf.getNumberOfPages() > 0) {
                    BufferedImage firstPage = renderizarPrimeraPagina(pdf);
                    boolean ok = ImageLoader.redimensionarYComprimirPortada(firstPage, archivoDestino);
                    if (ok && archivoDestino.exists() && archivoDestino.length() > 200) {
                        return archivoDestino.getAbsolutePath();
                    }
                }
            } catch (Exception e) {
                LOGGER.log(Level.FINE, "Error extrayendo portada de PDF", e);
            }
        }

        return null;
    }

    /**
     * Comprueba si un libro digital carece de portada válida localmente y, si
     * es así, extrae automáticamente la portada desde su archivo digital (.epub
     * o .pdf).
     *
     * @param libro Libro a verificar y actualizar.
     * @param rutaUsuario Carpeta de datos del usuario.
     * @return true si se extrajo y asignó una nueva portada; false en caso
     * contrario.
     */
    public static boolean asegurarPortadaEbook(Libro libro, String rutaUsuario) {
        if (libro == null || !libro.isEsDigital() || libro.getRutaArchivoDigital() == null || libro.getRutaArchivoDigital().isBlank()) {
            return false;
        }

        String portada = libro.getPortadaURL();
        if (portada != null && !portada.isBlank() && !portada.contains("default_cover")) {
            File f = new File(portada);
            if (f.exists() && f.length() > 200) {
                return false; // Ya tiene portada local válida
            }
        }

        File ebookFile = new File(libro.getRutaArchivoDigital());
        if (!ebookFile.exists() && rutaUsuario != null) {
            File alt = new File(rutaUsuario + File.separator + "ebooks",
                    ImageLoader.extraerNombreArchivo(libro.getRutaArchivoDigital()));
            if (alt.exists()) {
                ebookFile = alt;
            } else if (libro.getId() != null && !libro.getId().isBlank()) {
                for (String ext : new String[]{".epub", ".pdf", ".mobi", ".azw3", ".cbz"}) {
                    File altId = new File(rutaUsuario + File.separator + "ebooks", libro.getId() + ext);
                    if (altId.exists()) {
                        ebookFile = altId;
                        break;
                    }
                }
            }
        }

        if (ebookFile.exists() && ebookFile.isFile()) {
            String idLibro = libro.getId() != null && !libro.getId().isBlank() ? libro.getId() : java.util.UUID.randomUUID().toString();
            String portadaExtraida = extraerPortadaEbook(ebookFile, idLibro, rutaUsuario);
            if (portadaExtraida != null) {
                libro.setPortadaURL(portadaExtraida);
                return true;
            }
        }

        return false;
    }

    // ==================== MOBI ====================
    /**
     * Para MOBI solo usamos el nombre del archivo como título (no hay librería
     * Java ligera estándar para parsear MOBI).
     */
    private static Libro extraerDesdeMobi(File archivo) {
        Libro libro = new Libro();
        libro.setTitulo(nombreSinExtension(archivo.getName()));
        return libro;
    }

    // ==================== UTILIDADES ====================
    /**
     * Parsea un InputStream XML a un Document DOM.
     */
    private static Document parsearXml(InputStream is) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            // Seguridad (XXE): un EPUB es contenido no fiable. Se prohíben los
            // DOCTYPE y cualquier entidad externa para que no pueda leer
            // archivos locales ni hacer peticiones de red.
            factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(is);
        } catch (IOException | ParserConfigurationException | SAXException e) {
            LOGGER.log(Level.FINE, "Error parseando XML", e);
            return null;
        }
    }

    /**
     * Obtiene el texto del primer elemento con el tag dado.
     */
    private static String obtenerTextoElemento(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagName(tagName);
        if (nodes.getLength() > 0) {
            String text = nodes.item(0).getTextContent();
            if (text != null && !text.isBlank()) {
                return text;
            }
        }
        return null;
    }

    /**
     * Guarda la portada desde un InputStream en la carpeta de covers del
     * usuario, redimensionándola y comprimiéndola en JPEG al 85%.
     */
    private static void guardarPortadaDesdeStream(InputStream is, Libro libro,
            String rutaUsuario) {
        try {
            // Se lee una sola vez y con tope: antes el flujo ya se había
            // consumido al decodificar y el reintento leía cero bytes.
            byte[] bytes = is.readNBytes(MAX_PORTADA_BYTES + 1);
            if (bytes.length > MAX_PORTADA_BYTES) {
                LOGGER.log(Level.WARNING, "Portada de e-book demasiado grande; se ignora.");
                return;
            }
            if (bytes.length > 200) {
                guardarPortadaDesdeBytes(bytes, libro, rutaUsuario);
            }
        } catch (IOException e) {
            LOGGER.log(Level.FINE, "Error guardando portada desde stream", e);
        }
    }

    /**
     * Rechaza los ZIP con un número desproporcionado de entradas.
     */
    private static void comprobarTamanoZip(ZipFile zip) throws IOException {
        if (zip.size() > MAX_ENTRADAS_ZIP) {
            throw new IOException("EPUB con demasiadas entradas: " + zip.size());
        }
    }

    /**
     * Parsea una entrada XML de un ZIP leyendo como máximo
     * {@link #MAX_XML_BYTES} descomprimidos.
     */
    private static Document parsearXmlEntrada(ZipFile zip, ZipEntry entrada) throws IOException {
        try (InputStream is = zip.getInputStream(entrada)) {
            byte[] bytes = is.readNBytes(MAX_XML_BYTES + 1);
            if (bytes.length > MAX_XML_BYTES) {
                LOGGER.log(Level.WARNING, "XML de EPUB demasiado grande: {0}", entrada.getName());
                return null;
            }
            return parsearXml(new ByteArrayInputStream(bytes));
        }
    }

    /**
     * Renderiza la primera página de un PDF con una resolución que nunca
     * supera {@link #MAX_LADO_RENDER_PDF} px de lado: un MediaBox gigante no
     * puede agotar la memoria.
     */
    private static BufferedImage renderizarPrimeraPagina(PDDocument pdf) throws IOException {
        org.apache.pdfbox.pdmodel.common.PDRectangle caja = pdf.getPage(0).getCropBox();
        float ladoMayorPts = Math.max(caja.getWidth(), caja.getHeight());
        float dpi = 72f;
        if (ladoMayorPts > 0 && ladoMayorPts * dpi / 72f > MAX_LADO_RENDER_PDF) {
            dpi = MAX_LADO_RENDER_PDF * 72f / ladoMayorPts;
        }
        return new PDFRenderer(pdf).renderImageWithDPI(0, Math.max(dpi, 1f));
    }

    /**
     * Guarda la portada desde bytes en la carpeta covers/ del usuario,
     * optimizándola con ImageLoader.
     */
    private static void guardarPortadaDesdeBytes(byte[] bytes, Libro libro,
            String rutaUsuario) {
        try {
            File coversDir = new File(rutaUsuario, "covers");
            if (!coversDir.exists()) {
                coversDir.mkdirs();
            }
            File archivoDestino = new File(coversDir, com.bibliohouse.utils.RutasSeguras.idSeguro(libro.getId()) + ".jpg");

            try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes)) {
                boolean ok = ImageLoader.redimensionarYComprimirPortada(bais, archivoDestino);
                if (ok && archivoDestino.exists() && archivoDestino.length() > 200) {
                    libro.setPortadaURL(archivoDestino.getAbsolutePath());
                    return;
                }
            }

            // Fallback solo para WebP verificado por cabecera (ImageIO no lo
            // decodifica); cualquier otro contenido no se guarda tal cual.
            String ext = com.bibliohouse.utils.RutasSeguras.tipoImagen(bytes);
            if (!".webp".equals(ext)) {
                return;
            }
            File archivoPortada = new File(coversDir, com.bibliohouse.utils.RutasSeguras.idSeguro(libro.getId()) + ext);
            Files.write(archivoPortada.toPath(), bytes);
            libro.setPortadaURL(archivoPortada.getAbsolutePath());

        } catch (IOException e) {
            LOGGER.log(Level.FINE, "Error guardando portada", e);
        }
    }

    /**
     * Obtiene el nombre del archivo sin extensión.
     */
    private static String nombreSinExtension(String nombreArchivo) {
        int punto = nombreArchivo.lastIndexOf('.');
        if (punto > 0) {
            return nombreArchivo.substring(0, punto);
        }
        return nombreArchivo;
    }
}
