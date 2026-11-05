package com.topspin4.recomp;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.input.InputManager;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Mando multitáctil y editor: coordenadas normalizadas, tamaño y opacidad. */
public final class TouchControllerView extends View implements InputManager.InputDeviceListener,
        Application.ActivityLifecycleCallbacks {
    private final SharedPreferences preferencias;
    private final boolean editando;
    private final List<Control> controles = new ArrayList<>();
    private final Paint pintura = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final InputManager input;
    private final UsbManager usb;
    private final Activity actividad;
    private boolean mandoFisico, pausado;
    private int seleccionado, arrastre = -1;
    private float opacidad, seguroIzq, seguroDer, seguroArriba, seguroAbajo;
    private final BroadcastReceiver cambiosUsb = new BroadcastReceiver() {
        @Override public void onReceive(Context ctx, Intent intent) {
            UsbDevice quitado = UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction())
                    ? intent.getParcelableExtra(UsbManager.EXTRA_DEVICE) : null;
            revisarMandos(quitado);
        }
    };

    TouchControllerView(Context ctx, boolean editando) {
        super(ctx);
        this.editando = editando;
        preferencias = ctx.getSharedPreferences("topspin4_controles", Context.MODE_PRIVATE);
        input = (InputManager) ctx.getSystemService(Context.INPUT_SERVICE);
        usb = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
        Context base = ctx;
        while (base instanceof ContextWrapper && !(base instanceof Activity)) {
            base = ((ContextWrapper) base).getBaseContext();
        }
        actividad = base instanceof Activity ? (Activity) base : null;
        setContentDescription(editando ? "Vista previa de controles. Arrastrá un control o usá Ajustar." : "Mando táctil de tenis");
        setFocusable(editando);
        restaurar();
        cargar();
    }

    void restaurar() {
        controles.clear();
        controles.add(new Control("stick", "L", .16f, .72f, 0, 1));
        controles.add(new Control("a", "A", .84f, .81f, 1 << 0, 0));
        controles.add(new Control("b", "B", .92f, .65f, 1 << 1, 0));
        controles.add(new Control("x", "X", .76f, .65f, 1 << 2, 0));
        controles.add(new Control("y", "Y", .84f, .49f, 1 << 3, 0));
        controles.add(new Control("lt", "LT", .08f, .20f, 0, 2));
        controles.add(new Control("rt", "RT", .92f, .20f, 0, 3));
        controles.add(new Control("lb", "LB", .22f, .20f, 1 << 9, 4));
        controles.add(new Control("rb", "RB", .78f, .20f, 1 << 10, 4));
        controles.add(new Control("back", "Back", .44f, .88f, 1 << 4, 4));
        controles.add(new Control("start", "Start", .56f, .88f, 1 << 6, 4));
        opacidad = .75f;
        seleccionado = 0;
        invalidate();
    }

    private void cargar() {
        for (Control c : controles) {
            c.x = limitar(preferencias.getFloat(c.id + "_x", c.x), .02f, .98f);
            c.y = limitar(preferencias.getFloat(c.id + "_y", c.y), .02f, .98f);
            c.escala = limitar(preferencias.getFloat(c.id + "_s", 1), .65f, 1.7f);
        }
        opacidad = limitar(preferencias.getFloat("opacidad", .75f), .25f, 1);
    }

    void guardar() throws IOException {
        SharedPreferences.Editor e = preferencias.edit();
        for (Control c : controles) e.putFloat(c.id + "_x", c.x).putFloat(c.id + "_y", c.y).putFloat(c.id + "_s", c.escala);
        if (!e.putFloat("opacidad", opacidad).commit()) throw new IOException("No se pudo guardar la distribución.");
    }

    String[] nombres() {
        String[] nombres = new String[controles.size()];
        for (int i = 0; i < nombres.length; i++) nombres[i] = controles.get(i).texto;
        return nombres;
    }
    int seleccionado() { return seleccionado; }
    void seleccionar(int i) { seleccionado = Math.max(0, Math.min(controles.size() - 1, i)); invalidate(); }
    void mover(float x, float y) {
        Control c = controles.get(seleccionado);
        c.x = limitar(c.x + x, .02f, .98f);
        c.y = limitar(c.y + y, .02f, .98f);
        invalidate();
    }
    float escala() { return controles.get(seleccionado).escala; }
    void escala(float valor) { controles.get(seleccionado).escala = limitar(valor, .65f, 1.7f); invalidate(); }
    float opacidad() { return opacidad; }
    void opacidad(float valor) { opacidad = limitar(valor, .25f, 1); invalidate(); }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
            seguroIzq = insets.getDisplayCutout().getSafeInsetLeft();
            seguroDer = insets.getDisplayCutout().getSafeInsetRight();
            seguroArriba = insets.getDisplayCutout().getSafeInsetTop();
            seguroAbajo = insets.getDisplayCutout().getSafeInsetBottom();
        }
        invalidate();
        return insets;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!editando && mandoFisico) return;
        for (int i = 0; i < controles.size(); i++) {
            Control c = controles.get(i);
            limites(c);
            pintura.setStyle(Paint.Style.FILL);
            pintura.setColor(c.pulsado ? 0xDD8FAF53 : 0xAA101511);
            pintura.setAlpha(Math.round(pintura.getAlpha() * opacidad));
            dibujarForma(canvas, c);
            pintura.setStyle(Paint.Style.STROKE);
            pintura.setStrokeWidth(Interfaz.dp(getContext(), editando && i == seleccionado ? 3 : 1.5f));
            pintura.setColor(editando && i == seleccionado ? Interfaz.ACENTO : 0xDDE5EDDF);
            pintura.setAlpha(Math.round(pintura.getAlpha() * opacidad));
            dibujarForma(canvas, c);
            pintura.setStyle(Paint.Style.FILL);
            pintura.setTextAlign(Paint.Align.CENTER);
            pintura.setTextSize(Interfaz.dp(getContext(), c.tipo == 1 ? 16 : 18));
            pintura.setColor(Interfaz.TEXTO);
            pintura.setAlpha(Math.round(255 * opacidad));
            canvas.drawText(c.texto, rect.centerX(), rect.centerY() - (pintura.ascent() + pintura.descent()) / 2, pintura);
            if (c.tipo == 1) {
                pintura.setColor(0xCCCBD9C2);
                pintura.setAlpha(Math.round(pintura.getAlpha() * opacidad));
                canvas.drawCircle(rect.centerX() + c.lx * rect.width() * .3f,
                        rect.centerY() + c.ly * rect.height() * .3f, rect.width() * .18f, pintura);
            }
        }
    }

    private void dibujarForma(Canvas canvas, Control c) {
        if (c.tipo <= 1) canvas.drawOval(rect, pintura);
        else canvas.drawRoundRect(rect, Interfaz.dp(getContext(), 12), Interfaz.dp(getContext(), 12), pintura);
    }

    private void limites(Control c) {
        float unidad = Math.min(getWidth() / 16f, getHeight() / 9f);
        float r = c.tipo == 1 ? Math.max(Interfaz.dp(getContext(), 40), unidad * .85f * c.escala)
                : Math.max(Interfaz.dp(getContext(), 24), unidad * .5f * c.escala);
        float rx = c.tipo > 1 ? r * 1.5f : r;
        float x = limitar(c.x * getWidth(), seguroIzq + rx + 4, getWidth() - seguroDer - rx - 4);
        float y = limitar(c.y * getHeight(), seguroArriba + r + 4, getHeight() - seguroAbajo - r - 4);
        rect.set(x - rx, y - r, x + rx, y + r);
    }

    private Control tocar(float x, float y) {
        for (int i = controles.size() - 1; i >= 0; i--) {
            Control c = controles.get(i);
            limites(c);
            if (rect.contains(x, y)) return c;
        }
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent evento) {
        if (!editando && (mandoFisico || pausado || !hasWindowFocus())) return false;
        int accion = evento.getActionMasked(), i = evento.getActionIndex(), id = evento.getPointerId(i);
        if (accion == MotionEvent.ACTION_DOWN || accion == MotionEvent.ACTION_POINTER_DOWN) {
            Control c = tocar(evento.getX(i), evento.getY(i));
            if (editando) {
                if (arrastre == -1 && c != null) {
                    seleccionado = controles.indexOf(c);
                    arrastre = id;
                }
            } else if (c != null && c.dedo == -1) {
                c.dedo = id;
                actualizar(c, evento.getX(i), evento.getY(i));
            }
        } else if (accion == MotionEvent.ACTION_MOVE) {
            if (editando && arrastre != -1) {
                int dedo = evento.findPointerIndex(arrastre);
                if (dedo >= 0) {
                    Control c = controles.get(seleccionado);
                    c.x = limitar(evento.getX(dedo) / getWidth(), .02f, .98f);
                    c.y = limitar(evento.getY(dedo) / getHeight(), .02f, .98f);
                }
            } else if (!editando) {
                for (Control c : controles) {
                    int dedo = c.dedo == -1 ? -1 : evento.findPointerIndex(c.dedo);
                    if (dedo >= 0) actualizar(c, evento.getX(dedo), evento.getY(dedo));
                }
            }
        } else if (accion == MotionEvent.ACTION_UP || accion == MotionEvent.ACTION_POINTER_UP) {
            for (Control c : controles) if (c.dedo == id) c.soltar();
            if (arrastre == id) arrastre = -1;
            if (accion == MotionEvent.ACTION_UP) performClick();
        } else if (accion == MotionEvent.ACTION_CANCEL) {
            clearInput();
            return true;
        }
        enviar();
        invalidate();
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    private void actualizar(Control c, float x, float y) {
        limites(c);
        c.pulsado = c.tipo == 1 || rect.contains(x, y);
        if (c.tipo == 1) {
            float dx = (x - rect.centerX()) / (rect.width() / 2);
            float dy = (y - rect.centerY()) / (rect.height() / 2);
            float largo = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
            c.lx = Math.abs(dx / largo) < .08f ? 0 : dx / largo;
            c.ly = Math.abs(dy / largo) < .08f ? 0 : dy / largo;
        }
    }

    public void clearInput() {
        for (Control c : controles) c.soltar();
        arrastre = -1;
        enviar();
        invalidate();
    }

    public void disconnect() {
        for (Control c : controles) c.soltar();
        arrastre = -1;
        if (!editando) TouchControllerBridge.reiniciar();
        invalidate();
    }

    private void enviar() {
        if (editando) return;
        if (mandoFisico || pausado || !isShown() || getWindowVisibility() != VISIBLE || !hasWindowFocus()) {
            TouchControllerBridge.reiniciar();
            return;
        }
        int botones = 0;
        float lx = 0, ly = 0, lt = 0, rt = 0;
        for (Control c : controles) {
            if (!c.pulsado) continue;
            botones |= c.mascara;
            if (c.tipo == 1) { lx = c.lx; ly = c.ly; }
            if (c.tipo == 2) lt = 1;
            if (c.tipo == 3) rt = 1;
        }
        TouchControllerBridge.enviar(botones, lx, ly, lt, rt);
    }

    static boolean esFuenteDeMando(int fuentes) {
        return (fuentes & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (fuentes & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    void revisarMandos() { revisarMandos(null); }

    private void revisarMandos(UsbDevice quitado) {
        if (editando) return;
        boolean conectado = false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && !d.isVirtual() && esFuenteDeMando(d.getSources())) conectado = true;
        }
        // SDL HIDAPI puede tomar un USB y quitarlo de InputDevice, incluido DualShock 4.
        if (usb != null) for (UsbDevice d : usb.getDeviceList().values()) {
            if (d.equals(quitado)) continue;
            boolean sony = d.getVendorId() == 0x054C
                    && (d.getProductId() == 0x05C4 || d.getProductId() == 0x09CC || d.getProductId() == 0x0BA0);
            for (int i = 0; i < d.getInterfaceCount(); i++) {
                UsbInterface u = d.getInterface(i);
                boolean xbox = u.getInterfaceClass() == UsbConstants.USB_CLASS_VENDOR_SPEC
                        && ((u.getInterfaceSubclass() == 71 && u.getInterfaceProtocol() == 208)
                        || (u.getInterfaceSubclass() == 93 && (u.getInterfaceProtocol() == 1 || u.getInterfaceProtocol() == 129)));
                if (sony || xbox) conectado = true;
            }
        }
        if (mandoFisico != conectado) {
            mandoFisico = conectado;
            clearInput();
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!editando) {
            if (actividad != null) actividad.getApplication().registerActivityLifecycleCallbacks(this);
            if (input != null) input.registerInputDeviceListener(this, null);
            IntentFilter filtro = new IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED);
            filtro.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
            if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(cambiosUsb, filtro, Context.RECEIVER_EXPORTED);
            else getContext().registerReceiver(cambiosUsb, filtro);
            revisarMandos();
            enviar();
        }
        requestApplyInsets();
    }

    @Override protected void onDetachedFromWindow() {
        disconnect();
        if (!editando) {
            if (actividad != null) actividad.getApplication().unregisterActivityLifecycleCallbacks(this);
            if (input != null) input.unregisterInputDeviceListener(this);
            getContext().unregisterReceiver(cambiosUsb);
        }
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View vista, int visibilidad) {
        super.onVisibilityChanged(vista, visibilidad);
        if (controles == null) return;
        if (visibilidad != VISIBLE) disconnect();
        else enviar();
    }

    @Override protected void onWindowVisibilityChanged(int visibilidad) {
        super.onWindowVisibilityChanged(visibilidad);
        if (controles == null) return;
        if (visibilidad != VISIBLE) disconnect();
        else enviar();
    }

    @Override public void onWindowFocusChanged(boolean conFoco) {
        super.onWindowFocusChanged(conFoco);
        if (!conFoco) disconnect();
        else enviar();
    }

    @Override public void onActivityPaused(Activity actual) {
        if (actual != actividad) return;
        pausado = true;
        disconnect();
    }

    @Override public void onActivityResumed(Activity actual) {
        if (actual != actividad) return;
        pausado = false;
        enviar();
    }

    @Override public void onActivityCreated(Activity actual, Bundle estado) {}
    @Override public void onActivityStarted(Activity actual) {}
    @Override public void onActivityStopped(Activity actual) {}
    @Override public void onActivitySaveInstanceState(Activity actual, Bundle estado) {}
    @Override public void onActivityDestroyed(Activity actual) {}

    @Override public void onInputDeviceAdded(int id) { revisarMandos(); }
    @Override public void onInputDeviceChanged(int id) { revisarMandos(); }
    @Override public void onInputDeviceRemoved(int id) { revisarMandos(); }

    private static float limitar(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }

    private static final class Control {
        final String id, texto;
        final int mascara, tipo;
        float x, y, escala = 1, lx, ly;
        int dedo = -1;
        boolean pulsado;

        Control(String id, String texto, float x, float y, int mascara, int tipo) {
            this.id = id; this.texto = texto; this.x = x; this.y = y; this.mascara = mascara; this.tipo = tipo;
        }
        void soltar() { dedo = -1; pulsado = false; lx = ly = 0; }
    }
}
