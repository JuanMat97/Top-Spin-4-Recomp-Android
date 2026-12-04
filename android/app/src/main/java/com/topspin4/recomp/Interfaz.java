package com.topspin4.recomp;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Interfaz {
    static final int FONDO = 0xFF101511, PANEL = 0xFF1D2620, TEXTO = 0xFFF3F5ED;
    static final int SECUNDARIO = 0xFFB4C0B5, ACENTO = 0xFFC4EA73, BORDE = 0xFF657669;
    // Paleta de los mosaicos del menú principal.
    static final int PIZARRA = 0xFF1E232B, PIZARRA_CLARA = 0xFF2A3039;
    static final int LIMA = 0xFFD4F21E, MARINO = 0xFF10294D, VERDE = 0xFF1F8A2E;

    private Interfaz() {}

    static int dp(Context ctx, float valor) { return Math.round(valor * ctx.getResources().getDisplayMetrics().density); }

    static LinearLayout columna(Context ctx) {
        LinearLayout vista = new LinearLayout(ctx);
        vista.setOrientation(LinearLayout.VERTICAL);
        return vista;
    }

    static TextView texto(Context ctx, String texto, int tamano, int color) {
        TextView vista = new TextView(ctx);
        vista.setText(texto);
        vista.setTextSize(tamano);
        vista.setTextColor(color);
        vista.setLineSpacing(dp(ctx, 3), 1);
        return vista;
    }

    static GradientDrawable fondo(int color, int borde, Context ctx) {
        GradientDrawable dibujo = new GradientDrawable();
        dibujo.setColor(color);
        dibujo.setCornerRadius(dp(ctx, 12));
        dibujo.setStroke(dp(ctx, 1), borde);
        return dibujo;
    }

    static Button boton(Context ctx, String texto, boolean principal, Runnable accion) {
        Button boton = new Button(ctx);
        boton.setText(texto);
        boton.setTextSize(16);
        boton.setAllCaps(false);
        boton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        boton.setMinHeight(dp(ctx, 52));
        boton.setPadding(dp(ctx, 20), dp(ctx, 10), dp(ctx, 20), dp(ctx, 10));
        boton.setTextColor(principal ? FONDO : TEXTO);
        boton.setBackground(new RippleDrawable(ColorStateList.valueOf(0x557D9F55),
                fondo(principal ? ACENTO : PANEL, principal ? ACENTO : BORDE, ctx), null));
        boton.setOnFocusChangeListener((v, foco) -> v.setElevation(dp(ctx, foco ? 8 : 0)));
        boton.setOnClickListener(v -> accion.run());
        return boton;
    }

    static void habilitar(Button boton, boolean habilitado) {
        boton.setEnabled(habilitado);
        boton.setAlpha(habilitado ? 1 : .45f);
    }

    @SuppressWarnings("deprecation")
    static void inmersiva(Activity actividad) {
        Window ventana = actividad.getWindow();
        ventana.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams p = ventana.getAttributes();
            p.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            ventana.setAttributes(p);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            ventana.setDecorFitsSystemWindows(false);
            WindowInsetsController controles = ventana.getInsetsController();
            if (controles != null) {
                controles.hide(WindowInsets.Type.systemBars());
                controles.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            ventana.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }
}
