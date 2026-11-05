package com.topspin4.recomp;

import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Toast;
import org.libsdl.app.SDLActivity;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;

public final class GameActivity extends SDLActivity {
    static final String EXTRA_ISO = "com.topspin4.recomp.ISO";
    static final String EXTRA_ARGUMENTOS = "com.topspin4.recomp.ARGUMENTOS";
    private String[] argumentos = new String[0];
    private TouchControllerView mando;

    @Override protected void onCreate(Bundle estado) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        ArrayList<String> lista = new ArrayList<>();
        String[] ajustes = getIntent().getStringArrayExtra(EXTRA_ARGUMENTOS);
        if (ajustes != null) lista.addAll(Arrays.asList(ajustes));
        String iso = getIntent().getStringExtra(EXTRA_ISO);
        // Datos ya extraídos en la carpeta propia de la app (Android/data/…/files/gamedata): van antes
        // que la ISO, que necesita que el SDK la monte por URI.
        File externos = getExternalFilesDir(null);
        File extraidos = externos == null ? null : new File(externos, "gamedata");
        if (extraidos != null && new File(extraidos, "default.xex").isFile()) {
            lista.add("--game_data_root=" + extraidos.getAbsolutePath());
        } else if (iso != null) {
            lista.add("--game_data_root=" + iso);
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
        argumentos = lista.toArray(new String[0]);
        super.onCreate(estado);
        if (isFinishing() || mLayout == null) return;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Interfaz.inmersiva(this);
        mayorTasa();
        mando = new TouchControllerView(this, false);
        mLayout.addView(mando, new ViewGroup.LayoutParams(-1, -1));
    }

    @Override protected String[] getLibraries() {
        return new String[]{"rexruntime", "rexgpu-xenos", "main"};
    }

    @Override protected String[] getArguments() { return argumentos; }

    @Override public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) {
            Interfaz.inmersiva(this);
            mayorTasa();
            if (mando != null) mando.revisarMandos();
        }
    }

    @SuppressWarnings("deprecation")
    private void mayorTasa() {
        Display display = getWindowManager().getDefaultDisplay();
        Display.Mode mejor = display.getMode();
        for (Display.Mode modo : display.getSupportedModes()) {
            // Solo la resolución actual: buscar la tasa máxima no debe bajar la resolución.
            if (modo.getPhysicalWidth() == mejor.getPhysicalWidth()
                    && modo.getPhysicalHeight() == mejor.getPhysicalHeight()
                    && modo.getRefreshRate() > mejor.getRefreshRate()) mejor = modo;
        }
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.preferredDisplayModeId = mejor.getModeId();
        p.preferredRefreshRate = mejor.getRefreshRate();
        getWindow().setAttributes(p);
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
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (mando != null) mando.revisarMandos();
    }

    @Override protected void onDestroy() {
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
