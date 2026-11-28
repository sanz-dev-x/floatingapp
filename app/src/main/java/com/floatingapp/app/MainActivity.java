package com.floatingapp.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int REQ_CAPTURE = 100;
    private static final int REQ_NOTIF = 101;

    private GlassPanel card;
    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.init(this);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        FrameLayout root = new FrameLayout(this);
        root.addView(new FlowBackground(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        card = new GlassPanel(this, Ui.u(38f), true);
        int pad = Ui.ui(26f);
        card.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Sanzora Flow");
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(0xFF1C1C1E);
        Ui.size(title, 32f);

        TextView body = new TextView(this);
        body.setText("Ketuk gelembung kaca, ketuk sudut kiri atas lalu sudut kanan bawah area yang ingin dicari, dan hasil Google tampil di jendela mengambang.");
        body.setTextColor(0x991C1C1E);
        Ui.size(body, 15f);
        body.setLineSpacing(0f, 1.15f);

        status = new TextView(this);
        status.setTextColor(0xCC1C1C1E);
        Ui.size(status, 13f);

        GlassButton start = new GlassButton(this, "Aktifkan", 0xFF0A84FF, 0xFFFFFFFF);
        start.setOnClickListener(v -> begin());
        GlassButton stop = new GlassButton(this, "Matikan", 0, 0xFF1C1C1E);
        stop.setOnClickListener(v -> stopService(new Intent(this, OverlayService.class)));

        card.addView(title);
        LinearParams.add(card, body, 10f);
        LinearParams.add(card, status, 14f);
        LinearParams.addButton(card, start, 22f);
        LinearParams.addButton(card, stop, 10f);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                Ui.screenW() - Ui.ui(56f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(card, cardLp);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        status.setText(Settings.canDrawOverlays(this)
                ? "Izin tampil di atas aplikasi: aktif"
                : "Izin tampil di atas aplikasi: belum diberikan");
        card.flow(1600);
    }

    private void begin() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            return;
        }
        launchCapture();
    }

    private void launchCapture() {
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_NOTIF) {
            launchCapture();
        }
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == REQ_CAPTURE && result == RESULT_OK && data != null) {
            Intent s = new Intent(this, OverlayService.class);
            s.putExtra("code", result);
            s.putExtra("data", data);
            startForegroundService(s);
            moveTaskToBack(true);
        }
    }
}
