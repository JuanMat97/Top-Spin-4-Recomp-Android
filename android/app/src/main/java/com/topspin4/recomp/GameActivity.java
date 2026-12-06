package com.topspin4.recomp;

import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.libsdl.app.SDLActivity;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

public final class GameActivity extends SDLActivity {
    static final String EXTRA_ISO = "com.topspin4.recomp.ISO";
    static final String EXTRA_ARGUMENTOS = "com.topspin4.recomp.ARGUMENTOS";
    private String[] argumentos = new String[0];
    private TouchControllerView mando;
    private final Handler reloj = new Handler(Looper.getMainLooper());
    private Runnable actualizarFps;
    private TextView textoFps;
    private long ultimoLogFps;
    private boolean panelTecnico;
    private long cpuTicksPrevios = -1, cpuRelojPrevio;
    private int ultimoAncho = -1, ultimoAlto = -1, ultimaDensidad = -1, ultimoPantalla = -1;
    private boolean ultimoEscritorio;

    private static native float nativeFps();
    private static native float nativeMsPeor();

    @Override protected void onCreate(Bundle estado) {
        ultimoEscritorio = enEscritorio();
        aplicarOrientacion(ultimoEscritorio);
        prepararNativo();
        ArrayList<String> lista = new ArrayList<>();
        String[] ajustes = getIntent().getStringArrayExtra(EXTRA_ARGUMENTOS);
        if (ajustes != null) lista.addAll(Arrays.asList(ajustes));
        String iso = getIntent().getStringExtra(EXTRA_ISO);
        // El SDK monta la ISO elegida por SAF; los datos extraídos quedan como alternativa.
        File externos = getExternalFilesDir(null);
        File extraidos = externos == null ? null : new File(externos, "gamedata");
        if (iso != null && !iso.isEmpty()) {
            lista.add("--game_data_root=" + iso);
        } else if (extraidos != null && new File(extraidos, "default.xex").isFile()) {
            lista.add("--game_data_root=" + extraidos.getAbsolutePath());
        }
        try {
            File actualizacion = new File(getFilesDir(), "updatedata");
            File actualizacionExterna = externos == null ? null : new File(externos, "updatedata");
            if (!new File(actualizacion, "default.xexp").isFile() && actualizacionExterna != null
                    && new File(actualizacionExterna, "default.xexp").isFile()) {
                actualizacion = actualizacionExterna;
            }
            File usuario = new File(getFilesDir(), "userdata");
            File cache = new File(getCacheDir(), "xenos");
            Archivos.crearCarpeta(usuario);
            Archivos.crearCarpeta(cache);
            lista.add("--update_data_root=" + actualizacion.getAbsolutePath());
            lista.add("--user_data_root=" + usuario.getAbsolutePath());
            lista.add("--cache_root=" + cache.getAbsolutePath());
        } catch (IOException e) {
            Toast.makeText(this, "No se pudieron preparar las carpetas del juego: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
        // Variables de prueba sin recompilar ni pasar por el launcher: una por línea
        // (--nombre=valor) en files/argumentos-extra.txt; reemplazan a las del launcher con el
        // mismo nombre (CLI11 rechaza un cvar repetido).
        File extra = new File(getFilesDir(), "argumentos-extra.txt");
        if (extra.isFile()) {
            try {
                for (String linea : java.nio.file.Files.readAllLines(extra.toPath())) {
                    final String arg = linea.trim();
                    if (!arg.startsWith("--")) continue;
                    final String nombre = arg.contains("=") ? arg.substring(0, arg.indexOf('=') + 1) : arg;
                    lista.removeIf(a -> a.equals(arg) || a.startsWith(nombre) || a.equals(nombre.replace("=", "")));
                    lista.add(arg);
                }
            } catch (IOException e) {
                Log.w("TS4", "No se pudo leer argumentos-extra.txt: " + e.getMessage());
            }
        }
        argumentos = lista.toArray(new String[0]);
        super.onCreate(estado);
        if (isFinishing() || mLayout == null) return;
        registrarVentana(getResources().getConfiguration(), true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Interfaz.inmersiva(this);
        mayorTasa();
        Ajustes preferencias = new Ajustes(this);
        ajustarSalida(preferencias.salida());
        mando = new TouchControllerView(this, false);
        mLayout.addView(mando, new ViewGroup.LayoutParams(-1, -1));
        configurarMedicionFps(preferencias.contadorFps());
    }

    @Override protected String[] getLibraries() {
        return new String[]{"rexruntime", "rexgpu-xenos", "main"};
    }

    @Override protected String[] getArguments() { return argumentos; }

    @Override public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        aplicarOrientacion(enEscritorio());
    }

    @Override public void onConfigurationChanged(Configuration nuevaConfig) {
        super.onConfigurationChanged(nuevaConfig);
        boolean escritorio = enEscritorio();
        if (escritorio != ultimoEscritorio) {
            ultimoEscritorio = escritorio;
            aplicarOrientacion(escritorio);
        }
        registrarVentana(nuevaConfig, false);
    }

    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) {
            Interfaz.inmersiva(this);
            mayorTasa();
            if (mando != null) mando.revisarMandos();
        }
    }

    // El renderer Native necesita el shader pack en cache/xenos (viaja como asset del APK) y en el
    // S23 va a escala 1x; si el jugador elige otra escala en el menú, se respeta.
    private void prepararNativo() {
        File pack = new File(getCacheDir(), "xenos/topspin4.shaderpack");
        try (java.io.InputStream in = getAssets().open("topspin4.shaderpack")) {
            java.io.ByteArrayOutputStream datos = new java.io.ByteArrayOutputStream(1 << 22);
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) datos.write(buf, 0, n);
            if (!pack.isFile() || pack.length() != datos.size()) {
                File tmp = new File(pack.getPath() + ".tmp");
                tmp.getParentFile().mkdirs();
                try (java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
                    datos.writeTo(out);
                }
                if (!tmp.renameTo(pack)) Log.w("TopSpin4", "no se pudo instalar el shader pack");
            }
        } catch (IOException e) {
            Log.w("TopSpin4", "shader pack del APK: " + e);
        }
    }

    @SuppressWarnings("deprecation")
    private void mayorTasa() {
        if (enEscritorio()) return; // en escritorio no se fija modo ni tasa
        Display display = getWindowManager().getDefaultDisplay();
        Display.Mode mejor = display.getMode();
        for (Display.Mode modo : display.getSupportedModes()) {
            // Solo la resolución actual, y la tasa más cercana a 60 Hz: el juego entrega 60 cuadros
            // y a 120 Hz cada cuadro dura 2 o 3 refrescos (16,7 o 25 ms), lo que se ve a tirones.
            if (modo.getPhysicalWidth() == mejor.getPhysicalWidth()
                    && modo.getPhysicalHeight() == mejor.getPhysicalHeight()
                    && Math.abs(modo.getRefreshRate() - 60f) < Math.abs(mejor.getRefreshRate() - 60f)) mejor = modo;
        }
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.preferredDisplayModeId = mejor.getModeId();
        p.preferredRefreshRate = mejor.getRefreshRate();
        getWindow().setAttributes(p);
    }

    private void aplicarOrientacion(boolean escritorio) {
        setRequestedOrientation(escritorio
                ? ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    @SuppressWarnings("deprecation")
    private Display displayActual() {
        try {
            return Build.VERSION.SDK_INT >= 30
                    ? getDisplay() : getWindowManager().getDefaultDisplay();
        } catch (Exception e) {
            return null;
        }
    }

    public boolean enEscritorio() {
        Display display = displayActual();
        if (display != null && display.getDisplayId() != Display.DEFAULT_DISPLAY) return true;
        try {
            // Samsung DeX expone semDesktopModeEnabled=1 en Configuration aunque comparta pantalla.
            Configuration config = getResources().getConfiguration();
            Field campo = config.getClass().getField("semDesktopModeEnabled");
            return campo.getInt(config) == 1;
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private int[] tamanoVentana() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Rect limites = getWindowManager().getCurrentWindowMetrics().getBounds();
                return new int[]{limites.width(), limites.height()};
            } catch (Exception ignored) { }
        }
        Display display = displayActual();
        if (display != null) {
            Point tamano = new Point();
            display.getSize(tamano);
            return new int[]{tamano.x, tamano.y};
        }
        return new int[]{0, 0};
    }

    private void registrarVentana(Configuration config, boolean siempre) {
        int[] tamano = tamanoVentana();
        int densidad = config.densityDpi;
        Display display = displayActual();
        int pantalla = display == null ? -1 : display.getDisplayId();
        if (siempre || tamano[0] != ultimoAncho || tamano[1] != ultimoAlto
                || densidad != ultimaDensidad || pantalla != ultimoPantalla) {
            ultimoAncho = tamano[0];
            ultimoAlto = tamano[1];
            ultimaDensidad = densidad;
            ultimoPantalla = pantalla;
            Log.i("TopSpin4", "ventana " + ultimoAncho + "x" + ultimoAlto
                    + " densidad " + ultimaDensidad + " en pantalla " + ultimoPantalla);
        }
    }

    private void ajustarSalida(int alto) {
        if (mSurface == null) return;
        // La vista ocupa toda la pantalla aunque su búfer tenga menos píxeles.
        ViewGroup.LayoutParams p = mSurface.getLayoutParams();
        p.width = p.height = ViewGroup.LayoutParams.MATCH_PARENT;
        mSurface.setLayoutParams(p);
        mLayout.addOnLayoutChangeListener((vista, izq, arriba, der, abajo, antesIzq, antesArriba, antesDer, antesAbajo) -> {
            int anchoPantalla = der - izq, altoPantalla = abajo - arriba;
            if (anchoPantalla <= 0 || altoPantalla <= 0
                    || (anchoPantalla == antesDer - antesIzq && altoPantalla == antesAbajo - antesArriba)) return;
            if (alto <= 0 || alto >= altoPantalla) {
                mSurface.getHolder().setSizeFromLayout();
            } else {
                int ancho = Math.round(alto * (float) anchoPantalla / altoPantalla) & ~1;
                if (ancho > 0) mSurface.getHolder().setFixedSize(ancho, alto);
                else mSurface.getHolder().setSizeFromLayout();
            }
        });
    }

    private void configurarMedicionFps(boolean mostrarContador) {
        if (mostrarContador) {
            textoFps = new TextView(this);
            textoFps.setTextColor(0xFFFFFFFF);
            textoFps.setBackgroundColor(0x99000000);
            textoFps.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            textoFps.setTextSize(13);
            int margen = Interfaz.dp(this, 6);
            textoFps.setPadding(margen, margen / 2, margen, margen / 2);
            textoFps.setText(R.string.fps_pendiente);
            // Arriba al centro: arriba a la izquierda está el LT de los controles táctiles.
            RelativeLayout.LayoutParams p = new RelativeLayout.LayoutParams(-2, -2);
            p.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            p.addRule(RelativeLayout.CENTER_HORIZONTAL);
            p.setMargins(0, margen * 2, 0, 0);
            mLayout.addView(textoFps, p);
            // Un toque abre o cierra el panel técnico; el toque se queda en el contador.
            textoFps.setClickable(true);
            textoFps.setOnClickListener(v -> {
                panelTecnico = !panelTecnico;
                cpuTicksPrevios = -1;
                reloj.removeCallbacks(actualizarFps);
                reloj.post(actualizarFps);
            });
        }
        actualizarFps = new Runnable() {
            @Override public void run() {
                if (isFinishing() || isDestroyed()) return;
                float fps, ms;
                try {
                    fps = nativeFps();
                    ms = nativeMsPeor();
                } catch (UnsatisfiedLinkError e) {
                    fps = ms = -1;
                }
                String texto;
                if (fps < 0) texto = getString(R.string.fps_pendiente);
                else if (panelTecnico) texto = textoPanel(fps, ms);
                else texto = String.format(Locale.ROOT, getString(R.string.fps_contador), fps);
                if (textoFps != null && !texto.contentEquals(textoFps.getText())) textoFps.setText(texto);
                long ahora = SystemClock.uptimeMillis();
                if (fps >= 0 && ms >= 0 && ahora - ultimoLogFps >= 2000) {
                    Log.i("TS4PERF", String.format(Locale.ROOT, "fps=%.1f peor_ms=%.1f", fps, ms));
                    ultimoLogFps = ahora;
                }
                reloj.postDelayed(this, 500);
            }
        };
    }

    /** Panel técnico: cuadro, CPU de la app, RAM y temperatura. Lecturas baratas, cada 500 ms. */
    private String textoPanel(float fps, float msPeor) {
        StringBuilder t = new StringBuilder();
        float msCuadro = fps > 0 ? 1000f / fps : 0;
        t.append(String.format(Locale.ROOT, "%.0f fps · cuadro %.1f ms", fps, msCuadro));
        if (msPeor >= 0) t.append(String.format(Locale.ROOT, " (peor %.1f)", msPeor));
        int cpu = usoCpuApp();
        t.append("\nCPU  app ").append(cpu < 0 ? "--" : cpu + " %");
        t.append("\nGPU  --");
        long rss = memoriaAppKb();
        android.app.ActivityManager.MemoryInfo mem = new android.app.ActivityManager.MemoryInfo();
        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (am != null) am.getMemoryInfo(mem);
        t.append(String.format(Locale.ROOT, "\nRAM  app %s · libre %.1f GB",
                rss < 0 ? "--" : String.format(Locale.ROOT, "%.1f GB", rss / 1048576f), mem.availMem / 1073741824f));
        android.content.Intent bateria = registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
        int decimas = bateria == null ? Integer.MIN_VALUE : bateria.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        if (decimas != Integer.MIN_VALUE) t.append(String.format(Locale.ROOT, "\nTemp %.0f °C", decimas / 10f));
        return t.toString();
    }

    /** % de CPU de la app sobre todos los núcleos desde la lectura anterior, o -1 si todavía no hay dos lecturas. */
    private int usoCpuApp() {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/self/stat"))) {
            String linea = r.readLine();
            String[] campos = linea.substring(linea.lastIndexOf(')') + 2).split(" ");
            long ticks = Long.parseLong(campos[11]) + Long.parseLong(campos[12]); // utime + stime
            long ahora = SystemClock.elapsedRealtime();
            int uso = -1;
            if (cpuTicksPrevios >= 0 && ahora > cpuRelojPrevio) {
                double segundosCpu = (ticks - cpuTicksPrevios) / 100.0;
                double segundos = (ahora - cpuRelojPrevio) / 1000.0;
                uso = (int) Math.round(100.0 * segundosCpu / segundos / Runtime.getRuntime().availableProcessors());
            }
            cpuTicksPrevios = ticks;
            cpuRelojPrevio = ahora;
            return uso;
        } catch (Exception e) {
            return -1;
        }
    }

    /** Memoria residente de la app en kB (VmRSS), o -1. */
    private static long memoriaAppKb() {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/self/status"))) {
            for (String linea; (linea = r.readLine()) != null; ) {
                if (linea.startsWith("VmRSS:")) return Long.parseLong(linea.replaceAll("[^0-9]", ""));
            }
        } catch (Exception ignorada) {
        }
        return -1;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent evento) {
        if (mando != null && TouchControllerView.esFuenteDeMando(evento.getSource())) mando.revisarMandos();
        return super.dispatchKeyEvent(evento);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent evento) {
        if (mando != null && TouchControllerView.esFuenteDeMando(evento.getSource())) mando.revisarMandos();
        return super.dispatchGenericMotionEvent(evento);
    }

    @Override protected void onPause() {
        if (mando != null) mando.clearInput();
        reloj.removeCallbacksAndMessages(null);
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (mando != null) mando.revisarMandos();
        if (actualizarFps != null) {
            ultimoLogFps = SystemClock.uptimeMillis();
            reloj.removeCallbacks(actualizarFps);
            reloj.post(actualizarFps);
        }
    }

    @Override protected void onDestroy() {
        reloj.removeCallbacksAndMessages(null);
        if (mando != null) mando.disconnect();
        super.onDestroy();
        // Cada partida empieza con las bibliotecas nativas en un proceso limpio.
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    /** Firma que usa android_runtime.cpp para montar la ISO content:// sin copiarla. */
    public static ParcelFileDescriptor openContentFd(String uri, String mode) {
        SDLActivity actividad = mSingleton;
        if (actividad == null || uri == null || (mode != null && !mode.equals("r"))) return null;
        try {
            return actividad.getContentResolver().openFileDescriptor(Uri.parse(uri), "r");
        } catch (Exception e) {
            return null;
        }
    }
}
