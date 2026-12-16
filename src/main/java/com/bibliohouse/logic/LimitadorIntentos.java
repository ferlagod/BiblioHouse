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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Retardo exponencial tras varios intentos de inicio de sesión fallidos para
 * un mismo usuario: a partir del quinto fallo hay que esperar 2, 4, 8...
 * segundos (máximo 5 minutos) antes de volver a intentarlo.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class LimitadorIntentos {

    static final int INTENTOS_LIBRES = 5;
    static final long ESPERA_MAXIMA_MS = 5 * 60 * 1000L;

    private static final class Estado {

        int fallos;
        long bloqueadoHasta;
    }

    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    /**
     * Milisegundos que faltan para poder volver a intentarlo.
     *
     * @param usuario Usuario.
     * @param ahora Instante actual (ms).
     * @return 0 si se puede intentar ya.
     */
    public long esperaRestante(String usuario, long ahora) {
        Estado e = estados.get(clave(usuario));
        return e == null ? 0 : Math.max(0, e.bloqueadoHasta - ahora);
    }

    /**
     * Registra un intento fallido.
     *
     * @param usuario Usuario.
     * @param ahora Instante actual (ms).
     */
    public void registrarFallo(String usuario, long ahora) {
        Estado e = estados.computeIfAbsent(clave(usuario), k -> new Estado());
        synchronized (e) {
            e.fallos++;
            if (e.fallos >= INTENTOS_LIBRES) {
                int exceso = Math.min(e.fallos - INTENTOS_LIBRES + 1, 20);
                long espera = Math.min(ESPERA_MAXIMA_MS, 1000L << exceso);
                e.bloqueadoHasta = ahora + espera;
            }
        }
    }

    /**
     * Olvida los fallos tras un inicio de sesión correcto.
     *
     * @param usuario Usuario.
     */
    public void registrarExito(String usuario) {
        estados.remove(clave(usuario));
    }

    private static String clave(String usuario) {
        return usuario == null ? "" : usuario.toLowerCase(java.util.Locale.ROOT);
    }
}
