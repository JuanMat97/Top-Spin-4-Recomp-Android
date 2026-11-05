package com.topspin4.recomp;

import android.util.Log;

/** Contrato JNI del mando virtual; las máscaras son índices SDL_GamepadButton. */
public final class TouchControllerBridge {
    private static boolean disponible = true;

    private TouchControllerBridge() {}

    // buttons=-1 desconecta el mando virtual. Ejes SDL: Y positivo hacia abajo.
    // Sticks: [-1,1]. Gatillos: [0,1]. El C++ registra este estado en Xenos.
    public static native void setState(int buttons, float leftX, float leftY,
                                       float rightX, float rightY,
                                       float leftTrigger, float rightTrigger);

    public static native void resetState();

    static void reiniciar() {
        if (!disponible) return;
        try {
            resetState();
        } catch (UnsatisfiedLinkError e) {
            disponible = false;
            Log.e("TopSpin4", "No se encontró el puente JNI del mando táctil", e);
        }
    }

    static void enviar(int buttons, float lx, float ly, float lt, float rt) {
        if (!disponible) return;
        try {
            setState(buttons, lx, ly, 0, 0, lt, rt);
        } catch (UnsatisfiedLinkError e) {
            disponible = false;
            Log.e("TopSpin4", "No se encontró el puente JNI del mando táctil", e);
        }
    }
}
