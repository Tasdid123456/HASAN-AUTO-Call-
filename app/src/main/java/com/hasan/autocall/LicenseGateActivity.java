package com.hasan.autocall;

import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 21. LicenseGateActivity.java
 * Auto-registers this phone with the live 𝗔𝗨𝗧𝗢 𝗖𝗔𝗟𝗟 𝗔𝗗𝗠𝗜𝗡 𝗛𝗔𝗦𝗔𝗡 server
 * (https://ais-pre-ok7jov252v7zzbzl25d2ss-434932906925.asia-northeast1.run.app/api/devices) and unlocks MainActivity automatically once approved.
 */
public class LicenseGateActivity extends AppCompatActivity {

    public static final String SYNC_API_URL = "https://ais-pre-ok7jov252v7zzbzl25d2ss-434932906925.asia-northeast1.run.app/api/devices";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView titleView;
    private TextView infoView;
    private String deviceId;
    private String deviceName;
    private boolean openedMain = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        deviceName = Build.MANUFACTURER + " " + Build.MODEL;
        String rawId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
        deviceId = (rawId != null && !rawId.isEmpty()) ? ("DEV-" + rawId.toUpperCase()) : ("DEV-" + Build.MODEL.replaceAll("[^A-Za-z0-9]", ""));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(Color.parseColor("#040812"));
        layout.setPadding(64, 64, 64, 64);

        titleView = new TextView(this);
        titleView.setText("Checking Admin Approval...");
        titleView.setTextColor(Color.parseColor("#FBBF24"));
        titleView.setTextSize(21f);
        titleView.setGravity(Gravity.CENTER);

        infoView = new TextView(this);
        infoView.setPadding(0, 24, 0, 40);
        infoView.setGravity(Gravity.CENTER);
        infoView.setTextColor(Color.parseColor("#CBD5E1"));
        infoView.setTextSize(14f);
        infoView.setText("Device: " + deviceName + "\nID: " + deviceId +
            "\n\nConnecting to 𝗔𝗨𝗧𝗢 𝗖𝗔𝗟𝗟 𝗔𝗗𝗠𝗜𝗡 𝗛𝗔𝗦𝗔𝗡...");

        Button checkBtn = new Button(this);
        checkBtn.setText("CHECK APPROVAL STATUS");
        checkBtn.setTextColor(Color.WHITE);
        checkBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#16A34A")));
        checkBtn.setOnClickListener(v -> registerAndCheck());

        layout.addView(titleView);
        layout.addView(infoView);
        layout.addView(checkBtn);
        setContentView(layout);

        registerAndCheck();
        handler.postDelayed(pollRunnable, 10000L);
    }

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!openedMain) {
                registerAndCheck();
                handler.postDelayed(this, 10000L);
            }
        }
    };

    private void registerAndCheck() {
        executor.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("id", deviceId);
                body.put("deviceName", deviceName);
                body.put("androidVersion", "Android " + Build.VERSION.RELEASE);
                body.put("appVersion", "1.0.0");

                HttpURLConnection conn = (HttpURLConnection) new URL(SYNC_API_URL + "/register").openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(9000);
                conn.setReadTimeout(10000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }

                int code = conn.getResponseCode();
                InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
                StringBuilder sb = new StringBuilder();
                if (is != null) {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                    }
                }
                conn.disconnect();

                JSONObject resp = new JSONObject(sb.toString());
                String status = resp.optString("status", "pending");
                String mode = resp.optString("accessMode", "all_time_off");
                long remaining = resp.optLong("remainingSeconds", 0L);

                handler.post(() -> handleStatus(status, mode, remaining));
            } catch (Exception e) {
                handler.post(() -> {
                    titleView.setText("Server Connection Pending");
                    titleView.setTextColor(Color.parseColor("#FBBF24"));
                    infoView.setText("Device: " + deviceName + "\nID: " + deviceId +
                        "\n\nCould not reach admin server right now.\nTap CHECK APPROVAL STATUS to retry.");
                });
            }
        });
    }

    private void handleStatus(String status, String mode, long remaining) {
        if (openedMain) return;
        if ("active".equals(status) && ("all_time_on".equals(mode) || remaining > 0)) {
            openedMain = true;
            handler.removeCallbacksAndMessages(null);
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        if ("blocked".equals(status) || "all_time_off".equals(mode)) {
            titleView.setText("Access Turned OFF");
            titleView.setTextColor(Color.parseColor("#F87171"));
            infoView.setText("Device: " + deviceName + "\nID: " + deviceId +
                "\n\nAdmin has turned OFF access for this phone.");
        } else if ("expired".equals(status)) {
            titleView.setText("Time Expired");
            titleView.setTextColor(Color.parseColor("#F87171"));
            infoView.setText("Device: " + deviceName + "\nID: " + deviceId +
                "\n\nYour approved time ended. Ask Admin to add more minutes.");
        } else {
            titleView.setText("Pending Admin Approval");
            titleView.setTextColor(Color.parseColor("#FBBF24"));
            infoView.setText("Device: " + deviceName + "\nID: " + deviceId +
                "\n\nAsk 𝗔𝗨𝗧𝗢 𝗖𝗔𝗟𝗟 𝗔𝗗𝗠𝗜𝗡 𝗛𝗔𝗦𝗔𝗡 to approve this phone.\nThis screen unlocks automatically.");
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }
}
