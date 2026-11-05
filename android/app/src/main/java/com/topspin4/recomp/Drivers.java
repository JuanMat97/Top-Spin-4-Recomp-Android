package com.topspin4.recomp;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class Drivers {
    final File carpeta;
    final String nombre, libreria;

    private Drivers(File carpeta, String nombre, String libreria) {
        this.carpeta = carpeta;
        this.nombre = nombre;
        this.libreria = libreria;
    }

    static File carpeta(Context ctx) { return new File(ctx.getFilesDir(), "drivers/turnip"); }

    static Drivers actual(Context ctx) throws IOException {
        File carpeta = carpeta(ctx);
        Archivos.recuperar(carpeta);
        return carpeta.isDirectory() ? leer(carpeta) : null;
    }

    static Drivers importar(Context ctx, Uri uri) throws IOException {
        File carpeta = carpeta(ctx);
        Archivos.crearCarpeta(carpeta.getParentFile());
        File nueva = new File(carpeta.getParentFile(), "importando");
        Archivos.borrar(nueva);
        Archivos.crearCarpeta(nueva);
        try {
            InputStream origen = ctx.getContentResolver().openInputStream(uri);
            if (origen == null) throw new IOException("No se pudo abrir el ZIP.");
            try (ZipInputStream zip = new ZipInputStream(origen)) {
                ZipEntry entrada;
                Set<String> rutas = new HashSet<>();
                long total = 0;
                int cantidad = 0;
                while ((entrada = zip.getNextEntry()) != null) {
                    if (++cantidad > 256) throw new IOException("El ZIP contiene demasiados archivos.");
                    File destino = new File(nueva, entrada.getName());
                    String ruta = destino.getCanonicalPath();
                    if (!ruta.startsWith(nueva.getCanonicalPath() + File.separator) || !rutas.add(ruta)) {
                        throw new IOException("El ZIP tiene rutas inválidas o repetidas.");
                    }
                    if (entrada.isDirectory()) {
                        Archivos.crearCarpeta(destino);
                    } else {
                        Archivos.crearCarpeta(destino.getParentFile());
                        total += Archivos.copiar(zip, destino, 128L * 1024 * 1024 - total);
                    }
                    zip.closeEntry();
                }
            }
            leer(nueva);
            Archivos.instalar(nueva, carpeta);
            return leer(carpeta);
        } finally {
            Archivos.borrar(nueva);
        }
    }

    private static Drivers leer(File carpeta) throws IOException {
        File ficha = new File(carpeta, "meta.json");
        if (!ficha.isFile() || ficha.length() > 65536) throw new IOException("El ZIP debe incluir meta.json en la raíz.");
        try {
            JSONObject meta = new JSONObject(new String(Files.readAllBytes(ficha.toPath()), StandardCharsets.UTF_8));
            String nombre = meta.getString("name");
            String libreria = meta.getString("libraryName");
            if (nombre.trim().isEmpty() || nombre.length() > 160 || !libreria.matches("[A-Za-z0-9_.-]+\\.so")) {
                throw new IOException("Nombre o libraryName inválido en meta.json.");
            }
            if (meta.optInt("minApi", 26) > Build.VERSION.SDK_INT) throw new IOException("Este driver necesita una versión de Android más nueva.");
            File biblioteca = new File(carpeta, libreria);
            byte[] elf = new byte[20];
            try (InputStream in = Files.newInputStream(biblioteca.toPath())) {
                int leidos = 0;
                while (leidos < elf.length) {
                    int n = in.read(elf, leidos, elf.length - leidos);
                    if (n == -1) throw new IOException("Biblioteca del driver truncada.");
                    leidos += n;
                }
            }
            if (elf[0] != 0x7F || elf[1] != 'E' || elf[2] != 'L' || elf[3] != 'F'
                    || elf[4] != 2 || elf[5] != 1 || elf[16] != 3 || elf[17] != 0
                    || (elf[18] & 255) != 183 || elf[19] != 0) throw new IOException("El driver debe ser una biblioteca ELF arm64-v8a.");
            return new Drivers(carpeta, nombre, libreria);
        } catch (JSONException e) {
            throw new IOException("meta.json incompleto: faltan name o libraryName.", e);
        }
    }
}
