package com.hasan.autocall.admin;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 20. AdminMainActivity.java
 * 𝗔𝗨𝗧𝗢 𝗖𝗔𝗟𝗟 𝗔𝗗𝗠𝗜𝗡 𝗛𝗔𝗦𝗔𝗡 — Shared App Icon: https://myalor-hawa.shop/uploads/1798540766_file_00000000868492119e224f6a2953e4f2.png
 * Live server URL pre-configured to sync approvals, timers (10m+), and All-Time ON/OFF
 * across all Android devices running 𝗛𝗔𝗦𝗔𝗡 𝗔𝗨𝗧𝗢 𝗖𝗔𝗟𝗟.
 */
public class AdminMainActivity extends AppCompatActivity {

    public static final String SYNC_ORIGIN = "https://ais-pre-ok7jov252v7zzbzl25d2ss-434932906925.asia-northeast1.run.app";
    public static final String SYNC_API_URL = "https://ais-pre-ok7jov252v7zzbzl25d2ss-434932906925.asia-northeast1.run.app/api/devices";

    static class DeviceRecord {
        String id;
        String name;
        String status; // pending | active | blocked | expired
        String mode;   // timed | all_time_on | all_time_off
        long remainingSeconds;

        DeviceRecord(String id, String name, String status, String mode, long remainingSeconds) {
            this.id = id;
            this.name = name;
            this.status = status;
            this.mode = mode;
            this.remainingSeconds = remainingSeconds;
        }
    }

    private final List<DeviceRecord> devices = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile String sessionToken = null; // held in memory only

    private LinearLayout listContainer;
    private TextView tvAdminTitle;
    private TextView tvSummary;
    private float shift = 0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        tvAdminTitle = findViewById(R.id.tvAdminTitle);
        tvSummary = findViewById(R.id.tvAdminSummary);
        listContainer = findViewById(R.id.llDeviceList);

        startTitleAnimation();
        promptAdminLogin();

        findViewById(R.id.btnAdminApproveAll).setOnClickListener(v -> {
            if (!ensureLoggedIn()) return;
            runAdminMutation("POST", SYNC_API_URL + "/approve-all", "{\"minutes\":60}", "All pending phones approved");
        });

        findViewById(R.id.btnAdminAllOn).setOnClickListener(v -> {
            if (!ensureLoggedIn()) return;
            runAdminMutation("POST", SYNC_API_URL + "/bulk", "{\"mode\":\"all_time_on\"}", "All phones set to All-Time ON");
        });

        findViewById(R.id.btnAdminAllOff).setOnClickListener(v -> {
            if (!ensureLoggedIn()) return;
            runAdminMutation("POST", SYNC_API_URL + "/bulk", "{\"mode\":\"all_time_off\"}", "All phones turned OFF");
        });

        tvSummary.setOnClickListener(v -> {
            if (sessionToken == null) promptAdminLogin();
            else fetchDevicesFromServer();
        });

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                boolean changed = false;
                for (DeviceRecord d : devices) {
                    if ("active".equals(d.status) && "timed".equals(d.mode) && d.remainingSeconds > 0) {
                        d.remainingSeconds--;
                        if (d.remainingSeconds == 0) d.status = "expired";
                        changed = true;
                    }
                }
                if (changed) renderDevices();
                handler.postDelayed(this, 1000L);
            }
        }, 1000L);
    }

    private boolean ensureLoggedIn() {
        if (sessionToken == null || sessionToken.isEmpty()) {
            promptAdminLogin();
            return false;
        }
        return true;
    }

    private void promptAdminLogin() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Admin Password");

        new AlertDialog.Builder(this)
            .setTitle("𝗔𝗨𝗧𝗢 𝗖𝗔𝗟𝗟 𝗔𝗗𝗠𝗜𝗡 𝗛𝗔𝗦𝗔𝗡")
            .setMessage("Enter the Admin Password configured on your server to manage live devices:")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Sign In", (dialog, which) -> {
                String password = input.getText().toString();
                if (password.trim().isEmpty()) {
                    Toast.makeText(this, "Enter your password", Toast.LENGTH_SHORT).show();
                    promptAdminLogin();
                    return;
                }
                loginAndLoad(password);
            })
            .show();
    }

    private void loginAndLoad(final String password) {
        tvSummary.setText("Connecting to live server...");
        executor.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("password", password);
                String resp = sendRequest("POST", SYNC_ORIGIN + "/api/admin/auth/login", body.toString(), null);
                JSONObject json = new JSONObject(resp);
                sessionToken = json.getString("token");
                handler.post(() -> {
                    Toast.makeText(this, "Connected to live server", Toast.LENGTH_SHORT).show();
                    fetchDevicesFromServer();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    tvSummary.setText("Sign-in failed · Tap here to retry");
                    Toast.makeText(this, "Login failed: check password or server", Toast.LENGTH_LONG).show();
                    promptAdminLogin();
                });
            }
        });
    }

    private void fetchDevicesFromServer() {
        final String token = sessionToken;
        if (token == null) return;
        executor.execute(() -> {
            try {
                String resp = sendRequest("GET", SYNC_API_URL, null, token);
                applyServerDeviceList(resp);
            } catch (Exception e) {
                handler.post(() -> Toast.makeText(this, "Sync failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void runAdminMutation(final String method, final String url, final String jsonBody, final String successMsg) {
        final String token = sessionToken;
        if (token == null) return;
        executor.execute(() -> {
            try {
                String resp = sendRequest(method, url, jsonBody, token);
                applyServerDeviceList(resp);
                handler.post(() -> Toast.makeText(this, successMsg, Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                handler.post(() -> Toast.makeText(this, "Action failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void applyServerDeviceList(String jsonResp) throws Exception {
        JSONObject root = new JSONObject(jsonResp);
        JSONArray arr = root.getJSONArray("devices");
        final List<DeviceRecord> next = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.getJSONObject(i);
            next.add(new DeviceRecord(
                obj.getString("id"),
                obj.optString("deviceName", obj.getString("id")),
                obj.optString("status", "pending"),
                obj.optString("accessMode", "all_time_off"),
                obj.optLong("remainingSeconds", 0L)
            ));
        }
        handler.post(() -> {
            devices.clear();
            devices.addAll(next);
            renderDevices();
        });
    }

    private String sendRequest(String method, String targetUrl, String body, String bearerToken) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("Accept", "application/json");
        if (bearerToken != null && !bearerToken.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + bearerToken);
        }
        if (body != null && ("POST".equals(method) || "PATCH".equals(method) || "PUT".equals(method))) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (stream != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        conn.disconnect();
        if (code == 401) {
            sessionToken = null;
            throw new IllegalStateException("Session expired");
        }
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code);
        }
        return sb.toString();
    }

    private void renderDevices() {
        int pending = 0, active = 0;
        for (DeviceRecord d : devices) {
            if ("pending".equals(d.status)) pending++;
            if ("active".equals(d.status)) active++;
        }
        tvSummary.setText("Live: " + devices.size() + " · Pending: " + pending + " · Running: " + active + " (Tap to Refresh)");

        listContainer.removeAllViews();
        for (final DeviceRecord d : devices) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundColor(Color.parseColor("#111827"));
            row.setPadding(28, 22, 28, 22);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, 0, 14);
            row.setLayoutParams(lp);

            TextView title = new TextView(this);
            title.setText(d.name + "  [" + d.status.toUpperCase() + "]");
            title.setTextColor(Color.WHITE);
            title.setTextSize(15f);
            title.setOnClickListener(v -> showDeviceControlDialog(d));

            TextView sub = new TextView(this);
            sub.setText(d.id + "  ·  " + formatRemaining(d));
            sub.setTextColor("active".equals(d.status) ? Color.parseColor("#34D399")
                : "pending".equals(d.status) ? Color.parseColor("#FBBF24") : Color.parseColor("#F87171"));
            sub.setTextSize(12f);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, 12, 0, 0);

            if ("pending".equals(d.status)) {
                actions.addView(makeBtn("APPROVE", "#16A34A", v ->
                    runAdminMutation("POST", SYNC_API_URL + "/" + d.id + "/approve", "{\"minutes\":60}", d.name + " approved")));
            }
            actions.addView(makeBtn("SET TIME (10m+)", "#0284C7", v -> showDeviceControlDialog(d)));
            actions.addView(makeBtn("ALL ON", "#059669", v ->
                runAdminMutation("PATCH", SYNC_API_URL + "/" + d.id, "{\"action\":\"all_time_on\"}", d.name + " set All-Time ON")));
            actions.addView(makeBtn("OFF", "#DC2626", v ->
                runAdminMutation("PATCH", SYNC_API_URL + "/" + d.id, "{\"action\":\"all_time_off\"}", d.name + " turned OFF")));

            row.addView(title);
            row.addView(sub);
            row.addView(actions);
            listContainer.addView(row);
        }
    }

    private Button makeBtn(String label, String hexColor, android.view.View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(10f);
        b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor(hexColor)));
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, 0, 10, 0);
        b.setLayoutParams(params);
        return b;
    }

    private void showDeviceControlDialog(final DeviceRecord d) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Minutes (Minimum 10)");
        input.setText("30");

        new AlertDialog.Builder(this)
            .setTitle(d.name + " — Timer Control")
            .setMessage("Enter minutes (min 10) or choose All-Time ON / OFF:")
            .setView(input)
            .setPositiveButton("Set Minutes", (dialog, which) -> {
                int mins = 10;
                try { mins = Math.max(10, Integer.parseInt(input.getText().toString().trim())); } catch (Exception ignored) {}
                runAdminMutation("PATCH", SYNC_API_URL + "/" + d.id, "{\"action\":\"set_duration\",\"minutes\":" + mins + "}", "Timer set: " + mins + " min");
            })
            .setNeutralButton("All-Time ON", (dialog, which) ->
                runAdminMutation("PATCH", SYNC_API_URL + "/" + d.id, "{\"action\":\"all_time_on\"}", d.name + " set All-Time ON"))
            .setNegativeButton("All-Time OFF", (dialog, which) ->
                runAdminMutation("PATCH", SYNC_API_URL + "/" + d.id, "{\"action\":\"all_time_off\"}", d.name + " turned OFF"))
            .show();
    }

    private String formatRemaining(DeviceRecord d) {
        if ("pending".equals(d.status)) return "Waiting for Approval";
        if ("blocked".equals(d.status) || "all_time_off".equals(d.mode)) return "All-Time OFF";
        if ("all_time_on".equals(d.mode)) return "All-Time ON";
        if ("expired".equals(d.status) || d.remainingSeconds <= 0) return "Expired";
        long h = d.remainingSeconds / 3600;
        long m = (d.remainingSeconds % 3600) / 60;
        long s = d.remainingSeconds % 60;
        return String.format("%02d:%02d:%02d left", h, m, s);
    }

    private void startTitleAnimation() {
        final int[] colors = new int[]{
            Color.parseColor("#38BDF8"), Color.parseColor("#34D399"),
            Color.parseColor("#FBBF24"), Color.parseColor("#F43F5E"),
            Color.parseColor("#38BDF8")
        };
        final Matrix m = new Matrix();
        tvAdminTitle.post(() -> {
            final LinearGradient g = new LinearGradient(0f, 0f, Math.max(tvAdminTitle.getWidth(), 480f), 0f, colors, null, Shader.TileMode.REPEAT);
            tvAdminTitle.getPaint().setShader(g);
            handler.post(new Runnable() {
                @Override public void run() {
                    shift += 12f;
                    m.setTranslate(shift, 0f);
                    g.setLocalMatrix(m);
                    tvAdminTitle.invalidate();
                    handler.postDelayed(this, 45L);
                }
            });
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }
}
