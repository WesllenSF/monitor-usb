package com.monitorusb.app;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;


import com.herohan.uvcapp.CameraException;
import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.serenegiant.usb.Size;
import com.serenegiant.usb.UVCCamera;
import com.serenegiant.widget.AspectRatioSurfaceView;

import java.util.ArrayList;
import java.util.List;

/**
 * Transforma o celular em monitor para placas de captura USB (UVC).
 * Estados: nenhum dispositivo -> lista de dispositivos -> imagem em tela cheia.
 */
public class MainActivity extends Activity {

    private static final String TAG = "MonitorUSB";
    private static final int REQ_CAMERA = 1;

    /** Resolução máxima preferida; acima disso placas baratas costumam engasgar. */
    private static final int MAX_W = 1920, MAX_H = 1080;

    private enum Mode { EMPTY, LIST, PREVIEW }

    private final Handler ui = new Handler(Looper.getMainLooper());

    private UsbManager usbManager;
    private ICameraHelper camera;

    private View emptyPanel, listPanel, previewPanel;
    private LinearLayout deviceList;
    private TextView statusText;
    private View loadingPanel;
    private Dialog hintDialog;
    private AspectRatioSurfaceView previewView;

    private Mode mode = Mode.EMPTY;
    /** Dispositivo que o usuário escolheu exibir (null = nenhum). */
    private UsbDevice selected;
    private boolean surfaceAttached;

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        // Ocupa a tela inteira, inclusive a área da câmera frontal
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);

        emptyPanel = findViewById(R.id.emptyPanel);
        listPanel = findViewById(R.id.listPanel);
        previewPanel = findViewById(R.id.previewPanel);
        deviceList = findViewById(R.id.deviceList);
        statusText = findViewById(R.id.statusText);
        loadingPanel = findViewById(R.id.loadingPanel);
        previewView = findViewById(R.id.previewView);
        previewView.setAspectRatio(16, 9);

        previewView.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) {
                if (camera != null && camera.isCameraOpened() && !surfaceAttached) {
                    camera.addSurface(holder.getSurface(), false);
                    surfaceAttached = true;
                }
            }
            @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { }
            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                if (camera != null && surfaceAttached) camera.removeSurface(holder.getSurface());
                surfaceAttached = false;
            }
        });

        // Toque longo na imagem: volta para a lista (atalho além do botão voltar)
        previewPanel.setOnLongClickListener(v -> { stopPreview(); return true; });

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
        }

        // Só na versão de teste: "adb shell am start ... --ez demo_hint true" mostra o pop-up sem placa
        boolean debuggable = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (debuggable && getIntent().getBooleanExtra("demo_hint", false)) {
            ui.postDelayed(() -> { setMode(Mode.PREVIEW); loadingPanel.setVisibility(View.GONE); showHintIfNeeded(); }, 500);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter();
        f.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        // NOT_EXPORTED: só o sistema (USB) entrega esses avisos; outros apps não conseguem forjá-los
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(usbReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(usbReceiver, f);
        }
        initCamera();
        UsbDevice keep = selected;
        refreshDevices();
        // Voltando do segundo plano com o dispositivo ainda conectado: reabre
        if (keep != null && isStillConnected(keep)) openDevice(keep);
    }

    @Override
    protected void onStop() {
        super.onStop();
        try { unregisterReceiver(usbReceiver); } catch (IllegalArgumentException ignored) { }
        dismissHint();
        releaseCamera();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        refreshDevices();
    }

    @Override
    public void onBackPressed() {
        if (mode == Mode.PREVIEW) {
            stopPreview();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_CAMERA && (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED)) {
            Toast.makeText(this, R.string.camera_permission_needed, Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------ USB

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            // Pequeno atraso: o sistema às vezes ainda não terminou de enumerar
            ui.postDelayed(MainActivity.this::refreshDevices, 300);
        }
    };

    /** Considera "placa de captura" qualquer dispositivo com interface de vídeo UVC. */
    private static boolean isVideoDevice(UsbDevice d) {
        if (d.getDeviceClass() == UsbConstants.USB_CLASS_VIDEO) return true;
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface itf = d.getInterface(i);
            if (itf.getInterfaceClass() == UsbConstants.USB_CLASS_VIDEO) return true;
        }
        return false;
    }

    private List<UsbDevice> findCaptureDevices() {
        List<UsbDevice> out = new ArrayList<>();
        for (UsbDevice d : usbManager.getDeviceList().values()) {
            if (isVideoDevice(d)) out.add(d);
        }
        return out;
    }

    private boolean isStillConnected(UsbDevice d) {
        for (UsbDevice x : findCaptureDevices()) {
            if (x.getDeviceName().equals(d.getDeviceName())) return true;
        }
        return false;
    }

    private static String labelOf(UsbDevice d) {
        String product = d.getProductName();
        String maker = d.getManufacturerName();
        String name;
        if (product != null && !product.trim().isEmpty()) {
            name = product.trim();
            if (maker != null && !maker.trim().isEmpty() && !name.contains(maker.trim())) {
                name = maker.trim() + " " + name;
            }
        } else {
            name = "Placa de captura USB";
        }
        return name + String.format("\n%04X:%04X", d.getVendorId(), d.getProductId());
    }

    // ------------------------------------------------------------------ telas

    private void refreshDevices() {
        List<UsbDevice> devices = findCaptureDevices();

        if (selected != null && !isStillConnected(selected)) {
            // O dispositivo exibido foi desconectado
            Toast.makeText(this, R.string.device_lost, Toast.LENGTH_SHORT).show();
            if (camera != null) camera.closeCamera();
            selected = null;
        }

        if (mode == Mode.PREVIEW && selected != null) return; // continua exibindo

        deviceList.removeAllViews();
        if (devices.isEmpty()) {
            setMode(Mode.EMPTY);
            return;
        }
        for (UsbDevice d : devices) deviceList.addView(makeDeviceButton(d));
        setMode(Mode.LIST);
    }

    private Button makeDeviceButton(UsbDevice d) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(labelOf(d));
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setGravity(Gravity.CENTER);
        int pad = dp(18);
        b.setPadding(pad * 2, pad, pad * 2, pad);
        b.setMinWidth(dp(300));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1E1E1E);
        bg.setStroke(dp(2), 0xFF4FC3F7);
        bg.setCornerRadius(dp(14));
        b.setBackground(bg);
        b.setStateListAnimator(null);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> openDevice(d));
        return b;
    }

    private void setMode(Mode m) {
        mode = m;
        if (m != Mode.PREVIEW) dismissHint();
        emptyPanel.setVisibility(m == Mode.EMPTY ? View.VISIBLE : View.GONE);
        listPanel.setVisibility(m == Mode.LIST ? View.VISIBLE : View.GONE);
        previewPanel.setVisibility(m == Mode.PREVIEW ? View.VISIBLE : View.GONE);
        applyImmersive();
    }

    private void applyImmersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------------ dica

    private static final String PREFS = "monitor_usb";
    private static final String PREF_HIDE_HINT = "hide_exit_hint";
    private static final int HINT_SECONDS = 10;

    /** Pop-up "clique e segure" exibido quando a imagem fica pronta; some sozinho em 10 s. */
    private void showHintIfNeeded() {
        if (mode != Mode.PREVIEW || isFinishing()) return;
        if (hintDialog != null && hintDialog.isShowing()) return;
        if (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_HIDE_HINT, false)) return;

        Dialog d = new Dialog(this, R.style.HintDialog);
        d.setContentView(R.layout.dialog_hint);
        d.setCanceledOnTouchOutside(true);
        CheckBox dontShow = d.findViewById(R.id.hintDontShow);
        Button close = d.findViewById(R.id.hintClose);

        final int[] left = {HINT_SECONDS};
        close.setText(getString(R.string.hint_close, left[0]));
        Runnable tick = new Runnable() {
            @Override public void run() {
                left[0]--;
                if (left[0] <= 0) { d.dismiss(); return; }
                close.setText(getString(R.string.hint_close, left[0]));
                ui.postDelayed(this, 1000);
            }
        };
        close.setOnClickListener(v -> d.dismiss());
        d.setOnDismissListener(x -> {
            ui.removeCallbacks(tick);
            if (dontShow.isChecked()) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(PREF_HIDE_HINT, true).apply();
            }
            if (hintDialog == d) hintDialog = null;
            applyImmersive();
        });

        hintDialog = d;
        d.show();
        if (Build.VERSION.SDK_INT >= 30 && d.getWindow() != null) {
            WindowInsetsController c = d.getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        ui.postDelayed(tick, 1000);
    }

    private void dismissHint() {
        if (hintDialog != null) {
            hintDialog.dismiss();
            hintDialog = null;
        }
    }

    // ------------------------------------------------------------------ captura

    private void initCamera() {
        if (camera != null) return;
        camera = new CameraHelper();
        camera.setStateCallback(cameraCallback);
    }

    private void releaseCamera() {
        if (camera != null) {
            camera.release();
            camera = null;
        }
        surfaceAttached = false;
    }

    private void openDevice(UsbDevice d) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, R.string.camera_permission_needed, Toast.LENGTH_LONG).show();
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        initCamera();
        selected = d;
        statusText.setText(R.string.connecting);
        loadingPanel.setVisibility(View.VISIBLE);
        setMode(Mode.PREVIEW);
        // Pede a permissão USB (se preciso) e abre; continua em onDeviceOpen
        camera.selectDevice(d);
    }

    private void stopPreview() {
        dismissHint();
        if (camera != null) camera.closeCamera();
        selected = null;
        setMode(Mode.LIST);
        refreshDevices();
    }

    /** Escolhe a melhor resolução: MJPEG primeiro, maior área até 1080p, maior fps. */
    private static Size pickBestSize(List<Size> sizes) {
        if (sizes == null || sizes.isEmpty()) return null;
        Size best = null;
        for (Size s : sizes) {
            if (s.width > MAX_W || s.height > MAX_H) continue;
            if (best == null || score(s) > score(best)) best = s;
        }
        if (best == null) best = sizes.get(0);
        return best;
    }

    private static long score(Size s) {
        long mjpeg = s.type == UVCCamera.UVC_VS_FRAME_MJPEG ? 1 : 0;
        long area = (long) s.width * s.height;
        int fps = s.fps;
        if (s.fpsList != null) for (Integer f : s.fpsList) if (f != null && f > fps) fps = f;
        // Prioridade: MJPEG > área > fps
        return (mjpeg << 50) | (area << 8) | Math.min(fps, 255);
    }

    private final ICameraHelper.StateCallback cameraCallback = new ICameraHelper.StateCallback() {
        @Override public void onAttach(UsbDevice device) {
            ui.post(MainActivity.this::refreshDevices);
        }

        @Override public void onDeviceOpen(UsbDevice device, boolean isFirstOpen) {
            if (camera != null) camera.openCamera();
        }

        @Override public void onCameraOpen(UsbDevice device) {
            if (camera == null) return;
            List<Size> sizes = camera.getSupportedSizeList();
            Size best = pickBestSize(sizes);
            Log.i(TAG, "Resoluções: " + sizes + " -> " + best);
            if (best != null) {
                Size current = camera.getPreviewSize();
                if (current == null || current.width != best.width || current.height != best.height
                        || current.type != best.type) {
                    camera.setPreviewSize(best);
                }
            }
            camera.startPreview();
            Size size = camera.getPreviewSize();
            ui.post(() -> {
                if (size != null) previewView.setAspectRatio(size.width, size.height);
                loadingPanel.setVisibility(View.GONE);
                showHintIfNeeded();
                if (camera != null && !surfaceAttached && previewView.getHolder().getSurface().isValid()) {
                    camera.addSurface(previewView.getHolder().getSurface(), false);
                    surfaceAttached = true;
                }
            });
        }

        @Override public void onCameraClose(UsbDevice device) {
            if (camera != null && surfaceAttached) {
                camera.removeSurface(previewView.getHolder().getSurface());
            }
            surfaceAttached = false;
        }

        @Override public void onDeviceClose(UsbDevice device) { }

        @Override public void onDetach(UsbDevice device) {
            ui.post(MainActivity.this::refreshDevices);
        }

        @Override public void onCancel(UsbDevice device) {
            // Usuário negou a permissão USB
            ui.post(() -> {
                Toast.makeText(MainActivity.this, R.string.usb_permission_denied, Toast.LENGTH_LONG).show();
                selected = null;
                setMode(Mode.LIST);
                refreshDevices();
            });
        }

        @Override public void onError(UsbDevice device, CameraException e) {
            Log.e(TAG, "Erro na captura", e);
            ui.post(() -> {
                Toast.makeText(MainActivity.this,
                        getString(R.string.open_failed, String.valueOf(e.getMessage())), Toast.LENGTH_LONG).show();
                if (camera != null) camera.closeCamera();
                selected = null;
                setMode(Mode.LIST);
                refreshDevices();
            });
        }
    };
}
