package com.topspin4.recomp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

final class Archivos {
    private Archivos() {}

    static void crearCarpeta(File carpeta) throws IOException {
        if (!carpeta.isDirectory() && !carpeta.mkdirs()) throw new IOException("No se pudo crear " + carpeta.getName());
    }

    static long copiar(InputStream in, File destino, long limite) throws IOException {
        if (in == null) throw new IOException("No se pudo abrir el archivo elegido.");
        long total = 0;
        try (FileOutputStream out = new FileOutputStream(destino)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > limite) throw new IOException("El archivo supera el tamaño permitido.");
                out.write(buffer, 0, n);
            }
        }
        return total;
    }

    static void borrar(File archivo) throws IOException {
        if (Files.isSymbolicLink(archivo.toPath())) {
            Files.delete(archivo.toPath());
            return;
        }
        if (!archivo.exists()) return;
        if (archivo.isDirectory()) {
            File[] hijos = archivo.listFiles();
            if (hijos == null) throw new IOException("No se pudo leer " + archivo.getName());
            for (File hijo : hijos) borrar(hijo);
        }
        if (!archivo.delete()) throw new IOException("No se pudo borrar " + archivo.getName());
    }

    /** Reemplazo con respaldo: una importación inválida conserva la anterior. */
    static void instalar(File nueva, File destino) throws IOException {
        File respaldo = new File(destino.getParentFile(), destino.getName() + ".anterior");
        recuperar(destino);
        if (destino.exists() && !destino.renameTo(respaldo)) throw new IOException("No se pudo respaldar " + destino.getName());
        if (!nueva.renameTo(destino)) {
            if (respaldo.exists() && !respaldo.renameTo(destino)) throw new IOException("No se pudo restaurar " + destino.getName());
            throw new IOException("No se pudo instalar " + destino.getName());
        }
        borrar(respaldo);
    }

    static void recuperar(File destino) throws IOException {
        File respaldo = new File(destino.getParentFile(), destino.getName() + ".anterior");
        if (!destino.exists() && respaldo.exists() && !respaldo.renameTo(destino)) throw new IOException("No se pudo recuperar " + destino.getName());
        if (destino.exists()) borrar(respaldo);
    }
}
