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

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Abre archivos, carpetas y enlaces con la aplicación predeterminada del
 * sistema. Las llamadas a {@link Desktop} se hacen fuera del hilo de JavaFX:
 * invocarlas desde él puede bloquear la interfaz (especialmente en macOS).
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public final class AbrirExterno {

    private static final Logger LOGGER = Logger.getLogger(AbrirExterno.class.getName());

    /** Margen para que el navegador pase a primer plano. */
    private static final long ESPERA_NAVEGADOR_MS = 2000;

    private AbrirExterno() {
    }

    /**
     * Abre un archivo o carpeta con la aplicación predeterminada.
     *
     * @param archivo Archivo o carpeta.
     * @throws IOException Se mantiene por compatibilidad con los llamantes; los
     * errores reales se producen en segundo plano y se registran en el log.
     */
    public static void abrir(File archivo) throws IOException {
        ejecutar("abrir " + archivo, () -> Desktop.getDesktop().open(archivo));
    }

    /**
     * Abre el archivo digital de un libro con la aplicación predeterminada.
     * Como la ruta procede de los datos de la biblioteca (que pueden venir de
     * un JSON importado o de NextCloud), solo se aceptan extensiones de libro
     * conocidas y rutas locales: nunca ejecutables, scripts ni rutas UNC.
     *
     * @param archivo Archivo digital del libro.
     * @throws IOException Si el tipo de archivo no está permitido.
     */
    public static void abrirArchivoDigital(File archivo) throws IOException {
        if (!RutasSeguras.esArchivoDigitalPermitido(archivo)) {
            LOGGER.log(Level.WARNING, "Bloqueada la apertura de un archivo digital no permitido: {0}",
                    archivo != null ? archivo.getName() : null);
            throw new IOException("Tipo de archivo digital no permitido");
        }
        abrir(archivo);
    }

    /**
     * Abre el cliente de correo con la dirección indicada.
     *
     * @param mailto URI {@code mailto:}.
     * @throws IOException Se mantiene por compatibilidad con los llamantes.
     */
    public static void correo(URI mailto) throws IOException {
        ejecutar("correo " + mailto, () -> Desktop.getDesktop().mail(mailto));
    }

    /**
     * Abre una página en el navegador y, después, una carpeta en el explorador
     * de archivos. La carpeta espera a que aparezca el navegador: si se abren
     * a la vez, este la tapa. Si falla el navegador, la carpeta se abre
     * igualmente.
     *
     * @param pagina Dirección web.
     * @param carpeta Carpeta que se muestra.
     */
    public static void paginaYCarpeta(URI pagina, File carpeta) {
        ejecutar("abrir " + pagina + " y " + carpeta, () -> {
            try {
                Desktop.getDesktop().browse(pagina);
                Thread.sleep(ESPERA_NAVEGADOR_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                Desktop.getDesktop().open(carpeta);
            }
        });
    }

    private interface Accion {

        void run() throws IOException;
    }

    private static void ejecutar(String descripcion, Accion accion) {
        Thread hilo = new Thread(() -> {
            try {
                if (!Desktop.isDesktopSupported()) {
                    LOGGER.log(Level.WARNING, "Desktop no soportado: no se puede {0}", descripcion);
                    return;
                }
                accion.run();
            } catch (IOException | RuntimeException e) {
                LOGGER.log(Level.WARNING, "No se pudo " + descripcion, e);
            }
        }, "abrir-externo");
        hilo.setDaemon(true);
        hilo.start();
    }
}
