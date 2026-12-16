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
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/**
 * Utilidades para peticiones HTTP a servicios externos: respuestas con tamaño
 * máximo, comprobación de que una URL no apunta a la red local (SSRF) y
 * truncado de cuerpos antes de registrarlos en el log.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public final class HttpSeguro {

    /**
     * Tamaño máximo por defecto de una respuesta JSON de las APIs de búsqueda
     * (5 MB).
     */
    public static final int MAX_RESPUESTA_API = 5 * 1024 * 1024;

    private HttpSeguro() {
    }

    /**
     * Manejador de cuerpo que lee la respuesta como texto UTF-8 y la aborta si
     * supera {@code maxBytes}.
     *
     * @param maxBytes Tamaño máximo.
     * @return Manejador de cuerpo.
     */
    public static HttpResponse.BodyHandler<String> textoAcotado(long maxBytes) {
        return info -> new SuscriptorAcotado(maxBytes);
    }

    /**
     * Lee como máximo {@code maxBytes} de un flujo.
     *
     * @param in Flujo.
     * @param maxBytes Tamaño máximo.
     * @return Bytes leídos.
     * @throws IOException Si el flujo supera el tamaño máximo.
     */
    public static byte[] leerAcotado(InputStream in, int maxBytes) throws IOException {
        byte[] bytes = in.readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) {
            throw new IOException("Respuesta demasiado grande (máx. " + maxBytes + " bytes)");
        }
        return bytes;
    }

    /**
     * Recorta un texto para registrarlo en el log sin volcar cuerpos enteros.
     *
     * @param texto Texto.
     * @param max Longitud máxima.
     * @return Texto recortado.
     */
    public static String truncar(String texto, int max) {
        if (texto == null) {
            return "";
        }
        return texto.length() <= max ? texto : texto.substring(0, max) + "…";
    }

    /**
     * Indica si una URL http(s) apunta a un host público: se rechazan
     * loopback, redes privadas, enlace local (incluido 169.254.169.254),
     * CGNAT, multicast y direcciones IPv6 únicas locales.
     *
     * @param uri URL.
     * @return true si todas las direcciones del host son públicas.
     */
    public static boolean esDestinoPublico(URI uri) {
        if (uri == null || uri.getHost() == null) {
            return false;
        }
        String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
        if (!esquema.equals("http") && !esquema.equals("https")) {
            return false;
        }
        try {
            InetAddress[] direcciones = InetAddress.getAllByName(uri.getHost());
            if (direcciones.length == 0) {
                return false;
            }
            for (InetAddress dir : direcciones) {
                if (esDireccionLocal(dir)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    static boolean esDireccionLocal(InetAddress dir) {
        if (dir.isLoopbackAddress() || dir.isAnyLocalAddress() || dir.isLinkLocalAddress()
                || dir.isSiteLocalAddress() || dir.isMulticastAddress()) {
            return true;
        }
        byte[] b = dir.getAddress();
        if (b.length == 4) {
            int primero = b[0] & 0xFF;
            int segundo = b[1] & 0xFF;
            // 100.64.0.0/10 (CGNAT) y 0.0.0.0/8
            return (primero == 100 && segundo >= 64 && segundo <= 127) || primero == 0;
        }
        if (dir instanceof Inet6Address) {
            // fc00::/7 (direcciones únicas locales)
            return (b[0] & 0xFE) == 0xFC;
        }
        return false;
    }

    /**
     * Suscriptor que delega en {@code ofString} pero corta la descarga al
     * superar el tamaño máximo.
     */
    private static final class SuscriptorAcotado implements HttpResponse.BodySubscriber<String> {

        private final HttpResponse.BodySubscriber<String> delegado
                = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
        private final long maxBytes;
        private long leidos;
        private boolean abortado;
        private Flow.Subscription suscripcion;

        SuscriptorAcotado(long maxBytes) {
            this.maxBytes = maxBytes;
        }

        @Override
        public CompletionStage<String> getBody() {
            return delegado.getBody();
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.suscripcion = subscription;
            delegado.onSubscribe(subscription);
        }

        @Override
        public void onNext(List<ByteBuffer> items) {
            if (abortado) {
                return;
            }
            for (ByteBuffer b : items) {
                leidos += b.remaining();
            }
            if (leidos > maxBytes) {
                abortado = true;
                suscripcion.cancel();
                delegado.onError(new IOException("Respuesta demasiado grande (máx. " + maxBytes + " bytes)"));
                return;
            }
            delegado.onNext(items);
        }

        @Override
        public void onError(Throwable throwable) {
            if (!abortado) {
                delegado.onError(throwable);
            }
        }

        @Override
        public void onComplete() {
            if (!abortado) {
                delegado.onComplete();
            }
        }
    }
}
