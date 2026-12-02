package com.topspin4.recomp;

import android.content.Context;
import android.net.Uri;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

final class Respaldo {
    private Respaldo() {}

    private static final long LIMITE_TOTAL = 512L * 1024 * 1024;

    static int exportar(Context ctx, Uri destino) throws IOException {
        File userdata = new File(ctx.getFilesDir(), "userdata");
        List<File> archivos = new ArrayList<>();
        if (userdata.isDirectory()) recorrer(userdata, archivos);
        if (archivos.isEmpty()) throw new IOException("Todavía no hay partidas guardadas.");

        OutputStream salida = ctx.getContentResolver().openOutputStream(destino, "w");
        if (salida == null) throw new IOException("No se pudo abrir el destino elegido.");
        int cantidad = 0;
        byte[] buffer = new byte[65536];
        try (ZipOutputStream zip = new ZipOutputStream(salida)) {
            for (File archivo : archivos) {
                ZipEntry entrada = new ZipEntry(relativo(userdata, archivo));
                entrada.setTime(archivo.lastModified());
                zip.putNextEntry(entrada);
                try (InputStream in = new FileInputStream(archivo)) {
                    int n;
                    while ((n = in.read(buffer)) != -1) zip.write(buffer, 0, n);
                }
                zip.closeEntry();
                cantidad++;
            }
        }
        return cantidad;
    }

    static int importar(Context ctx, Uri origen) throws IOException {
        File filesDir = ctx.getFilesDir();
        File nueva = new File(filesDir, "userdata.nueva");
        Archivos.borrar(nueva);
        Archivos.crearCarpeta(nueva);

        int cantidad = 0;
        long total = 0;
        try {
            String baseCanon = nueva.getCanonicalPath() + File.separator;
            InputStream is = ctx.getContentResolver().openInputStream(origen);
            if (is == null) throw new IOException("No se pudo abrir el ZIP elegido.");
            try (ZipInputStream zip = new ZipInputStream(is)) {
                ZipEntry entrada;
                while ((entrada = zip.getNextEntry()) != null) {
                    String nombre = entrada.getName();
                    if (nombre == null || nombre.isEmpty()) { zip.closeEntry(); continue; }
                    if (esPeligrosa(nombre)) throw new IOException("Entrada inválida en el ZIP.");

                    File destino = new File(nueva, nombre);
                    String destCanon = destino.getCanonicalPath();
                    if (!destCanon.startsWith(baseCanon)) throw new IOException("Entrada inválida en el ZIP (zip slip).");

                    if (entrada.isDirectory()) {
                        Archivos.crearCarpeta(destino);
                        zip.closeEntry();
                        continue;
                    }
                    File padre = destino.getParentFile();
                    if (padre != null) Archivos.crearCarpeta(padre);

                    total += Archivos.copiar(zip, destino, LIMITE_TOTAL - total);
                    cantidad++;
                    zip.closeEntry();
                }
            }
            if (cantidad == 0) throw new IOException("El ZIP no tiene partidas de Top Spin 4.");
            Archivos.instalar(nueva, new File(filesDir, "userdata"));
            return cantidad;
        } finally {
            try { Archivos.borrar(nueva); } catch (IOException ignored) { }
        }
    }

    private static void recorrer(File carpeta, List<File> salida) {
        File[] hijos = carpeta.listFiles();
        if (hijos == null) return;
        for (File hijo : hijos) {
            if (hijo.isDirectory()) recorrer(hijo, salida);
            else if (hijo.isFile()) salida.add(hijo);
        }
    }

    private static String relativo(File base, File archivo) {
        String baseAbs = base.getAbsolutePath();
        String archAbs = archivo.getAbsolutePath();
        String rel = archAbs.substring(baseAbs.length());
        if (rel.startsWith(File.separator)) rel = rel.substring(1);
        return rel.replace(File.separatorChar, '/');
    }

    private static boolean esPeligrosa(String nombre) {
        if (nombre.startsWith("/") || nombre.startsWith("\\")) return true;
        if (nombre.length() >= 2 && Character.isLetter(nombre.charAt(0)) && nombre.charAt(1) == ':') return true;
        if (nombre.contains("..")) return true;
        return false;
    }
}
