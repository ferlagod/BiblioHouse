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

import com.bibliohouse.logic.LanguageManager;
import java.io.FileNotFoundException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.file.AccessDeniedException;
import java.nio.file.NoSuchFileException;
import javafx.scene.control.Alert;
import javafx.scene.control.TextArea;

/**
 * Traduce excepciones técnicas a mensajes que el usuario entiende. El detalle
 * técnico queda en el registro y, si se quiere, en la sección desplegable de la
 * alerta.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public final class MensajesError {

    private MensajesError() {
    }

    /**
     * Mensaje comprensible para el error, buscando la causa en toda la cadena
     * de excepciones.
     *
     * @param error Error producido (puede ser {@code null}).
     * @return Frase traducida que explica qué ha pasado.
     */
    public static String amigable(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String clave = clave(t);
            if (clave != null) {
                return LanguageManager.getString(clave, porDefecto(clave));
            }
        }
        return LanguageManager.getString("error.friendly.unexpected", porDefecto("error.friendly.unexpected"));
    }

    /**
     * Añade a la alerta una sección desplegable con el detalle técnico.
     *
     * @param alerta Alerta a completar.
     * @param error Error producido (si es {@code null} no se añade nada).
     */
    public static void anadirDetalles(Alert alerta, Throwable error) {
        if (alerta == null || error == null) {
            return;
        }
        StringWriter sw = new StringWriter();
        error.printStackTrace(new PrintWriter(sw));
        TextArea area = new TextArea(sw.toString());
        area.setEditable(false);
        area.setWrapText(false);
        area.setPrefRowCount(10);
        area.setAccessibleText(LanguageManager.getString("error.friendly.details", "Detalles técnicos"));
        alerta.getDialogPane().setExpandableContent(area);
    }

    static String clave(Throwable t) {
        if (t instanceof UnknownHostException || t instanceof ConnectException || t instanceof NoRouteToHostException) {
            return "error.friendly.no_connection";
        }
        if (t instanceof SocketTimeoutException || t instanceof HttpTimeoutException
                || t.getClass().getSimpleName().endsWith("TimeoutException")) {
            return "error.friendly.timeout";
        }
        if (t instanceof javax.net.ssl.SSLException) {
            return "error.friendly.ssl";
        }
        if (t instanceof com.github.sardine.impl.SardineException se) {
            int codigo = se.getStatusCode();
            if (codigo == 401 || codigo == 403) {
                return "error.friendly.auth";
            }
            if (codigo == 404) {
                return "error.friendly.not_found_remote";
            }
            if (codigo == 507) {
                return "error.friendly.server_full";
            }
            if (codigo >= 500) {
                return "error.friendly.server";
            }
        }
        if (t instanceof AccessDeniedException) {
            return "error.friendly.permission";
        }
        if (t instanceof NoSuchFileException || t instanceof FileNotFoundException) {
            return "error.friendly.file_not_found";
        }
        String msg = t.getMessage();
        if (msg != null) {
            String m = msg.toLowerCase(java.util.Locale.ROOT);
            if (m.contains("no space left") || m.contains("disk full") || m.contains("espacio en disco")) {
                return "error.friendly.disk_full";
            }
            if (m.contains("permission denied") || m.contains("access is denied") || m.contains("operation not permitted")) {
                return "error.friendly.permission";
            }
        }
        return null;
    }

    private static String porDefecto(String clave) {
        return switch (clave) {
            case "error.friendly.no_connection" -> "No se pudo conectar con el servidor. Comprueba tu conexión a internet y la dirección.";
            case "error.friendly.timeout" -> "El servidor tardó demasiado en responder. Inténtalo de nuevo más tarde.";
            case "error.friendly.ssl" -> "No se pudo establecer una conexión segura: el certificado del servidor no es válido.";
            case "error.friendly.auth" -> "El servidor rechazó el usuario o la contraseña.";
            case "error.friendly.not_found_remote" -> "No se encontró la carpeta en el servidor. Revisa la dirección.";
            case "error.friendly.server_full" -> "El servidor no tiene espacio suficiente.";
            case "error.friendly.server" -> "El servidor ha tenido un problema. Inténtalo de nuevo más tarde.";
            case "error.friendly.permission" -> "No hay permiso para leer o escribir en esa carpeta o archivo.";
            case "error.friendly.file_not_found" -> "No se encontró el archivo.";
            case "error.friendly.disk_full" -> "No queda espacio libre en el disco.";
            default -> "Ha ocurrido un error inesperado. Consulta el registro para más detalles.";
        };
    }
}
