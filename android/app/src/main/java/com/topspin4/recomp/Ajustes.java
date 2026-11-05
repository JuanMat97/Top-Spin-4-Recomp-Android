package com.topspin4.recomp;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class Ajustes {
    private final SharedPreferences p;

    Ajustes(Context ctx) { p = ctx.getSharedPreferences("topspin4_ajustes", Context.MODE_PRIVATE); }

    String iso() { return p.getString("iso", ""); }
    String nombreIso() { return p.getString("nombre_iso", "Sin ISO seleccionada"); }
    void iso(String uri, String nombre) throws IOException {
        guardar(p.edit().putString("iso", uri).putString("nombre_iso", nombre));
    }
    int escala() { return p.getInt("escala", 1) == 2 ? 2 : 1; }
    void escala(int valor) throws IOException { guardar(p.edit().putInt("escala", valor == 2 ? 2 : 1)); }
    int msaa() {
        int valor = p.getInt("msaa", 0);
        return valor == 2 || valor == 4 ? valor : 0;
    }
    void msaa(int valor) throws IOException { guardar(p.edit().putInt("msaa", valor == 2 || valor == 4 ? valor : 0)); }
    boolean vsync() { return p.getBoolean("vsync", true); }
    void vsync(boolean valor) throws IOException { guardar(p.edit().putBoolean("vsync", valor)); }
    int fps() {
        int valor = p.getInt("fps", 60);
        return valor == 0 || valor == 30 || valor == 60 || valor == 90 || valor == 120 ? valor : 60;
    }
    void fps(int valor) throws IOException { guardar(p.edit().putInt("fps", valor)); }
    boolean turnip() { return p.getBoolean("turnip", false); }
    void turnip(boolean valor) throws IOException { guardar(p.edit().putBoolean("turnip", valor)); }

    private static void guardar(SharedPreferences.Editor editor) throws IOException {
        // GameActivity vive en otro proceso: al arrancar ya tiene que estar en disco.
        if (!editor.commit()) throw new IOException("No se pudieron guardar los ajustes.");
    }

    List<String> argumentos(Context ctx) throws IOException {
        List<String> a = new ArrayList<>();
        a.add("--gpu_plugin=xenos");
        a.add("--gpu_backend=vulkan");
        a.add("--fullscreen=true");
        a.add("--resolution_scale=" + escala());
        a.add("--gpu_sin_msaa=" + (msaa() == 0));
        a.add("--gpu_msaa_muestras=" + (msaa() == 0 ? 1 : msaa()));
        a.add("--vsync=" + vsync());
        a.add("--framerate_limit=" + fps());
        a.add("--android_native_lib_dir=" + ctx.getApplicationInfo().nativeLibraryDir);
        a.add("--android_tmp_dir=" + ctx.getCacheDir().getAbsolutePath());
        if (turnip()) {
            Drivers driver = Drivers.actual(ctx);
            if (driver == null) throw new IOException("Volvé a importar el ZIP del driver o elegí el driver del sistema.");
            a.add("--android_gpu_driver_dir=" + driver.carpeta.getAbsolutePath() + "/");
            a.add("--android_gpu_driver_name=" + driver.libreria);
        }
        return a;
    }
}
