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
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import javax.crypto.BadPaddingException;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.NoSuchPaddingException;

/**
 * Utilidad criptográfica moderna para encriptar y desencriptar cadenas de texto
 * sensibles (como credenciales de NextCloud) usando AES-256-GCM con
 * autenticación de integridad (AEAD), vector de inicialización (IV)
 * criptográfico aleatorio por cada operación y clave maestra persistida en el
 * perfil del usuario.
 *
 * Mantiene compatibilidad transparente hacia atrás con datos cifrados en
 * versiones previas mediante el modo legado AES-ECB.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class SeguridadUtil {

    private static final String ALGORITMO_GCM = "AES/GCM/NoPadding";
    private static final String ALGORITMO_LEGACY = "AES";
    private static final String KEY_ALGORITHM = "AES";
    private static final int GCM_IV_LENGTH = 12; // 96 bits recomendado por NIST SP 800-38D
    private static final int GCM_TAG_LENGTH = 128; // 128 bits de tag de autenticación
    private static final String PREFIX_V2 = "v2:";
    private static final String PREF_KEY_MASTER = "vault_master_key";

    private static final Logger LOGGER = Logger.getLogger(SeguridadUtil.class.getName());
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static SecretKeySpec masterKey;

    /**
     * Archivo donde se guarda la clave maestra. Se mantiene fuera de
     * {@link Preferences} para que la clave no conviva con las credenciales
     * cifradas en el mismo almacén (plist de macOS, registro de Windows o
     * prefs.xml de Linux): una copia del almacén de preferencias ya no basta
     * para descifrarlas. En sistemas POSIX se crea con permisos 0600.
     */
    private static File archivoClave() {
        String dir = System.getProperty("bibliohouse.vault.dir",
                System.getProperty("user.home") + File.separator + "BiblioHouse");
        return new File(dir, ".vault.key");
    }

    /**
     * Obtiene o genera la clave maestra de 256 bits. Se lee de un archivo
     * propio con permisos restringidos; si existía en el almacén de
     * preferencias (versiones anteriores) se migra a ese archivo y se elimina
     * de las preferencias.
     *
     * @return Clave de 256 bits para AES.
     */
    private static synchronized SecretKeySpec getMasterKey() {
        if (masterKey != null) {
            return masterKey;
        }

        File archivo = archivoClave();
        byte[] keyBytes = leerClaveArchivo(archivo);

        // Con bibliohouse.vault.dir (usado por los tests) el almacén queda
        // aislado y no se toca la clave real guardada en Preferences.
        boolean aislado = System.getProperty("bibliohouse.vault.dir") != null;
        Preferences prefs = Preferences.userNodeForPackage(SeguridadUtil.class);
        if (keyBytes == null && !aislado) {
            // Migración desde versiones que guardaban la clave en Preferences
            String storedKey = prefs.get(PREF_KEY_MASTER, null);
            if (storedKey != null && !storedKey.trim().isEmpty()) {
                try {
                    byte[] antigua = Base64.getDecoder().decode(storedKey.trim());
                    if (antigua.length == 32) {
                        keyBytes = antigua;
                    }
                } catch (IllegalArgumentException ignored) {
                    // Clave almacenada corrupta: se genera una nueva
                }
            }
        }

        boolean nueva = false;
        if (keyBytes == null) {
            // Aunque no se pueda persistir, se usa la aleatoria en memoria: es
            // preferible volver a pedir la contraseña en el próximo arranque a
            // cifrar con una clave derivada de datos públicos (adivinable).
            keyBytes = new byte[32];
            SECURE_RANDOM.nextBytes(keyBytes);
            nueva = true;
        }

        if (!archivo.isFile() && aislado) {
            escribirClaveArchivo(archivo, keyBytes);
        } else if (!archivo.isFile()) {
            if (escribirClaveArchivo(archivo, keyBytes)) {
                prefs.remove(PREF_KEY_MASTER);
            } else if (nueva) {
                // Último recurso: sin archivo, se conserva en Preferences para
                // no perder las credenciales en cada arranque.
                prefs.put(PREF_KEY_MASTER, Base64.getEncoder().encodeToString(keyBytes));
            }
            try {
                prefs.flush();
            } catch (BackingStoreException e) {
                LOGGER.log(Level.WARNING, "No se pudieron actualizar las preferencias de seguridad.", e);
            }
        }

        masterKey = new SecretKeySpec(keyBytes, KEY_ALGORITHM);
        return masterKey;
    }

    private static byte[] leerClaveArchivo(File archivo) {
        if (!archivo.isFile() || archivo.length() > 1024) {
            return null;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(
                    Files.readString(archivo.toPath(), StandardCharsets.US_ASCII).trim());
            return bytes.length == 32 ? bytes : null;
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.log(Level.WARNING, "Clave maestra ilegible; se generará una nueva.", e);
            return null;
        }
    }

    private static boolean escribirClaveArchivo(File archivo, byte[] keyBytes) {
        try {
            File dir = archivo.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                return false;
            }
            Path ruta = archivo.toPath();
            boolean posix = FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
            if (posix) {
                Files.createFile(ruta, PosixFilePermissions.asFileAttribute(
                        PosixFilePermissions.fromString("rw-------")));
            } else {
                Files.createFile(ruta);
            }
            Files.writeString(ruta, Base64.getEncoder().encodeToString(keyBytes), StandardCharsets.US_ASCII);
            if (!posix) {
                archivo.setReadable(false, false);
                archivo.setReadable(true, true);
                archivo.setWritable(false, false);
                archivo.setWritable(true, true);
            }
            return true;
        } catch (IOException | UnsupportedOperationException e) {
            LOGGER.log(Level.WARNING, "No se pudo guardar la clave maestra en " + archivo, e);
            return false;
        }
    }

    /**
     * Clave derivada que usaban versiones anteriores cuando no se podía
     * acceder a Preferences. Solo se usa para poder descifrar datos antiguos.
     */
    private static SecretKeySpec getFallbackKey() {
        try {
            String seed = System.getProperty("user.home", "") + "BiblioHouseSecureSalt2026";
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha.digest(seed.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, KEY_ALGORITHM);
        } catch (NoSuchAlgorithmException ex) {
            throw new RuntimeException("Error inicializando clave de seguridad", ex);
        }
    }

    /**
     * Genera la clave de 128 bits derivada de propiedades del sistema para
     * permitir descifrar contraseñas previamente almacenadas con el formato
     * legado.
     *
     * @return Clave secreta para AES legado.
     * @throws Exception Si falla la generación del hash SHA-256.
     */
    private static SecretKeySpec generarClaveLegada() throws Exception {
        String infoHardware = System.getProperty("os.name")
                + System.getProperty("os.arch")
                + System.getProperty("user.name");

        byte[] claveBytes = infoHardware.getBytes(StandardCharsets.UTF_8);
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        claveBytes = sha.digest(claveBytes);
        claveBytes = Arrays.copyOf(claveBytes, 16);

        return new SecretKeySpec(claveBytes, ALGORITMO_LEGACY);
    }

    /**
     * Encripta una cadena de texto usando AES-256-GCM con un vector de
     * inicialización (IV) criptográficamente aleatorio generado para cada
     * cifrado.
     *
     * @param texto Texto a encriptar.
     * @return Texto encriptado con prefijo "v2:" y contenido Base64, o el texto
     * original si ocurre un error.
     */
    public static String encriptar(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            SECURE_RANDOM.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITMO_GCM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, getMasterKey(), spec);

            byte[] cipherBytes = cipher.doFinal(texto.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherBytes.length);
            buffer.put(iv);
            buffer.put(cipherBytes);

            return PREFIX_V2 + Base64.getEncoder().encodeToString(buffer.array());
        } catch (InvalidAlgorithmParameterException | InvalidKeyException | NoSuchAlgorithmException | BadPaddingException | IllegalBlockSizeException | NoSuchPaddingException e) {
            // Nunca devolver el texto en claro: el llamante lo guardaría tal cual
            LOGGER.log(Level.SEVERE, "No se pudo cifrar el dato sensible; no se guardará.", e);
            return "";
        }
    }

    /**
     * Desencripta una cadena de texto. Detecta automáticamente si el contenido
     * fue cifrado con el formato moderno AES-256-GCM (prefijo "v2:") o con el
     * formato legado AES-ECB, proporcionando compatibilidad hacia atrás
     * completa y transparente.
     *
     * @param textoEncriptado Texto encriptado en Base64.
     * @return Texto desencriptado; cadena vacía si un valor AES-256-GCM no
     * supera la autenticación (manipulado o con otra clave).
     */
    public static String desencriptar(String textoEncriptado) {
        if (textoEncriptado == null || textoEncriptado.isEmpty()) {
            return "";
        }

        if (textoEncriptado.startsWith(PREFIX_V2)) {
            // Formato moderno AES-256-GCM
            try {
                String payload = textoEncriptado.substring(PREFIX_V2.length());
                byte[] decoded = Base64.getDecoder().decode(payload);

                if (decoded.length < GCM_IV_LENGTH) {
                    return "";
                }

                byte[] iv = Arrays.copyOfRange(decoded, 0, GCM_IV_LENGTH);
                byte[] cipherBytes = Arrays.copyOfRange(decoded, GCM_IV_LENGTH, decoded.length);

                try {
                    return descifrarGcm(getMasterKey(), iv, cipherBytes);
                } catch (BadPaddingException primeraClave) {
                    // Compatibilidad: datos cifrados en versiones anteriores con la clave derivada
                    return descifrarGcm(getFallbackKey(), iv, cipherBytes);
                }
            } catch (IllegalArgumentException | InvalidAlgorithmParameterException | InvalidKeyException | NoSuchAlgorithmException | BadPaddingException | IllegalBlockSizeException | NoSuchPaddingException e) {
                // Falla en cerrado: un dato manipulado o cifrado con otra clave
                // nunca se devuelve tal cual (se usaría como contraseña).
                LOGGER.log(Level.WARNING, "No se pudo descifrar un dato sensible (manipulado o clave distinta).");
                return "";
            }
        } else {
            // Formato legado AES-ECB para retrocompatibilidad
            try {
                Cipher cipher = Cipher.getInstance(ALGORITMO_LEGACY);
                cipher.init(Cipher.DECRYPT_MODE, generarClaveLegada());
                byte[] original = cipher.doFinal(Base64.getDecoder().decode(textoEncriptado));
                return new String(original, StandardCharsets.UTF_8);
            } catch (Exception e) {
                return textoEncriptado; // Fallback: devuelve el texto original
            }
        }
    }

    /**
     * Indica si un valor cifrado usa un formato antiguo (AES-ECB legado o GCM
     * con la clave derivada predecible) y conviene volver a cifrarlo.
     *
     * @param textoEncriptado Valor almacenado.
     * @return true si debe re-cifrarse con la clave maestra actual.
     */
    public static boolean necesitaRecifrado(String textoEncriptado) {
        if (textoEncriptado == null || textoEncriptado.isEmpty()) {
            return false;
        }
        if (!textoEncriptado.startsWith(PREFIX_V2)) {
            return true;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(textoEncriptado.substring(PREFIX_V2.length()));
            if (decoded.length < GCM_IV_LENGTH) {
                return false;
            }
            descifrarGcm(getMasterKey(), Arrays.copyOfRange(decoded, 0, GCM_IV_LENGTH),
                    Arrays.copyOfRange(decoded, GCM_IV_LENGTH, decoded.length));
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Lee y descifra un secreto guardado en un nodo de preferencias. Si estaba
     * en un formato antiguo, lo vuelve a cifrar con AES-256-GCM y la clave
     * maestra actual.
     *
     * @param prefs Nodo de preferencias.
     * @param clave Nombre de la preferencia.
     * @return Secreto en claro, o cadena vacía si no existe o no se pudo
     * descifrar.
     */
    public static String leerSecreto(Preferences prefs, String clave) {
        String guardado = prefs.get(clave, "");
        String claro = desencriptar(guardado);
        if (!claro.isEmpty() && necesitaRecifrado(guardado)) {
            String recifrado = encriptar(claro);
            if (!recifrado.isEmpty()) {
                prefs.put(clave, recifrado);
                LOGGER.log(Level.INFO, "Credencial migrada al formato de cifrado actual.");
            }
        }
        return claro;
    }

    private static String descifrarGcm(SecretKeySpec clave, byte[] iv, byte[] cipherBytes)
            throws NoSuchAlgorithmException, NoSuchPaddingException, InvalidKeyException,
            InvalidAlgorithmParameterException, IllegalBlockSizeException, BadPaddingException {
        Cipher cipher = Cipher.getInstance(ALGORITMO_GCM);
        cipher.init(Cipher.DECRYPT_MODE, clave, new GCMParameterSpec(GCM_TAG_LENGTH, iv));
        return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
    }

    /**
     * Cifra una cadena usando el algoritmo legado AES-ECB derivado del
     * hardware/usuario. Método auxiliar de paquete destinado a pruebas
     * unitarias de retrocompatibilidad.
     *
     * @param texto Cadena en texto plano a cifrar.
     * @return Texto cifrado codificado en Base64.
     * @throws Exception Si ocurre un fallo durante la inicialización del
     * cifrado.
     */
    static String encriptarLegado(String texto) throws Exception {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        Cipher cipher = Cipher.getInstance(ALGORITMO_LEGACY);
        cipher.init(Cipher.ENCRYPT_MODE, generarClaveLegada());
        byte[] encriptado = cipher.doFinal(texto.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(encriptado);
    }
}
