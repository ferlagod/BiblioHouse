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
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.application.Platform;

/**
 * Clase para comprobar actualizaciones de la aplicación BiblioHouse. Consulta
 * la API de GitHub para verificar si existe una versión más reciente que la
 * actual y notifica el resultado mediante un callback.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class UpdateChecker {

    // API de GitHub para tu repositorio
    private static final String API_URL = "https://api.github.com/repos/ferlagod/BiblioHouse/releases/latest";
    // Versión actual de la aplicación, leída del pom.xml (version.properties filtrado por Maven)
    private static final String VERSION_ACTUAL = cargarVersionActual();

    /**
     * Devuelve la versión empaquetada en {@code version.properties}.
     *
     * @return Versión de la aplicación (p. ej. "2.3.0").
     */
    public static String getVersionActual() {
        return VERSION_ACTUAL;
    }

    private static String cargarVersionActual() {
        try (java.io.InputStream in = UpdateChecker.class.getResourceAsStream("version.properties")) {
            if (in != null) {
                java.util.Properties p = new java.util.Properties();
                p.load(in);
                String v = p.getProperty("app.version", "").trim();
                if (v.matches("[0-9.]+")) {
                    return v;
                }
            }
        } catch (IOException ignored) {
            // Se usa el valor por defecto
        }
        return "0";
    }

    /**
     * Comprueba si hay una versión más reciente de la aplicación.
     *
     * @param alEncontrarNueva Callback que se ejecuta si se encuentra una
     * versión más reciente. Recibe como parámetro la versión más reciente
     * encontrada.
     */
    public static void comprobarActualizaciones(java.util.function.Consumer<String> alEncontrarNueva) {
        if ("0".equals(VERSION_ACTUAL)) {
            return; // Versión desconocida (recurso no empaquetado): no avisar en falso
        }
        Thread hilo = new Thread(() -> {
            try {
                HttpClient client = HttpClient.newBuilder()
                        .connectTimeout(java.time.Duration.ofSeconds(5))
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build();

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(API_URL))
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "BiblioHouse-App")
                        .timeout(java.time.Duration.ofSeconds(10))
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpSeguro.textoAcotado(512 * 1024));

                if (response.statusCode() == 200) {
                    // Forgejo también devuelve "tag_name": "1.6" o "v1.6"
                    Matcher matcher = Pattern.compile("\"tag_name\"\\s*:\\s*\"v?([0-9.]+)\"").matcher(response.body());

                    if (matcher.find()) {
                        String versionMasReciente = matcher.group(1);

                        if (esVersionMasReciente(VERSION_ACTUAL, versionMasReciente)) {
                            Platform.runLater(() -> alEncontrarNueva.accept(versionMasReciente));
                        }
                    }
                }
            } catch (IOException | InterruptedException e) {
                // Si falla la conexión, ignorar silenciosamente
            }
        });
        hilo.setDaemon(true);
        hilo.start();
    }

    /**
     * Compara dos versiones para determinar si la versión en línea es más
     * reciente.
     *
     * @param actual Versión actual de la aplicación.
     * @param online Versión obtenida de la API.
     * @return true si la versión en línea es más reciente, false en caso
     * contrario.
     */
    private static boolean esVersionMasReciente(String actual, String online) {
        try {
            String[] actualParts = actual.split("\\.");
            String[] onlineParts = online.split("\\.");
            int length = Math.max(actualParts.length, onlineParts.length);

            for (int i = 0; i < length; i++) {
                int actualPart = i < actualParts.length ? Integer.parseInt(actualParts[i]) : 0;
                int onlinePart = i < onlineParts.length ? Integer.parseInt(onlineParts[i]) : 0;

                if (actualPart < onlinePart) {
                    return true;
                }
                if (actualPart > onlinePart) {
                    return false;
                }
            }
            return false;
        } catch (NumberFormatException e) {
            // Tag malformado en la API (ej. "1.7-beta"), ignorar
            return false;
        }
    }
}
