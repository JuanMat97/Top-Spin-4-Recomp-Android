package com.topspin4.recomp;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import java.io.IOException;

public final class EditorTactilActivity extends Activity {
    private TouchControllerView controles;

    @Override protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        Interfaz.inmersiva(this);
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Interfaz.FONDO);
        raiz.addView(new Cancha(), new FrameLayout.LayoutParams(-1, -1));
        controles = new TouchControllerView(this, true);
        raiz.addView(controles, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout herramientas = new LinearLayout(this);
        herramientas.setGravity(Gravity.CENTER);
        herramientas.setBackground(Interfaz.fondo(Interfaz.PANEL, Interfaz.BORDE, this));
        herramientas.setPadding(dp(4), dp(4), dp(4), dp(4));
        boton(herramientas, "Cancelar", this::finish, false);
        boton(herramientas, "Restaurar", () -> new AlertDialog.Builder(this)
                .setTitle("¿Restaurar los controles?").setMessage("Vuelven a su posición y tamaño originales. Guardá con Listo.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Restaurar", (d, cual) -> controles.restaurar()).show(), false);
        boton(herramientas, "Ajustar", this::ajustar, false);
        boton(herramientas, "Listo", () -> {
            try { controles.guardar(); finish(); }
            catch (IOException e) { new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("Entendido", null).show(); }
        }, true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(8);
        raiz.addView(herramientas, lp);
        TextView ayuda = Interfaz.texto(this, "Arrastrá los controles · Ajustar permite moverlos con botones", 12, Interfaz.SECUNDARIO);
        ayuda.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams pie = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        raiz.addView(ayuda, pie);
        setContentView(raiz);
        herramientas.setOnApplyWindowInsetsListener((v, insets) -> {
            int margen = dp(8);
            if (android.os.Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) margen += insets.getDisplayCutout().getSafeInsetTop();
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
            if (p.topMargin != margen) { p.topMargin = margen; v.setLayoutParams(p); }
            return insets;
        });
    }

    private void ajustar() {
        LinearLayout panel = Interfaz.columna(this);
        panel.setPadding(dp(24), dp(8), dp(24), dp(8));
        Spinner elegir = new Spinner(this);
        elegir.setContentDescription("Control para ajustar");
        elegir.setMinimumHeight(dp(48));
        elegir.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, controles.nombres()));
        elegir.setSelection(controles.seleccionado());
        panel.addView(elegir);
        TextView tamano = Interfaz.texto(this, "Tamaño del control", 16, Interfaz.TEXTO);
        panel.addView(tamano);
        SeekBar escala = new SeekBar(this);
        escala.setContentDescription("Tamaño del control");
        escala.setMax(105);
        escala.setProgress(Math.round((controles.escala() - .65f) * 100));
        escala.setMinimumHeight(dp(48));
        escala.setOnSeekBarChangeListener(cambio(valor -> controles.escala(.65f + valor / 100f)));
        panel.addView(escala);
        elegir.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> padre, View vista, int posicion, long id) {
                controles.seleccionar(posicion);
                escala.setProgress(Math.round((controles.escala() - .65f) * 100));
            }
            @Override public void onNothingSelected(AdapterView<?> padre) { }
        });
        LinearLayout mover = new LinearLayout(this);
        mover.setGravity(Gravity.CENTER);
        boton(mover, "←", () -> controles.mover(-.02f, 0), false).setContentDescription("Mover a la izquierda");
        boton(mover, "↑", () -> controles.mover(0, -.02f), false).setContentDescription("Mover hacia arriba");
        boton(mover, "↓", () -> controles.mover(0, .02f), false).setContentDescription("Mover hacia abajo");
        boton(mover, "→", () -> controles.mover(.02f, 0), false).setContentDescription("Mover a la derecha");
        panel.addView(mover);
        panel.addView(Interfaz.texto(this, "Opacidad", 16, Interfaz.TEXTO));
        SeekBar opacidad = new SeekBar(this);
        opacidad.setContentDescription("Opacidad de los controles");
        opacidad.setMax(75);
        opacidad.setProgress(Math.round((controles.opacidad() - .25f) * 100));
        opacidad.setMinimumHeight(dp(48));
        opacidad.setOnSeekBarChangeListener(cambio(valor -> controles.opacidad(.25f + valor / 100f)));
        panel.addView(opacidad);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Ajustar controles").setView(scroll).setPositiveButton("Volver", null).show();
    }

    private interface Valor { void cambiar(int valor); }
    private SeekBar.OnSeekBarChangeListener cambio(Valor callback) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar barra, int valor, boolean usuario) { if (usuario) callback.cambiar(valor); }
            @Override public void onStartTrackingTouch(SeekBar barra) { }
            @Override public void onStopTrackingTouch(SeekBar barra) { }
        };
    }

    private Button boton(LinearLayout fila, String texto, Runnable accion, boolean principal) {
        Button boton = Interfaz.boton(this, texto, principal, accion);
        boton.setMinWidth(dp(48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(2), 0, dp(2), 0);
        fila.addView(boton, lp);
        return boton;
    }

    private int dp(float n) { return Interfaz.dp(this, n); }

    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) Interfaz.inmersiva(this);
    }

    private final class Cancha extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Cancha() { super(EditorTactilActivity.this); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        @Override protected void onDraw(Canvas c) {
            float izq = getWidth() * .27f, der = getWidth() * .73f, arriba = getHeight() * .16f, abajo = getHeight() * .84f;
            p.setColor(0xFF243A2D);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(izq, arriba, der, abajo, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(0xFF607567);
            c.drawRect(izq, arriba, der, abajo, p);
            c.drawLine(izq, getHeight() / 2f, der, getHeight() / 2f, p);
            c.drawLine(getWidth() / 2f, arriba, getWidth() / 2f, abajo, p);
        }
    }
}
