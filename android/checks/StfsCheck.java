package com.topspin4.recomp;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Paquetes sintéticos: no usa ni incluye archivos del juego. */
public final class StfsCheck {
    private static int comprobaciones;

    public static void main(String[] args) throws Exception {
        Path raiz = Files.createTempDirectory(Path.of(args[0]), "stfs-");
        try {
            File paquete = raiz.resolve("tu.stfs").toFile();
            paquete(paquete);
            File salida = raiz.resolve("extraido").toFile();
            TitleUpdate1.extraer(paquete, salida);
            byte[] bytes = Files.readAllBytes(new File(salida, "patches/prueba.xexp").toPath());
            comprobar(bytes.length == 4100 && bytes[0] == 65 && bytes[4096] == 66, "Cadena no consecutiva y directorio padre");
            comprobar(Files.readString(new File(salida, "vacio").toPath()).isEmpty(), "Archivo vacío y huecos en tabla");
            comprobar(Files.readString(new File(salida, "continuo").toPath()).equals("hola"), "Cadena consecutiva");
            comprobar(TitleUpdate1.sha256(new File(salida, "continuo")).equals("B221D9DBB083A7F33428D7C2A3C3198AE925614D70210E28716CCAA7CD4DDB79"), "SHA-256");
            rechazar(() -> TitleUpdate1.validar(salida), "Falta default.xexp");
            Files.writeString(new File(salida, "default.xexp").toPath(), "incorrecto");
            rechazar(() -> TitleUpdate1.validar(salida), "SHA-256 incorrecto de default.xexp");
            modificar(paquete, 0x37B, new byte[]{0});
            rechazar(() -> TitleUpdate1.extraer(paquete, raiz.resolve("writable").toFile()), "solo lectura");
            paquete(paquete);
            modificar(paquete, 0x2000 + 0x40, "../escape".getBytes(StandardCharsets.US_ASCII));
            modificar(paquete, 0x2000 + 0x40 + 0x28, new byte[]{9});
            rechazar(() -> TitleUpdate1.extraer(paquete, raiz.resolve("escape").toFile()), "Ruta STFS insegura");
            paquete(paquete);
            modificar(paquete, 0x1000 + 1 * 0x18 + 0x15, new byte[]{0, 0, 1});
            rechazar(() -> TitleUpdate1.extraer(paquete, raiz.resolve("ciclo").toFile()), "Ciclo");
            paquete(paquete);
            modificar(paquete, 0x2000 + 0x40 + 0x32, new byte[]{0, 1});
            rechazar(() -> TitleUpdate1.extraer(paquete, raiz.resolve("padre").toFile()), "padre");
            paquete(paquete);
            try (RandomAccessFile data = new RandomAccessFile(paquete, "rw")) { data.setLength(0x3000); }
            rechazar(() -> TitleUpdate1.extraer(paquete, raiz.resolve("truncado").toFile()), "truncado");
            frontera(raiz, 0xAA);
            frontera(raiz, 0x70E4);
            File instalado = raiz.resolve("instalado").toFile();
            File nuevo = raiz.resolve("nuevo").toFile();
            Archivos.crearCarpeta(instalado);
            Archivos.crearCarpeta(nuevo);
            Files.writeString(new File(instalado, "valor").toPath(), "anterior");
            Files.writeString(new File(nuevo, "valor").toPath(), "nuevo");
            Archivos.instalar(nuevo, instalado);
            comprobar(Files.readString(new File(instalado, "valor").toPath()).equals("nuevo"), "Instalación con respaldo");
            File respaldo = raiz.resolve("instalado.anterior").toFile();
            comprobar(instalado.renameTo(respaldo), "Preparar recuperación");
            Archivos.recuperar(instalado);
            comprobar(new File(instalado, "valor").isFile() && !respaldo.exists(), "Recuperación tras interrupción");
            System.out.println("STFS y almacenamiento: " + comprobaciones + " comprobaciones OK");
        } finally {
            Archivos.borrar(raiz.toFile());
        }
    }

    private static void paquete(File archivo) throws IOException {
        try (RandomAccessFile data = new RandomAccessFile(archivo, "rw")) {
            data.setLength(0);
            data.setLength(0x7000);
            data.writeBytes("LIVE");
            data.seek(0x340); data.writeInt(0x1000);
            data.seek(0x37B); data.write(1); data.write(1); data.write(0); data.write(new byte[]{0, 0, 0});
            entrada(data, 0, "patches", 0x80, 0, 0, -1, 0);
            entrada(data, 1, "prueba.xexp", 0, 2, 1, 0, 4100);
            // Slot 2 vacío: los índices de padre siguen siendo los de la tabla original.
            entrada(data, 3, "vacio", 0, 0, 0, -1, 0);
            entrada(data, 4, "continuo", 0x40, 1, 4, -1, 4);
            data.seek(0x1000 + 0x18 + 0x15); data.write(new byte[]{0, 0, 3});
            byte[] a = new byte[4096]; Arrays.fill(a, (byte) 65);
            data.seek(0x3000); data.write(a);
            data.seek(0x5000); data.write(new byte[]{66, 67, 68, 69});
            data.seek(0x6000); data.writeBytes("hola");
        }
    }

    private static void entrada(RandomAccessFile data, int indice, String nombre, int flags, int bloques, int inicio, int padre, int tamano) throws IOException {
        long offset = 0x2000 + indice * 0x40L;
        data.seek(offset); data.writeBytes(nombre);
        data.seek(offset + 0x28); data.write(nombre.length() | flags);
        le3(data, bloques); le3(data, bloques); le3(data, inicio);
        data.writeShort(padre); data.writeInt(tamano);
    }

    private static void le3(RandomAccessFile data, int valor) throws IOException {
        data.write(valor & 255); data.write((valor >> 8) & 255); data.write((valor >> 16) & 255);
    }

    private static void frontera(Path raiz, int inicio) throws IOException {
        File archivo = raiz.resolve("frontera-" + inicio + ".stfs").toFile();
        paquete(archivo);
        // Cálculo independiente de los offsets en el inicio de cada nivel.
        long bloqueFisico = inicio == 0xAA ? 0xAD : 0x7192;
        long offset = 0x1000 + bloqueFisico * 0x1000;
        try (RandomAccessFile data = new RandomAccessFile(archivo, "rw")) {
            data.setLength(offset + 0x1000);
            data.seek(0x2000); data.write(new byte[4096]);
            entrada(data, 0, "borde", 0x40, 1, inicio, -1, 4);
            data.seek(offset); data.writeBytes("hola");
        }
        File destino = raiz.resolve("nivel-" + inicio).toFile();
        TitleUpdate1.extraer(archivo, destino);
        comprobar(Files.readString(new File(destino, "borde").toPath()).equals("hola"), "Tablas intercaladas, nivel " + inicio);
    }

    private static void modificar(File archivo, long offset, byte[] valor) throws IOException {
        try (RandomAccessFile data = new RandomAccessFile(archivo, "rw")) { data.seek(offset); data.write(valor); }
    }
    private interface Accion { void ejecutar() throws Exception; }
    private static void rechazar(Accion accion, String mensaje) throws Exception {
        try { accion.ejecutar(); throw new AssertionError("Se aceptó un paquete inválido: " + mensaje); }
        catch (IOException e) { comprobar(e.getMessage().contains(mensaje), e.getMessage()); }
    }
    private static void comprobar(boolean cumple, String mensaje) {
        if (!cumple) throw new AssertionError(mensaje);
        comprobaciones++;
    }
}
