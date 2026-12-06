package com.topspin4.recomp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SetupActivity extends Activity {
    private static final int PEDIR_ISO = 1, PEDIR_TU1 = 2, PEDIR_DRIVER = 3, PEDIR_EXPORTAR = 4, PEDIR_IMPORTAR = 5, PEDIR_LOG = 6;
    private final ExecutorService trabajo = Executors.newSingleThreadExecutor();
    private Ajustes ajustes;
    private LinearLayout contenido;
    private int seccion;
    private boolean ocupado, tuLista, jugarYaPendiente, principal = true;
    // Pruebas de rendimiento por adb: am start ... --ez jugar_ya true --esa cvars_extra "--a=1,--b=2".
    private String[] cvarsExtra;
    private String aviso = "Elegí tu ISO y la actualización TU1 para preparar la cancha.";
    private static final String[] SECCIONES = {"Jugar", "Ajustes", "Partidas", "Controles", "Driver (Turnip)"};

    @Override protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        ajustes = new Ajustes(this);
        seccion = estado == null ? 0 : estado.getInt("seccion", 0);
        principal = estado == null ? true : estado.getBoolean("principal", true);
        jugarYaPendiente = estado == null
                ? getIntent().getBooleanExtra("jugar_ya", false)
                : estado.getBoolean("jugar_ya_pendiente", false);
        if (estado == null && jugarYaPendiente) cvarsExtra = getIntent().getStringArrayExtra("cvars_extra");
        getIntent().removeExtra("jugar_ya");
        getIntent().removeExtra("cvars_extra");
        dibujar();
        ejecutar("Verificando la actualización instalada…", () -> {
            File carpeta = new File(getFilesDir(), "updatedata");
            Archivos.recuperar(carpeta);
            if (!carpeta.isDirectory()) return "Elegí la ISO y la TU1 para empezar.";
            TitleUpdate1.validar(carpeta);
            tuLista = true;
            return "Title Update 1 verificada. Lista para jugar.";
        });
    }

    @Override protected void onSaveInstanceState(Bundle estado) {
        estado.putInt("seccion", seccion);
        estado.putBoolean("principal", principal);
        estado.putBoolean("jugar_ya_pendiente", jugarYaPendiente);
        super.onSaveInstanceState(estado);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        dibujar();
    }

    private void dibujar() {
        if (principal) dibujarMosaicos();
        else dibujarSeccion();
    }

    private void dibujarMosaicos() {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setClipChildren(false);
        raiz.addView(new FondoPizarra(this), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClipChildren(false);
        panel.setOnApplyWindowInsetsListener((v, insets) -> {
            int izquierda = insets.getSystemWindowInsetLeft(), derecha = insets.getSystemWindowInsetRight();
            if (android.os.Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                izquierda = Math.max(izquierda, insets.getDisplayCutout().getSafeInsetLeft());
                derecha = Math.max(derecha, insets.getDisplayCutout().getSafeInsetRight());
            }
            v.setPadding(dp(24) + izquierda, dp(16) + insets.getSystemWindowInsetTop(),
                    dp(24) + derecha, dp(16) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        SpannableString tituloTexto = new SpannableString("TOP SPIN 4");
        int idx4 = tituloTexto.toString().indexOf("4");
        if (idx4 >= 0) tituloTexto.setSpan(new ForegroundColorSpan(Interfaz.LIMA), idx4, idx4 + 1, 0);
        TextView titulo = new TextView(this);
        titulo.setText(tituloTexto);
        titulo.setTextColor(0xFFFFFFFF);
        titulo.setTextSize(44);
        titulo.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD | Typeface.ITALIC));
        if (android.os.Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        panel.addView(titulo);
        Mosaico.Grilla grilla = new Mosaico.Grilla(this);
        View jugar = Mosaico.crearJugar(this, this::accionJugar);
        View ajustesM = Mosaico.crearChico(this, "AJUSTES", Interfaz.MARINO, R.drawable.ic_engranaje, false, () -> abrir(1));
        View partidasM = Mosaico.crearChico(this, "PARTIDAS", Interfaz.VERDE, R.drawable.ic_raquetas, false, () -> abrir(2));
        View controlesM = Mosaico.crearChico(this, "CONTROLES", Interfaz.LIMA, R.drawable.ic_mando, true, () -> abrir(3));
        View driverM = Mosaico.crearChico(this, "DRIVER", Interfaz.MARINO, R.drawable.ic_velocimetro, false, () -> abrir(4));
        grilla.addView(jugar);
        grilla.addView(ajustesM);
        grilla.addView(partidasM);
        grilla.addView(controlesM);
        grilla.addView(driverM);
        LinearLayout.LayoutParams lpGrilla = new LinearLayout.LayoutParams(-1, 0, 1);
        lpGrilla.topMargin = dp(16);
        panel.addView(grilla, lpGrilla);
        TextView estado = Interfaz.texto(this, aviso, 13, Interfaz.SECUNDARIO);
        estado.setPadding(0, dp(8), 0, 0);
        estado.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(estado);
        raiz.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);
        raiz.requestApplyInsets();
        // Recorrido del mando: JUGAR ↔ columna 2×2, sin cruzarse.
        jugar.setId(View.generateViewId());
        ajustesM.setId(View.generateViewId());
        partidasM.setId(View.generateViewId());
        controlesM.setId(View.generateViewId());
        driverM.setId(View.generateViewId());
        jugar.setNextFocusRightId(ajustesM.getId());
        jugar.setNextFocusLeftId(jugar.getId());
        jugar.setNextFocusDownId(controlesM.getId());
        jugar.setNextFocusUpId(jugar.getId());
        ajustesM.setNextFocusLeftId(jugar.getId());
        ajustesM.setNextFocusRightId(partidasM.getId());
        ajustesM.setNextFocusDownId(controlesM.getId());
        ajustesM.setNextFocusUpId(jugar.getId());
        partidasM.setNextFocusLeftId(ajustesM.getId());
        partidasM.setNextFocusRightId(partidasM.getId());
        partidasM.setNextFocusDownId(driverM.getId());
        partidasM.setNextFocusUpId(jugar.getId());
        controlesM.setNextFocusLeftId(jugar.getId());
        controlesM.setNextFocusRightId(driverM.getId());
        controlesM.setNextFocusUpId(ajustesM.getId());
        controlesM.setNextFocusDownId(controlesM.getId());
        driverM.setNextFocusLeftId(controlesM.getId());
        driverM.setNextFocusRightId(driverM.getId());
        driverM.setNextFocusUpId(partidasM.getId());
        driverM.setNextFocusDownId(driverM.getId());
        jugar.post(jugar::requestFocus);
    }

    private void abrir(int opcion) {
        seccion = opcion;
        principal = false;
        dibujar();
    }

    private void accionJugar() {
        if (!ocupado && tuLista && !ajustes.iso().isEmpty()) jugar();
        else abrir(0);
    }

    private void dibujarSeccion() {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setClipChildren(false);
        raiz.addView(new FondoPizarra(this), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setOnApplyWindowInsetsListener((v, insets) -> {
            int izquierda = insets.getSystemWindowInsetLeft(), derecha = insets.getSystemWindowInsetRight();
            if (android.os.Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                izquierda = Math.max(izquierda, insets.getDisplayCutout().getSafeInsetLeft());
                derecha = Math.max(derecha, insets.getDisplayCutout().getSafeInsetRight());
            }
            v.setPadding(dp(24) + izquierda, dp(16) + insets.getSystemWindowInsetTop(),
                    dp(24) + derecha, dp(16) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        Button botonVolver = Interfaz.boton(this, "Volver", false, this::volver);
        panel.addView(botonVolver);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        contenido = Interfaz.columna(this);
        contenido.setPadding(0, dp(8), 0, dp(16));
        scroll.addView(contenido);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        raiz.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);
        raiz.requestApplyInsets();
        titulo(SECCIONES[seccion]);
        TextView estado = ayuda(aviso);
        estado.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if (seccion == 0) pantallaJugar();
        else if (seccion == 1) pantallaAjustes();
        else if (seccion == 2) pantallaPartidas();
        else if (seccion == 3) pantallaControles();
        else pantallaDriver();
    }

    private void pantallaJugar() {
        tarjeta("01  /  DISCO", ajustes.nombreIso());
        accion("Elegir ISO", false, () -> elegir(PEDIR_ISO));
        tarjeta("02  /  ACTUALIZACIÓN", tuLista ? "Title Update 1 · SHA-256 verificado" : "Title Update 1 pendiente");
        ayuda(TitleUpdate1.ARCHIVO);
        accion(tuLista ? "Reemplazar TU1" : "Importar TU1", false, () -> elegir(PEDIR_TU1));
        Button jugar = accion("Jugar", true, this::jugar);
        Interfaz.habilitar(jugar, !ocupado && tuLista && !ajustes.iso().isEmpty());
        ayuda("La ISO se lee desde su ubicación. Necesitás mantener el archivo disponible en el dispositivo.");
    }

    private void pantallaAjustes() {
        opciones("Resolución interna", new String[]{"Nativa (" + Ajustes.pantallaReal(this) + ")", "720p", "1080p", "1440p"}, new int[]{0, 720, 1080, 1440}, ajustes.resolucion(), ajustes::resolucion);
        opciones("Pantalla", new String[]{"Completa (sin estirar)", "16:9 (original)"}, new int[]{0, 1}, ajustes.pantalla(), ajustes::pantalla);
        opciones("Resolución de salida", new String[]{"720p", "1080p", "1440p"},
                new int[]{720, 1080, 1440}, ajustes.salida(), ajustes::salida);
        opciones("Escalado", new String[]{"FSR 1", "CAS", "Bilineal"},
                new int[]{0, 1, 2}, ajustes.escalado(), ajustes::escalado);
        opciones("MSAA", new String[]{"Apagado", "2×", "4×"}, new int[]{0, 2, 4}, ajustes.msaa(), ajustes::msaa);
        opciones("Idioma del juego", new String[]{"Español", "English", "Français", "Deutsch", "Italiano"},
                new int[]{5, 1, 4, 3, 6}, ajustes.idioma(), ajustes::idioma);
        Switch vsync = new Switch(this);
        vsync.setText("Sincronización vertical (vsync)");
        vsync.setTextColor(Interfaz.TEXTO);
        vsync.setMinHeight(dp(52));
        vsync.setChecked(ajustes.vsync());
        vsync.setEnabled(!ocupado);
        vsync.setOnCheckedChangeListener((boton, valor) -> {
            try { ajustes.vsync(valor); }
            catch (IOException e) { error(e); }
        });
        agregar(vsync);
        Switch desbloquear = new Switch(this);
        desbloquear.setText("Desbloquear todo (jugadores, ropa, raquetas, canchas)");
        desbloquear.setTextColor(Interfaz.TEXTO);
        desbloquear.setMinHeight(dp(52));
        desbloquear.setChecked(ajustes.desbloquearTodo());
        desbloquear.setEnabled(!ocupado);
        desbloquear.setOnCheckedChangeListener((boton, valor) -> {
            try { ajustes.desbloquearTodo(valor); }
            catch (IOException e) { error(e); }
        });
        agregar(desbloquear);
        Switch contador = new Switch(this);
        contador.setText("Contador de FPS en pantalla");
        contador.setTextColor(Interfaz.TEXTO);
        contador.setMinHeight(dp(52));
        contador.setChecked(ajustes.contadorFps());
        contador.setEnabled(!ocupado);
        contador.setOnCheckedChangeListener((boton, valor) -> {
            try { ajustes.contadorFps(valor); }
            catch (IOException e) { error(e); }
        });
        agregar(contador);
        Switch afinidad = new Switch(this);
        afinidad.setText("Fijar hilos a núcleos de alto rendimiento");
        afinidad.setTextColor(Interfaz.TEXTO);
        afinidad.setMinHeight(dp(52));
        afinidad.setChecked(ajustes.fijarHilos());
        afinidad.setEnabled(!ocupado);
        afinidad.setOnCheckedChangeListener((boton, valor) -> {
            try { ajustes.fijarHilos(valor); }
            catch (IOException e) { error(e); }
        });
        agregar(afinidad);
        Switch compatible = new Switch(this);
        compatible.setText("Modo compatible (GPU que no son Adreno 740: probá esto si ves pantalla negra)");
        compatible.setTextColor(Interfaz.TEXTO);
        compatible.setMinHeight(dp(52));
        compatible.setChecked(ajustes.compatible());
        compatible.setEnabled(!ocupado);
        compatible.setOnCheckedChangeListener((boton, valor) -> {
            try { ajustes.compatible(valor); }
            catch (IOException e) { error(e); }
        });
        agregar(compatible);
        ayuda("Los cambios se aplican al iniciar la próxima partida. La pantalla usa su mayor tasa disponible.");
        accion("Exportar log", true, () -> {
            Intent selector = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            selector.addCategory(Intent.CATEGORY_OPENABLE);
            selector.setType("text/plain");
            selector.putExtra(Intent.EXTRA_TITLE, "topspin4-log.txt");
            startActivityForResult(selector, PEDIR_LOG);
        });
    }

    private void pantallaPartidas() {
        tarjeta("RESPALDO", "Tus partidas, perfiles y ajustes del juego (files/userdata)");
        accion("Exportar partidas (ZIP)", true, () -> {
            Intent selector = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            selector.addCategory(Intent.CATEGORY_OPENABLE);
            selector.setType("application/zip");
            selector.putExtra(Intent.EXTRA_TITLE, "topspin4-partidas-" +
                    new java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(new java.util.Date()) + ".zip");
            startActivityForResult(selector, PEDIR_EXPORTAR);
        });
        accion("Importar partidas (ZIP)", false, () -> {
            new AlertDialog.Builder(this)
                    .setMessage("Importar reemplaza las partidas actuales. ¿Seguir?")
                    .setPositiveButton("Importar", (d, w) -> elegir(PEDIR_IMPORTAR))
                    .setNegativeButton("Cancelar", null)
                    .show();
        });
        ayuda("Exportá antes de desinstalar o de cambiar de teléfono. Importar reemplaza las partidas de este teléfono.");
    }

    private void pantallaControles() {
        tarjeta("MANDO TÁCTIL", "Stick izquierdo · A / B / X / Y · LT / RT · LB / RB · Start / Back");
        ayuda("Mové al jugador con el stick. Los botones conservan la distribución de Xbox 360 para elegir tus golpes.");
        accion("Editar controles", true, () -> startActivity(new Intent(this, EditorTactilActivity.class)));
        tarjeta("MANDO FÍSICO", "USB o Bluetooth · DualShock 4 incluido");
        ayuda("El overlay se oculta al conectar un mando y vuelve al desconectarlo. El editor siempre muestra los controles.");
    }

    private void pantallaDriver() {
        Drivers driver = null;
        try { driver = Drivers.actual(this); }
        catch (IOException e) { ayuda("Driver importado inválido: " + e.getMessage()); }
        tarjeta("VULKAN", ajustes.turnip() && driver != null ? driver.nombre : "Driver del sistema");
        ayuda("Importá un ZIP de driver compatible con tu GPU que incluya meta.json y su biblioteca arm64-v8a.");
        final Drivers disponible = driver;
        opciones("Driver activo", disponible == null ? new String[]{"Sistema"} : new String[]{"Sistema", disponible.nombre},
                disponible == null ? new int[]{0} : new int[]{0, 1}, ajustes.turnip() ? 1 : 0,
                valor -> ajustes.turnip(valor == 1));
        accion("Importar ZIP de Turnip", true, () -> elegir(PEDIR_DRIVER));
    }

    private void elegir(int peticion) {
        Intent selector = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        selector.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(selector, peticion);
    }

    @Override protected void onActivityResult(int peticion, int resultado, Intent datos) {
        super.onActivityResult(peticion, resultado, datos);
        if (resultado != RESULT_OK || datos == null || datos.getData() == null) return;
        Uri uri = datos.getData();
        if (peticion == PEDIR_ISO) {
            ejecutar("Comprobando el permiso de lectura de la ISO…", () -> {
                if (!"content".equals(uri.getScheme())) throw new IOException("Elegí la ISO con el selector de archivos.");
                if ((datos.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) throw new IOException("El proveedor no concedió lectura de la ISO.");
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException e) {
                    throw new IOException("No se pudo conservar el permiso de la ISO. Elegí un archivo local desde el selector del sistema.", e);
                }
                try (ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(uri, "r")) {
                    if (fd == null) throw new IOException("No se pudo abrir la ISO. Elegí un archivo disponible sin conexión.");
                    if (fd.getStatSize() <= 0) throw new IOException("La ISO tiene que ser un archivo guardado en el teléfono, no un flujo: copiala al almacenamiento y elegila de nuevo.");
                }
                ajustes.iso(uri.toString(), nombreDe(uri));
                return "ISO seleccionada. Se usará sin copiarla.";
            });
        } else if (peticion == PEDIR_TU1) {
            ejecutar("Extrayendo y verificando Title Update 1…", () -> {
                File paquete = File.createTempFile("tu1-", ".stfs", getCacheDir());
                File nueva = new File(getFilesDir(), "updatedata.nueva");
                try {
                    Archivos.borrar(nueva);
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        Archivos.copiar(in, paquete, TitleUpdate1.MAX_BYTES);
                    }
                    TitleUpdate1.extraer(paquete, nueva);
                    TitleUpdate1.validar(nueva);
                    Archivos.instalar(nueva, new File(getFilesDir(), "updatedata"));
                    tuLista = true;
                    return "Title Update 1 instalada. Los tres parches tienen el SHA-256 esperado.";
                } finally {
                    Archivos.borrar(paquete);
                    Archivos.borrar(nueva);
                }
            });
        } else if (peticion == PEDIR_DRIVER) {
            ejecutar("Importando el driver…", () -> {
                Drivers driver = Drivers.importar(this, uri);
                ajustes.turnip(true);
                return "Driver importado: " + driver.nombre;
            });
        } else if (peticion == PEDIR_EXPORTAR) {
            ejecutar("Exportando partidas…", () -> {
                int n = Respaldo.exportar(this, uri);
                return "Partidas exportadas: " + n + " archivos.";
            });
        } else if (peticion == PEDIR_IMPORTAR) {
            ejecutar("Importando partidas…", () -> {
                int n = Respaldo.importar(this, uri);
                return "Partidas importadas: " + n + " archivos.";
            });
        } else if (peticion == PEDIR_LOG) {
            trabajo.execute(() -> {
                try {
                    exportarLog(uri);
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed())
                            android.widget.Toast.makeText(this, "Log exportado.", android.widget.Toast.LENGTH_SHORT).show();
                    });
                } catch (Exception e) {
                    String detalle = e.getMessage() == null ? "No se pudo exportar el log." : "No se pudo exportar el log: " + e.getMessage();
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed())
                            android.widget.Toast.makeText(this, detalle, android.widget.Toast.LENGTH_LONG).show();
                    });
                }
            });
        }
    }

    private void jugar() {
        if (BuildConfig.SIN_NATIVO) {
            new AlertDialog.Builder(this).setTitle("APK de verificación Java")
                    .setMessage("Esta compilación permite configurar la app. Para jugar, instalá el APK compilado con el motor Xenos.")
                    .setPositiveButton("Entendido", null).show();
            return;
        }
        ejecutar("Verificando los archivos antes de jugar…", () -> {
            TitleUpdate1.validar(new File(getFilesDir(), "updatedata"));
            Uri iso = Uri.parse(ajustes.iso());
            try (ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(iso, "r")) {
                if (fd == null) throw new IOException("La ISO no está disponible. Volvé a elegirla.");
            }
            Intent juego = new Intent(this, GameActivity.class);
            juego.putExtra(GameActivity.EXTRA_ISO, iso.toString());
            java.util.List<String> argumentos = ajustes.argumentos(this);
            if (cvarsExtra != null) {
                for (String c : cvarsExtra) {
                    if (!c.startsWith("--")) continue;
                    // CLI11 rechaza un cvar repetido: el extra reemplaza al de los ajustes.
                    String nombre = c.contains("=") ? c.substring(0, c.indexOf('=') + 1) : c;
                    argumentos.removeIf(a -> a.equals(c) || a.startsWith(nombre));
                    argumentos.add(c);
                }
                cvarsExtra = null;
            }
            juego.putExtra(GameActivity.EXTRA_ARGUMENTOS, argumentos.toArray(new String[0]));
            runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) startActivity(juego); });
            return "Lista para jugar.";
        });
    }

    private void exportarLog(Uri uri) throws IOException {
        try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new IOException("No se pudo abrir el destino.");
            int restante = 8 * 1024 * 1024;
            StringBuilder cab = new StringBuilder();
            cab.append("Fabricante: ").append(android.os.Build.MANUFACTURER).append('\n');
            cab.append("Modelo: ").append(android.os.Build.MODEL).append('\n');
            if (android.os.Build.VERSION.SDK_INT >= 31) cab.append("SOC: ").append(android.os.Build.SOC_MODEL).append('\n');
            cab.append("Android: ").append(android.os.Build.VERSION.RELEASE).append('\n');
            cab.append("App: ").append(BuildConfig.VERSION_NAME).append("\n\n");
            restante = escribirTexto(os, cab.toString(), restante);

            File ultimo = logMasReciente();
            if (ultimo == null) {
                restante = escribirTexto(os, "No se encontró archivo de log del juego.\n\n", restante);
            } else {
                restante = escribirTexto(os, "=== " + ultimo.getName() + " ===\n", restante);
                try (InputStream in = new java.io.FileInputStream(ultimo)) {
                    restante = copiarConTope(in, os, restante);
                }
                restante = escribirTexto(os, "\n", restante);
            }

            if (restante <= 0) return;
            restante = escribirTexto(os, "=== logcat ===\n", restante);
            if (restante <= 0) return;
            Process proc;
            try {
                proc = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-v", "threadtime"});
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "error" : e.getMessage();
                escribirTexto(os, "No se pudo leer logcat: " + msg + "\n", restante);
                return;
            }
            try (InputStream in = proc.getInputStream()) {
                copiarConTope(in, os, restante);
            } finally {
                proc.destroy();
            }
        }
    }

    private File logMasReciente() {
        File logs = new File(getFilesDir(), "logs");
        File[] archivos = logs.isDirectory() ? logs.listFiles() : null;
        if (archivos == null) return null;
        File ultimo = null;
        for (File f : archivos) {
            if (f.isFile() && (ultimo == null || f.lastModified() > ultimo.lastModified())) ultimo = f;
        }
        return ultimo;
    }

    private static int escribirTexto(java.io.OutputStream os, String texto, int restante) throws IOException {
        if (restante <= 0) return 0;
        byte[] datos = texto.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int n = Math.min(datos.length, restante);
        if (n > 0) os.write(datos, 0, n);
        return restante - n;
    }

    private static int copiarConTope(InputStream in, java.io.OutputStream os, int restante) throws IOException {
        if (restante <= 0) return 0;
        byte[] buf = new byte[8192];
        int r;
        while (restante > 0 && (r = in.read(buf, 0, Math.min(buf.length, restante))) != -1) {
            os.write(buf, 0, r);
            restante -= r;
        }
        return restante;
    }

    private String nombreDe(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        } catch (RuntimeException ignored) { }
        return "ISO seleccionada";
    }

    private interface Tarea { String ejecutar() throws Exception; }
    private interface Opcion { void elegir(int valor) throws IOException; }

    private void ejecutar(String mensaje, Tarea tarea) {
        if (ocupado) return;
        ocupado = true;
        aviso = mensaje;
        dibujar();
        trabajo.execute(() -> {
            String respuesta;
            Exception fallo = null;
            try { respuesta = tarea.ejecutar(); }
            catch (Exception e) { fallo = e; respuesta = "No se pudo completar la operación: " + e.getMessage(); }
            final String texto = respuesta;
            final Exception error = fallo;
            runOnUiThread(() -> {
                ocupado = false;
                aviso = texto;
                if (isFinishing() || isDestroyed()) return;
                dibujar();
                if (error != null) error(error);
                else if (jugarYaPendiente && tuLista && !ajustes.iso().isEmpty()) {
                    jugarYaPendiente = false;
                    jugar();
                }
            });
        });
    }

    private void error(Exception e) {
        new AlertDialog.Builder(this).setTitle("Revisá el archivo o el permiso")
                .setMessage(e.getMessage() == null ? "No se pudo completar la operación." : e.getMessage())
                .setPositiveButton("Entendido", null).show();
    }

    private void titulo(String texto) {
        TextView titulo = Interfaz.texto(this, texto, 28, Interfaz.TEXTO);
        titulo.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        agregar(titulo);
    }

    private TextView ayuda(String texto) {
        TextView vista = Interfaz.texto(this, texto, 14, Interfaz.SECUNDARIO);
        agregar(vista);
        return vista;
    }

    private void tarjeta(String titulo, String texto) {
        LinearLayout tarjeta = Interfaz.columna(this);
        tarjeta.setBackground(Interfaz.fondo(Interfaz.PANEL, Interfaz.BORDE, this));
        tarjeta.setPadding(dp(16), dp(12), dp(16), dp(12));
        tarjeta.addView(Interfaz.texto(this, titulo, 12, Interfaz.ACENTO));
        tarjeta.addView(Interfaz.texto(this, texto, 17, Interfaz.TEXTO));
        agregar(tarjeta);
    }

    private Button accion(String texto, boolean principal, Runnable tarea) {
        Button boton = Interfaz.boton(this, texto, principal, tarea);
        Interfaz.habilitar(boton, !ocupado);
        agregar(boton);
        return boton;
    }

    private void opciones(String titulo, String[] etiquetas, int[] valores, int seleccionado, Opcion cambio) {
        ayuda(titulo);
        RadioGroup grupo = new RadioGroup(this);
        for (int i = 0; i < valores.length; i++) {
            RadioButton boton = new RadioButton(this);
            boton.setId(View.generateViewId());
            boton.setText(etiquetas[i]);
            boton.setTag(valores[i]);
            boton.setTextSize(16);
            boton.setTextColor(Interfaz.TEXTO);
            boton.setMinHeight(dp(48));
            boton.setEnabled(!ocupado);
            grupo.addView(boton);
            boton.setChecked(valores[i] == seleccionado);
        }
        grupo.setOnCheckedChangeListener((g, id) -> {
            RadioButton boton = g.findViewById(id);
            if (boton == null) return;
            try { cambio.elegir((Integer) boton.getTag()); }
            catch (IOException e) { error(e); }
        });
        agregar(grupo);
    }

    private void agregar(View vista) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        contenido.addView(vista, lp);
    }

    private int dp(float n) { return Interfaz.dp(this, n); }

    @Override public boolean onKeyDown(int codigo, KeyEvent evento) {
        if (!principal && (codigo == KeyEvent.KEYCODE_BACK || codigo == KeyEvent.KEYCODE_BUTTON_B)) {
            volver();
            return true;
        }
        // El botón A del mando no siempre dispara el click solo: lo mandamos a la vista enfocada.
        if (codigo == KeyEvent.KEYCODE_BUTTON_A) {
            View enfocada = getCurrentFocus();
            if (enfocada != null && enfocada.isClickable()) {
                enfocada.performClick();
                return true;
            }
        }
        return super.onKeyDown(codigo, evento);
    }

    @Override public void onBackPressed() {
        if (principal) super.onBackPressed();
        else volver();
    }

    private void volver() {
        principal = true;
        dibujar();
    }

    @Override protected void onDestroy() {
        trabajo.shutdown();
        super.onDestroy();
    }

    static class FondoPizarra extends View {
        private final Paint fondo = new Paint(), linea = new Paint(Paint.ANTI_ALIAS_FLAG);
        FondoPizarra(Context ctx) {
            super(ctx);
            linea.setColor(0x14FFFFFF);
            linea.setStrokeWidth(Math.max(1f, ctx.getResources().getDisplayMetrics().density));
        }
        @Override protected void onSizeChanged(int w, int h, int antesW, int antesH) {
            if (w > 0 && h > 0) {
                fondo.setShader(new LinearGradient(0, 0, w, h, Interfaz.PIZARRA, Interfaz.PIZARRA_CLARA, Shader.TileMode.CLAMP));
            }
        }
        @Override protected void onDraw(Canvas lienzo) {
            int w = getWidth(), h = getHeight();
            lienzo.drawRect(0, 0, w, h, fondo);
            // Líneas de cancha suaves en diagonal.
            for (int i = 0; i < 4; i++) {
                float x0 = w * (0.12f + 0.22f * i);
                lienzo.drawLine(x0, 0, x0 + h * 0.5f, h, linea);
            }
        }
    }
}
