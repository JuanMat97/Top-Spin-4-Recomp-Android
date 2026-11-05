package com.topspin4.recomp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Lector STFS de solo lectura: tablas intercaladas, cadenas y directorios. */
final class TitleUpdate1 {
    static final String ARCHIVO = "TU_1A5822P_000000C000000.0000000000083";
    static final long MAX_BYTES = 512L * 1024 * 1024;
    private static final int BLOQUE = 0x1000;
    private static final int[] NIVELES = {0xAA, 0x70E4, 0x4AF768};
    static final String[][] PARCHES = {
        {"default.xexp", "1BA6119F45561CA5B916E3D13DF81B6318B3A9AC89E8FD3DC8BF292D30BD3FC7"},
        {"Loader_DLL.xexp", "9666DF4D181DB804EB9B59994274A7075475BB5C433E7CB12D116B5FD310F657"},
        {"Swing_DLL.xexp", "D5837EF967415ECD77547F3434CF8973F025BE8CB45E398FF7EECFD68A0726ED"}
    };

    private TitleUpdate1() {}

    static void validar(File carpeta) throws IOException {
        for (String[] parche : PARCHES) {
            File archivo = new File(carpeta, parche[0]);
            if (!archivo.isFile()) throw new IOException("Falta " + parche[0] + ". Elegí la TU1 " + ARCHIVO + ".");
            String obtenido = sha256(archivo);
            if (!parche[1].equals(obtenido)) {
                throw new IOException("TU1 incompatible: SHA-256 incorrecto de " + parche[0]
                        + ".\nEsperado: " + parche[1] + "\nEncontrado: " + obtenido
                        + "\nElegí " + ARCHIVO + ".");
            }
        }
    }

    static String sha256(File archivo) throws IOException {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(archivo.toPath())) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) hash.update(buffer, 0, n);
            }
            StringBuilder resultado = new StringBuilder(64);
            for (byte b : hash.digest()) resultado.append(String.format(Locale.ROOT, "%02X", b & 255));
            return resultado.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 no disponible", e);
        }
    }

    static void extraer(File paquete, File destino) throws IOException {
        Archivos.crearCarpeta(destino);
        try (RandomAccessFile data = new RandomAccessFile(paquete, "r")) {
            if (data.length() < 0x381 || data.length() > MAX_BYTES) throw new IOException("Paquete STFS truncado o demasiado grande.");
            byte[] cabecera = new byte[0x381];
            data.readFully(cabecera);
            String firma = new String(cabecera, 0, 4, StandardCharsets.US_ASCII);
            if (!firma.equals("CON ") && !firma.equals("LIVE") && !firma.equals("PIRS")) {
                throw new IOException("El archivo no es un paquete STFS (CON/LIVE/PIRS).");
            }
            if ((cabecera[0x37B] & 1) == 0) throw new IOException("STFS modificable no soportado: elegí la TU1 original de solo lectura.");
            long tamCabecera = numero(cabecera, 0x340, 4, false);
            long base = (tamCabecera + 0xFFF) & ~0xFFFL;
            if (tamCabecera < 0x380 || base >= data.length()) throw new IOException("Cabecera STFS inválida.");
            int cantidad = (int) numero(cabecera, 0x37C, 2, true);
            int inicio = (int) numero(cabecera, 0x37E, 3, true);
            if (cantidad == 0 || cantidad > 1024) throw new IOException("La tabla de archivos STFS está vacía o supera el límite de 65536 entradas.");
            Map<Integer, Entrada> entradas = new HashMap<>();
            int indice = 0;
            for (int bloque : cadena(data, base, inicio, cantidad, false)) {
                byte[] tabla = new byte[BLOQUE];
                data.seek(offset(data, base, bloque));
                data.readFully(tabla);
                for (int o = 0; o < BLOQUE; o += 0x40, indice++) {
                    int longitud = tabla[o + 0x28] & 0x3F;
                    if (longitud == 0) continue;
                    if (longitud > 0x28) throw new IOException("Nombre STFS inválido.");
                    String nombre = new String(tabla, o, longitud, StandardCharsets.US_ASCII);
                    if (nombre.equals(".") || nombre.equals("..") || !nombre.matches("[A-Za-z0-9_. ()-]+")) {
                        throw new IOException("Ruta STFS insegura: " + nombre);
                    }
                    entradas.put(indice, new Entrada(nombre, (tabla[o + 0x28] & 0x80) != 0,
                            (tabla[o + 0x28] & 0x40) != 0,
                            (int) numero(tabla, o + 0x29, 3, true),
                            (int) numero(tabla, o + 0x2F, 3, true),
                            (short) numero(tabla, o + 0x32, 2, false),
                            numero(tabla, o + 0x34, 4, false)));
                }
            }
            Set<String> rutas = new HashSet<>();
            long total = 0;
            for (Map.Entry<Integer, Entrada> par : entradas.entrySet()) {
                Entrada entrada = par.getValue();
                File archivo = new File(destino, ruta(entradas, par.getKey()));
                String relativa = archivo.getCanonicalPath();
                if (!relativa.startsWith(destino.getCanonicalPath() + File.separator)
                        || !rutas.add(relativa.toLowerCase(Locale.ROOT))) throw new IOException("Ruta STFS repetida o fuera de destino.");
                if (entrada.directorio) {
                    Archivos.crearCarpeta(archivo);
                    continue;
                }
                total += entrada.tamano;
                if (total > MAX_BYTES || entrada.tamano > (long) entrada.bloques * BLOQUE
                        || entrada.bloques != (entrada.tamano + BLOQUE - 1) / BLOQUE) {
                    throw new IOException("Tamaño STFS inválido en " + entrada.nombre);
                }
                Archivos.crearCarpeta(archivo.getParentFile());
                try (FileOutputStream out = new FileOutputStream(archivo)) {
                    long pendiente = entrada.tamano;
                    byte[] buffer = new byte[BLOQUE];
                    for (int bloque : cadena(data, base, entrada.inicio, entrada.bloques, entrada.consecutivo)) {
                        int n = (int) Math.min(BLOQUE, pendiente);
                        data.seek(offset(data, base, bloque));
                        data.readFully(buffer, 0, n);
                        out.write(buffer, 0, n);
                        pendiente -= n;
                    }
                }
            }
        }
    }

    private static long numero(byte[] data, int offset, int n, boolean little) {
        long resultado = 0;
        for (int i = 0; i < n; i++) resultado = (resultado << 8) | (data[offset + (little ? n - 1 - i : i)] & 255L);
        return resultado;
    }

    private static long offset(RandomAccessFile data, long base, int indice) throws IOException {
        if (indice < 0 || indice >= NIVELES[2]) throw new IOException("Índice STFS fuera de rango.");
        long bloque = indice;
        for (int nivel = 0; nivel < NIVELES.length; nivel++) {
            if (nivel > 0 && indice < NIVELES[nivel - 1]) break;
            bloque += indice / NIVELES[nivel] + 1;
        }
        long posicion = base + bloque * BLOQUE;
        if (posicion < base || posicion + BLOQUE > data.length()) throw new IOException("Bloque STFS truncado.");
        return posicion;
    }

    private static List<Integer> cadena(RandomAccessFile data, long base, int inicio, int cantidad, boolean consecutiva) throws IOException {
        if (cantidad < 0 || cantidad > data.length() / BLOQUE) throw new IOException("Cadena STFS demasiado larga.");
        List<Integer> bloques = new ArrayList<>();
        Set<Integer> vistos = new HashSet<>();
        int indice = inicio;
        for (int i = 0; i < cantidad; i++) {
            offset(data, base, indice);
            if (!vistos.add(indice)) throw new IOException("Ciclo en la cadena STFS.");
            bloques.add(indice);
            if (i + 1 == cantidad) break;
            if (consecutiva) {
                indice++;
            } else {
                long tabla = offset(data, base, indice - indice % 0xAA) - BLOQUE;
                data.seek(tabla + (indice % 0xAA) * 0x18L + 0x15);
                indice = (data.readUnsignedByte() << 16) | (data.readUnsignedByte() << 8) | data.readUnsignedByte();
            }
        }
        return bloques;
    }

    private static String ruta(Map<Integer, Entrada> entradas, int indice) throws IOException {
        Set<Integer> vistos = new HashSet<>();
        String resultado = "";
        boolean primero = true;
        while (indice != -1) {
            Entrada entrada = entradas.get(indice);
            if (entrada == null || !vistos.add(indice) || (!primero && !entrada.directorio)) {
                throw new IOException("Directorio padre STFS inválido.");
            }
            resultado = entrada.nombre + (resultado.isEmpty() ? "" : "/" + resultado);
            indice = entrada.padre;
            primero = false;
        }
        return resultado;
    }

    private static final class Entrada {
        final String nombre;
        final boolean directorio, consecutivo;
        final int bloques, inicio, padre;
        final long tamano;

        Entrada(String nombre, boolean directorio, boolean consecutivo, int bloques, int inicio, int padre, long tamano) {
            this.nombre = nombre;
            this.directorio = directorio;
            this.consecutivo = consecutivo;
            this.bloques = bloques;
            this.inicio = inicio;
            this.padre = padre;
            this.tamano = tamano;
        }
    }
}
