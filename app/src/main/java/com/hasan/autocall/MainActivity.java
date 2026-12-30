package com.hasan.autocall;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

/**
 * 07. MainActivity.java
 * HASAN AUTO CALL - 4 Isolated Messenger Desktop Login Boxes
 * Sound System: 𝗛𝗔𝗦𝗔𝗡 𝗠𝗜𝗖𝗞 (Always-On Core + All-Frames Mixer + Native LoudnessEnhancer)
 */
public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 1001;
    private static final String MESSENGER_URL = "https://www.messenger.com/";
    private static final String MESSENGER_LOGIN_URL = "https://www.messenger.com/login/";
    private static final int BOX_COUNT = 4;

    private final WebView[] webViews = new WebView[BOX_COUNT];
    private final CookieManager[] boxCookieManagers = new CookieManager[BOX_COUNT];
    private final boolean[] speakerStates = new boolean[]{true, true, true, true};
    private final boolean[] desktopStates = new boolean[]{true, true, true, true};
    private final int[] zoomLevels = new int[]{100, 100, 100, 100};

    private HasanMickBoostEngine hasanMickEngine;
    private HasanMickMicHub hasanMickMicHub;
    private HasanMickInjector mickInjector;
    private MessengerBridge bridge;
    private TextView animatedTitle;
    private TextView tvMickBoost;

    private final Handler titleHandler = new Handler(Looper.getMainLooper());
    private float gradientShift = 0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);

        animatedTitle = findViewById(R.id.tvAnimatedTitle);
        tvMickBoost = findViewById(R.id.tvHasanMickLabel);
        startTitleColorAnimation();

        hasanMickEngine = new HasanMickBoostEngine(this, 2500);
        hasanMickMicHub = new HasanMickMicHub(webViews, 12.0f);
        mickInjector = new HasanMickInjector(this);
        bridge = new MessengerBridge(webViews, mickInjector, hasanMickEngine);

        requestRequiredPermissions();
        initWebViews();
        bindMasterControls();
        bindBoxControls();
    }

    private void requestRequiredPermissions() {
        String[] perms = new String[]{
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.MODIFY_AUDIO_SETTINGS
        };
        boolean needsRequest = false;
        for (String p : perms) {
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
                needsRequest = true;
                break;
            }
        }
        if (needsRequest) {
            ActivityCompat.requestPermissions(this, perms, PERMISSION_REQUEST_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            hasanMickEngine.enableHighLoudnessCommunicationMode();
        }
    }

    private void startTitleColorAnimation() {
        final int[] colors = new int[]{
            Color.parseColor("#38BDF8"),
            Color.parseColor("#A855F7"),
            Color.parseColor("#F43F5E"),
            Color.parseColor("#FBBF24"),
            Color.parseColor("#34D399"),
            Color.parseColor("#38BDF8")
        };
        final Matrix matrix = new Matrix();
        animatedTitle.post(() -> {
            float width = Math.max(animatedTitle.getWidth(), 480f);
            final LinearGradient gradient = new LinearGradient(
                0f, 0f, width, 0f, colors, null, Shader.TileMode.REPEAT
            );
            animatedTitle.getPaint().setShader(gradient);
            titleHandler.post(new Runnable() {
                @Override
                public void run() {
                    gradientShift += 12f;
                    matrix.setTranslate(gradientShift, 0f);
                    gradient.setLocalMatrix(matrix);
                    animatedTitle.invalidate();
                    titleHandler.postDelayed(this, 40L);
                }
            });
        });
    }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    private void initWebViews() {
        int[] ids = new int[]{
            R.id.webViewBox1, R.id.webViewBox2, R.id.webViewBox3, R.id.webViewBox4
        };
        int[] urlIds = new int[]{
            R.id.etUrl1, R.id.etUrl2, R.id.etUrl3, R.id.etUrl4
        };

        boolean supportsMultiProfile = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);

        for (int i = 0; i < BOX_COUNT; i++) {
            final int index = i;
            WebView wv = findViewById(ids[i]);
            EditText urlBar = findViewById(urlIds[i]);
            webViews[i] = wv;

            // Ensure smooth email/password focus & soft keyboard inside every Messenger box
            wv.setFocusable(true);
            wv.setFocusableInTouchMode(true);
            wv.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_UP) {
                    if (!v.hasFocus()) v.requestFocus(View.FOCUS_DOWN);
                }
                return false;
            });

            // Isolate cookies, IndexedDB & localStorage per box for 4 separate Messenger accounts
            CookieManager boxCookieManager;
            String profileName = null;
            if (supportsMultiProfile) {
                profileName = "hasan_profile_box_" + (i + 1);
                Profile profile = ProfileStore.getInstance().getOrCreateProfile(profileName);
                WebViewCompat.setProfile(wv, profileName);
                boxCookieManager = profile.getCookieManager();
            } else {
                boxCookieManager = CookieManager.getInstance();
            }
            boxCookieManager.setAcceptCookie(true);
            boxCookieManager.setAcceptThirdPartyCookies(wv, true);
            boxCookieManagers[i] = boxCookieManager;

            // Restore per-box Desktop Site ON/OFF preference
            android.content.SharedPreferences prefs = getSharedPreferences("hasan_box_prefs", MODE_PRIVATE);
            desktopStates[i] = prefs.getBoolean("desk_box_" + (i + 1), true);

            DesktopWebViewFactory.configure(
                wv,
                index + 1,
                profileName,
                boxCookieManager,
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                () -> desktopStates[index],
                mickInjector,
                hasanMickEngine,
                hasanMickMicHub,
                true,
                url -> runOnUiThread(() -> urlBar.setText(url))
            );
            wv.loadUrl(MESSENGER_URL);

            urlBar.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                    String target = urlBar.getText().toString().trim();
                    if (!target.startsWith("http")) target = "https://" + target;
                    wv.loadUrl(target);
                    return true;
                }
                return false;
            });
        }
    }

    private void bindMasterControls() {
        Button btnAllCall = findViewById(R.id.btnAllCall);
        Button btnAllEnd = findViewById(R.id.btnAllEnd);
        SeekBar sbMickBoost = findViewById(R.id.sbHasanMickBoost);

        btnAllCall.setOnClickListener(v -> {
            hasanMickEngine.enableHighLoudnessCommunicationMode();
            hasanMickEngine.setSpeakerphone(true);
            hasanMickMicHub.startBroadcast();
            bridge.joinAllBoxes();
            Toast.makeText(this, "ALL CALL + 4-Box HASAN MICK Active", Toast.LENGTH_SHORT).show();
        });

        btnAllEnd.setOnClickListener(v -> {
            bridge.endAllBoxes();
            hasanMickMicHub.stopBroadcast();
            Toast.makeText(this, "CALL END sent to all 4 boxes", Toast.LENGTH_SHORT).show();
        });

        sbMickBoost.setMax(110); // 1.0x to 12.0x
        sbMickBoost.setProgress((int) ((12.0f - 1.0f) * 10f));
        sbMickBoost.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float gain = 1.0f + (progress / 10f);
                tvMickBoost.setText(String.format("𝗛𝗔𝗦𝗔𝗡 𝗠𝗜𝗖𝗞: %.1fx", gain));
                hasanMickEngine.applyLoudnessTargetMb(Math.round(gain * 220f));
                hasanMickMicHub.setGainMultiplier(gain);
                bridge.setGlobalMickGain(gain);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private void bindBoxControls() {
        int[] loginIds = new int[]{R.id.btnLogin1, R.id.btnLogin2, R.id.btnLogin3, R.id.btnLogin4};
        int[] backIds = new int[]{R.id.btnBack1, R.id.btnBack2, R.id.btnBack3, R.id.btnBack4};
        int[] fwdIds = new int[]{R.id.btnFwd1, R.id.btnFwd2, R.id.btnFwd3, R.id.btnFwd4};
        int[] reloadIds = new int[]{R.id.btnReload1, R.id.btnReload2, R.id.btnReload3, R.id.btnReload4};
        int[] deskIds = new int[]{R.id.btnDesk1, R.id.btnDesk2, R.id.btnDesk3, R.id.btnDesk4};
        int[] zMinusIds = new int[]{R.id.btnZoomOut1, R.id.btnZoomOut2, R.id.btnZoomOut3, R.id.btnZoomOut4};
        int[] zTextIds = new int[]{R.id.tvZoom1, R.id.tvZoom2, R.id.tvZoom3, R.id.tvZoom4};
        int[] zPlusIds = new int[]{R.id.btnZoomIn1, R.id.btnZoomIn2, R.id.btnZoomIn3, R.id.btnZoomIn4};
        int[] callIds = new int[]{R.id.btnCall1, R.id.btnCall2, R.id.btnCall3, R.id.btnCall4};
        int[] endIds = new int[]{R.id.btnEnd1, R.id.btnEnd2, R.id.btnEnd3, R.id.btnEnd4};
        int[] spkIds = new int[]{R.id.btnSpeaker1, R.id.btnSpeaker2, R.id.btnSpeaker3, R.id.btnSpeaker4};

        for (int i = 0; i < BOX_COUNT; i++) {
            final int idx = i;
            WebView wv = webViews[idx];
            Button loginBtn = findViewById(loginIds[idx]);
            Button backBtn = findViewById(backIds[idx]);
            Button fwdBtn = findViewById(fwdIds[idx]);
            Button reloadBtn = findViewById(reloadIds[idx]);
            Button deskBtn = findViewById(deskIds[idx]);
            Button zMinus = findViewById(zMinusIds[idx]);
            TextView zLabel = findViewById(zTextIds[idx]);
            Button zPlus = findViewById(zPlusIds[idx]);
            Button callBtn = findViewById(callIds[idx]);
            Button endBtn = findViewById(endIds[idx]);
            Button spkBtn = findViewById(spkIds[idx]);

            loginBtn.setOnClickListener(v -> wv.loadUrl(MESSENGER_URL));
            backBtn.setOnClickListener(v -> { if (wv.canGoBack()) wv.goBack(); });
            fwdBtn.setOnClickListener(v -> { if (wv.canGoForward()) wv.goForward(); });
            reloadBtn.setOnClickListener(v -> wv.reload());

            boolean initDesk = desktopStates[idx];
            deskBtn.setText(initDesk ? "DESK ON" : "DESK OFF");
            deskBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.parseColor(initDesk ? "#16A34A" : "#475569")
            ));

            deskBtn.setOnClickListener(v -> {
                desktopStates[idx] = !desktopStates[idx];
                boolean isDesk = desktopStates[idx];
                getSharedPreferences("hasan_box_prefs", MODE_PRIVATE)
                    .edit()
                    .putBoolean("desk_box_" + (idx + 1), isDesk)
                    .apply();

                wv.getSettings().setUserAgentString(isDesk ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36" : null);
                wv.getSettings().setUseWideViewPort(isDesk);
                wv.getSettings().setLoadWithOverviewMode(isDesk);
                wv.setInitialScale(isDesk ? 65 : 0);

                deskBtn.setText(isDesk ? "DESK ON" : "DESK OFF");
                deskBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    Color.parseColor(isDesk ? "#16A34A" : "#475569")
                ));
                Toast.makeText(
                    this,
                    "ID " + (idx + 1) + (isDesk ? ": Desktop Site ON" : ": Desktop Site OFF (Mobile)"),
                    Toast.LENGTH_SHORT
                ).show();
                wv.reload();
            });

            zMinus.setOnClickListener(v -> {
                zoomLevels[idx] = Math.max(50, zoomLevels[idx] - 10);
                zLabel.setText(zoomLevels[idx] + "%");
                wv.getSettings().setTextZoom(zoomLevels[idx]);
            });

            zPlus.setOnClickListener(v -> {
                zoomLevels[idx] = Math.min(150, zoomLevels[idx] + 10);
                zLabel.setText(zoomLevels[idx] + "%");
                wv.getSettings().setTextZoom(zoomLevels[idx]);
            });

            callBtn.setOnClickListener(v -> {
                hasanMickEngine.enableHighLoudnessCommunicationMode();
                hasanMickMicHub.startBroadcast();
                bridge.joinSingleBox(idx);
            });

            endBtn.setOnClickListener(v -> bridge.endSingleBox(idx));

            spkBtn.setOnClickListener(v -> {
                speakerStates[idx] = !speakerStates[idx];
                boolean on = speakerStates[idx];
                spkBtn.setText(on ? "SPK" : "MUTE");
                spkBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    Color.parseColor(on ? "#0D9488" : "#475569")
                ));
                bridge.setBoxSpeaker(idx, on);
                hasanMickEngine.syncGlobalSpeaker(speakerStates);
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hasanMickEngine.enableHighLoudnessCommunicationMode();
        for (WebView wv : webViews) if (wv != null) wv.onResume();
    }

    @Override
    protected void onPause() {
        for (CookieManager cm : boxCookieManagers) {
            if (cm != null) cm.flush();
        }
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        titleHandler.removeCallbacksAndMessages(null);
        if (hasanMickMicHub != null) hasanMickMicHub.release();
        hasanMickEngine.release();
        for (WebView wv : webViews) if (wv != null) wv.destroy();
        super.onDestroy();
    }
}
