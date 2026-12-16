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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * Lectura tolerante de las respuestas JSON de las APIs de búsqueda sobre Gson
 * (sustituye a la librería org.json, redundante con Gson). Los métodos
 * {@code opt*} nunca lanzan excepción: devuelven el valor por defecto si la
 * clave no existe o tiene otro tipo.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
final class JsonLigero {

    private JsonLigero() {
    }

    /**
     * Objeto JSON.
     */
    static final class Obj {

        private final JsonObject json;

        private Obj(JsonObject json) {
            this.json = json;
        }

        /**
         * Analiza un texto que debe contener un objeto JSON.
         *
         * @param texto Texto JSON.
         * @return Objeto.
         * @throws JsonParseException Si no es un objeto JSON válido.
         */
        static Obj parse(String texto) {
            JsonElement e = JsonParser.parseString(texto == null ? "" : texto);
            if (!e.isJsonObject()) {
                throw new JsonParseException("Se esperaba un objeto JSON");
            }
            return new Obj(e.getAsJsonObject());
        }

        boolean has(String clave) {
            return json.has(clave) && !json.get(clave).isJsonNull();
        }

        String optString(String clave) {
            return optString(clave, "");
        }

        String optString(String clave, String porDefecto) {
            JsonElement e = json.get(clave);
            return e != null && e.isJsonPrimitive() ? e.getAsString() : porDefecto;
        }

        int optInt(String clave) {
            return optInt(clave, 0);
        }

        int optInt(String clave, int porDefecto) {
            JsonElement e = json.get(clave);
            if (e != null && e.isJsonPrimitive()) {
                try {
                    return e.getAsNumber().intValue();
                } catch (NumberFormatException | UnsupportedOperationException ex) {
                    return porDefecto;
                }
            }
            return porDefecto;
        }

        Arr optJSONArray(String clave) {
            JsonElement e = json.get(clave);
            return e != null && e.isJsonArray() ? new Arr(e.getAsJsonArray()) : null;
        }

        Arr getJSONArray(String clave) {
            Arr a = optJSONArray(clave);
            if (a == null) {
                throw new JsonParseException("La clave '" + clave + "' no es un array");
            }
            return a;
        }

        Obj getJSONObject(String clave) {
            JsonElement e = json.get(clave);
            if (e == null || !e.isJsonObject()) {
                throw new JsonParseException("La clave '" + clave + "' no es un objeto");
            }
            return new Obj(e.getAsJsonObject());
        }
    }

    /**
     * Array JSON.
     */
    static final class Arr {

        private final JsonArray json;

        private Arr(JsonArray json) {
            this.json = json;
        }

        int length() {
            return json.size();
        }

        String optString(int i) {
            if (i < 0 || i >= json.size()) {
                return "";
            }
            JsonElement e = json.get(i);
            return e.isJsonPrimitive() ? e.getAsString() : "";
        }

        String getString(int i) {
            JsonElement e = json.get(i);
            if (!e.isJsonPrimitive()) {
                throw new JsonParseException("El elemento " + i + " no es un texto");
            }
            return e.getAsString();
        }

        Obj getJSONObject(int i) {
            JsonElement e = json.get(i);
            if (!e.isJsonObject()) {
                throw new JsonParseException("El elemento " + i + " no es un objeto");
            }
            return new Obj(e.getAsJsonObject());
        }
    }
}
