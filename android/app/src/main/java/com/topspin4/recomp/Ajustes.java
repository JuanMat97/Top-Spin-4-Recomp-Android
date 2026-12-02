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
    int salida() {
        int valor = p.getInt("salida", 1080);
        return valor == 720 || valor == 1440 ? valor : 1080;
    }
    void salida(int valor) throws IOException { guardar(p.edit().putInt("salida", valor == 720 || valor == 1440 ? valor : 1080)); }
    int escalado() {
        int valor = p.getInt("escalado", 0);
        return valor == 1 || valor == 2 ? valor : 0;
    }
    void escalado(int valor) throws IOException { guardar(p.edit().putInt("escalado", valor == 1 || valor == 2 ? valor : 0)); }
    int msaa() {
        int valor = p.getInt("msaa", 0);
        return valor == 2 || valor == 4 ? valor : 0;
    }
    void msaa(int valor) throws IOException { guardar(p.edit().putInt("msaa", valor == 2 || valor == 4 ? valor : 0)); }
    int idioma() {
        int valor = p.getInt("idioma", 5);
        return valor == 1 || valor == 3 || valor == 4 || valor == 6 ? valor : 5;
    }
    void idioma(int valor) throws IOException {
        guardar(p.edit().putInt("idioma", valor == 1 || valor == 3 || valor == 4 || valor == 6 ? valor : 5));
    }
    boolean vsync() { return p.getBoolean("vsync", true); }
    void vsync(boolean valor) throws IOException { guardar(p.edit().putBoolean("vsync", valor)); }
    boolean desbloquearTodo() { return p.getBoolean("desbloquear_todo", false); }
    void desbloquearTodo(boolean valor) throws IOException { guardar(p.edit().putBoolean("desbloquear_todo", valor)); }
    boolean contadorFps() { return p.getBoolean("contador_fps", true); }
    void contadorFps(boolean valor) throws IOException { guardar(p.edit().putBoolean("contador_fps", valor)); }
    boolean fijarHilos() { return p.getBoolean("fijar_hilos", true); }
    void fijarHilos(boolean valor) throws IOException { guardar(p.edit().putBoolean("fijar_hilos", valor)); }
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
        // Lo que en PC fija SetupEnvironment por REX_<NOMBRE>: en Android el plugin de GPU se carga
        // antes y no lo lee (el log decía «pedido ''»). Sin dibujos sin recorte en la CPU, la pasada
        // de oclusión del menú pisa el front buffer y cada cuadro sale negro.
        a.add("--render_target_path_vulkan=fbo");
        a.add("--execute_unclipped_draw_vs_on_cpu=true");
        // Como en el original: apagado deja el cvar vacio, sin fijar hilos.
        if (fijarHilos()) a.add("--thread_affinity=auto");
        a.add("--resolution_scale=" + escala());
        String[] efectos = {"fsr", "cas", "bilinear"};
        a.add("--present_effect=" + efectos[escalado()]);
        // MSAA 4x fijo, como lo pide el juego: Top Spin 4 reparte la EDRAM pensando en 4x y
        // bajarlo a 1x o 2x (parche de NFSMW) desacomoda los tiles: franjas blancas y
        // cuadros cian en la cancha. El ajuste «msaa» queda guardado pero sin efecto.
        a.add("--gpu_sin_msaa=false");
        a.add("--gpu_msaa_muestras=4");
        // El anfitrion dibuja con 1 muestra; la EDRAM del juego sigue en 4x (menos carga de GPU).
        a.add("--gpu_msaa_anfitrion=1");
        a.add("--vsync=" + vsync());
        a.add("--ts4_desbloquear_todo=" + desbloquearTodo());
        a.add("--user_language=" + idioma());
        // Escenas del juego (repeticiones, primeros planos) a 60 en vez de 30, a su velocidad original.
        a.add("--ts4_cutaways_60=true");
        // Subidas a memoria compartida y cargas de textura adelantadas al inicio del pase (evita cortes GMEM).
        a.add("--vulkan_adelantar_subidas=true");
        a.add("--vulkan_adelantar_texturas=true");
        // Paso 3: reusar el pase siguiente para transfers EDRAM, optimizar cargas DONT_CARE/CLEAR y recortar renderArea.
        a.add("--vulkan_cargas_pase=true");
        a.add("--vulkan_reusar_pase_transfer=true");
        a.add("--vulkan_recortar_area=true");
        // Paso 4: resolve directo sin pasar por edram_buffer y omision de resolves repetidos sin cambios.
        a.add("--vulkan_resolve_directo=true");
        a.add("--vulkan_omitir_resolves_repetidos=true");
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
