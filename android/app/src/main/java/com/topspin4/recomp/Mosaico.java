package com.topspin4.recomp;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

final class Mosaico {
    private Mosaico() {}

    static View crearJugar(Context ctx, Runnable accion) {
        FrameLayout cont = new FrameLayout(ctx);
        ImageView fondo = new ImageView(ctx);
        fondo.setImageResource(R.drawable.cancha_jugar);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cont.addView(fondo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View velo = new View(ctx);
        velo.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0x99000000, 0x00000000}));
        cont.addView(velo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView texto = new TextView(ctx);
        texto.setText("JUGAR");
        texto.setTextColor(0xFFFFFFFF);
        texto.setTextSize(28);
        texto.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD | Typeface.ITALIC));
        texto.setShadowLayer(dp(ctx, 4), 0, dp(ctx, 2), 0x99000000);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        lp.leftMargin = dp(ctx, 16);
        lp.bottomMargin = dp(ctx, 16);
        cont.addView(texto, lp);
        prepararFoco(cont, accion);
        cont.setContentDescription("JUGAR");
        return cont;
    }

    static View crearChico(Context ctx, String titulo, int colorFondo, int icono, boolean textoNegro, Runnable accion) {
        FrameLayout cont = new FrameLayout(ctx);
        cont.setBackgroundColor(colorFondo);
        int colorTexto = textoNegro ? 0xFF000000 : 0xFFFFFFFF;
        ImageView iconoVista = new ImageView(ctx);
        iconoVista.setImageResource(icono);
        iconoVista.setColorFilter(colorTexto);
        int tamIcono = dp(ctx, 48);
        cont.addView(iconoVista, new FrameLayout.LayoutParams(tamIcono, tamIcono, Gravity.CENTER));
        TextView tituloVista = new TextView(ctx);
        tituloVista.setText(titulo.toUpperCase(java.util.Locale.getDefault()));
        tituloVista.setTextColor(colorTexto);
        tituloVista.setTextSize(19);
        tituloVista.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD | Typeface.ITALIC));
        FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        tLp.leftMargin = dp(ctx, 12);
        tLp.topMargin = dp(ctx, 12);
        cont.addView(tituloVista, tLp);
        prepararFoco(cont, accion);
        cont.setContentDescription(titulo);
        return cont;
    }

    private static void prepararFoco(FrameLayout cont, Runnable accion) {
        Context ctx = cont.getContext();
        cont.setFocusable(true);
        cont.setFocusableInTouchMode(true);
        cont.setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) cont.setDefaultFocusHighlightEnabled(false);
        GradientDrawable borde = new GradientDrawable();
        borde.setColor(0x00000000);
        borde.setStroke(dp(ctx, 3), 0x00000000);
        cont.setForeground(borde);
        cont.setOnClickListener(v -> { if (accion != null) accion.run(); });
        cont.setOnFocusChangeListener((v, foco) -> {
            GradientDrawable g = (GradientDrawable) v.getForeground();
            g.setStroke(dp(ctx, 3), foco ? 0xFFFFFFFF : 0x00000000);
            v.animate().scaleX(foco ? 1.04f : 1f).scaleY(foco ? 1.04f : 1f).setDuration(120).start();
            v.setElevation(foco ? dp(ctx, 8) : 0);
        });
    }

    private static int dp(Context ctx, float valor) { return Interfaz.dp(ctx, valor); }

    /** Grilla de la portada: JUGAR a la izquierda y 2×2 de cuadrados a la derecha. */
    static final class Grilla extends ViewGroup {
        private static final float ANCHO_JUGAR = .57f;
        private final int hueco;
        private int anchoGrilla, lado, anchoJugar, altoGrilla;

        Grilla(Context ctx) {
            super(ctx);
            hueco = dp(ctx, 12);
            setClipChildren(false);
            setClipToPadding(false);
        }

        @Override protected void onMeasure(int specAncho, int specAlto) {
            int ancho = MeasureSpec.getSize(specAncho);
            int alto = MeasureSpec.getSize(specAlto);
            // Proporción 57/43: si el alto manda, achicamos la grilla y la centramos.
            anchoGrilla = Math.max(2 * hueco + 2,
                    Math.min(ancho, Math.round((alto + hueco) / (1f - ANCHO_JUGAR))));
            lado = Math.max(1, Math.round((anchoGrilla * (1f - ANCHO_JUGAR) - 2 * hueco) / 2f));
            anchoJugar = Math.max(1, anchoGrilla - 2 * lado - 2 * hueco);
            altoGrilla = 2 * lado + hueco;
            for (int i = 0; i < getChildCount(); i++) {
                int w = i == 0 ? anchoJugar : lado;
                int h = i == 0 ? altoGrilla : lado;
                getChildAt(i).measure(
                        MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(ancho, alto);
        }

        @Override protected void onLayout(boolean cambiado, int izq, int arriba, int der, int abajo) {
            int y = Math.max(0, (abajo - arriba - altoGrilla) / 2);
            int x = Math.max(0, (der - izq - anchoGrilla) / 2);
            getChildAt(0).layout(x, y, x + anchoJugar, y + altoGrilla);
            int col = x + anchoJugar + hueco;
            getChildAt(1).layout(col, y, col + lado, y + lado);
            getChildAt(2).layout(col + lado + hueco, y, col + 2 * lado + hueco, y + lado);
            getChildAt(3).layout(col, y + lado + hueco, col + lado, y + 2 * lado + hueco);
            getChildAt(4).layout(col + lado + hueco, y + lado + hueco, col + 2 * lado + hueco, y + 2 * lado + hueco);
        }
    }
}
