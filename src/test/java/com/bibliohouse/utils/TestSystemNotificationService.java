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

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Las notificaciones nativas no deben interpolar texto en comandos.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
@Tag("security")
class TestSystemNotificationService {

    @Test
    void testParametrosConComillasYBarraFinalNoInyectanCodigo() {
        String titulo = "Título\\";
        String mensaje = "\" & do shell script \"id\" & \"";
        List<String> mac = SystemNotificationService.comandoMac(titulo, mensaje);
        assertTrue(mac.contains("on run argv"));
        assertEquals(titulo, mac.get(mac.size() - 2), "El título se pasa como argumento intacto");
        assertEquals(mensaje, mac.get(mac.size() - 1), "El mensaje se pasa como argumento intacto");
        mac.subList(0, mac.size() - 2).forEach(parte -> assertFalse(parte.contains("do shell script")));

        List<String> linux = SystemNotificationService.comandoLinux("-u critical", "x");
        assertEquals(List.of("notify-send", "--", "-u critical", "x"), linux);
    }
}
