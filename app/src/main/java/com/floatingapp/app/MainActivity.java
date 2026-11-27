package com.floatingapp.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int REQ_CAPTURE = 100;
    private static final int REQ_NOTIF = 101;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(pad, pad, pad, pad);

        TextView info = new TextView(this);
        info.setText("Aktifkan, lalu ketuk ikon pencarian mengambang. Seret area layar yang ingin dicari; hasilnya tampil di jendela Google mengambang.");
        info.setGravity(Gravity.CENTER);
        info.setPadding(0, 0, 0, pad);

        Button start = new Button(this);
        start.setText("Aktifkan");
        start.setOnClickListener(v -> begin());

        Button stop = new Button(this);
        stop.setText("Matikan");
        stop.setOnClickListener(v -> stopService(new Intent(this, OverlayService.class)));

        root.addView(info);
        root.addView(start);
        root.addView(stop);
        setContentView(root);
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
