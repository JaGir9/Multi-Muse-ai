package id.multimuse.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.text.TextUtils;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;

/**
 * Layar login di dalam aplikasi (v2.0).
 *
 * WebView membuka situs resmi https://muse.ai dengan PROFIL TERISOLASI
 * milik satu slot (AndroidX WebKit multi-profile), sehingga cookie/storage
 * tiap akun tidak saling menimpa. Pengguna mengetik kredensialnya sendiri
 * hanya di halaman resmi; aplikasi tidak membaca, mengisi, atau menyimpan
 * password/token. Satu-satunya pengecualian cookie: saat pengguna sendiri
 * mengunduh berkas (v2.1), cookie profil slot diteruskan hanya sebagai
 * header request unduhan itu, di memori saja (lihat Downloads).
 *
 * Unduhan blob v2.9: hook document-start (hanya origin muse.ai dan
 * subdomain-nya, termasuk subframe) menahan referensi Blob sebelum
 * halaman sempat me-revoke-nya dan mencatat nama atribut download dari
 * klik pengguna (lihat BlobScripts). Isi berkas hanya dibaca setelah
 * pengguna mengklik unduh, atas permintaan aplikasi bertoken acak untuk
 * URL blob persis yang diklik, dari frame asal klik bila diketahui atau
 * frame utama (tertahan -> fetch -> XHR). JavaScript tidak dipakai untuk
 * membaca kredensial, token, cookie, atau isi chat/halaman.
 *
 * Persentase usage v3.0: selagi layar akun ini terbuka di depan,
 * aplikasi sesekali memindai teks yang SEDANG TAMPIL di frame utama
 * muse.ai (potongan pendek di sekitar kata kunci weekly limit saja,
 * lihat UsageScripts) dan parser konservatif Logic yang memutuskan
 * angkanya. Tidak ada permintaan data usage ke server, tidak ada
 * API/protokol privat, tidak ada sesi latar belakang. Hasilnya
 * dikembalikan ke MainActivity untuk disimpan ke slot ini.
 *
 * Mode "new": slot BELUM dibuat. Pengguna login dulu, lalu menekan
 * "Sudah login — simpan akun" dan mengisi nama/avatar/label; hasil itu
 * dikembalikan ke MainActivity yang baru membuat slotnya. Batal/back
 * sebelum simpan = tidak ada slot, profil calon dibersihkan MainActivity.
 *
 * Mode "existing": membuka slot yang sudah ada dengan profilnya sendiri.
 */
public class LoginActivity extends Activity {

    public static final String EXTRA_MODE = "mode";           // "new" | "existing"
    public static final String EXTRA_PROFILE = "profile";     // nama profil WebView slot ini
    public static final String EXTRA_NAME = "name";           // nama akun / saran nama
    public static final String EXTRA_DARK = "dark";
    public static final String EXTRA_ISOLATED = "isolated";   // multi-profile didukung?
    // Ruang Perintah v2.3: "send" | "check" | tidak ada. Aplikasi hanya
    // menampilkan pengingat + menyalin atas ketukan pengguna; pengguna
    // sendiri yang membuat chat baru, menempel, dan menekan kirim.
    public static final String EXTRA_COMMAND_MODE = "command_mode";
    public static final String EXTRA_COMMAND_TITLE = "command_title";
    public static final String EXTRA_COMMAND_TARGET = "command_target";
    public static final String EXTRA_COMMAND_TEXT = "command_text";

    public static final String RESULT_PROFILE = "result_profile";
    public static final String RESULT_LOGIN_CONFIRMED = "result_login_confirmed";
    public static final String RESULT_NAME = "result_name";
    public static final String RESULT_INITIAL = "result_initial";
    public static final String RESULT_COLOR = "result_color";
    public static final String RESULT_LABEL = "result_label";
    public static final String RESULT_COMMAND_ACTION = "result_command_action";
    // v3.0: persentase terdeteksi dari teks Usage yang tampil (-1 = tidak ada).
    public static final String RESULT_USAGE_PERCENT = "result_usage_percent";
    public static final String RESULT_USAGE_AT = "result_usage_at";

    private static final String MUSE_URL = "https://muse.ai";
    private static final int REQ_FILE_CHOOSER = 7001;
    private static final int REQ_DOWNLOAD_PERMISSIONS = 7002;

    private boolean isNew;
    private String commandMode = ""; // "" | "send" | "check"
    private String commandTitle = "";
    private String commandTarget = Logic.defaultTargetChat();
    private String commandText = "";
    private boolean commandBannerHidden;
    private LinearLayout commandBanner;
    private boolean dark = true;
    private boolean isolated;
    private String profileName = "";
    private String accountName = "";

    private int cBg, cSurface, cText, cMuted, cAccent, cOnAccent, cBorder;

    private static final String PREF_FULLSCREEN = "fullscreen_web";
    private static final String PREF_SEEN_FULLSCREEN_HINT = "seen_fullscreen_hint";

    private LinearLayout rootLayout;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private TextView warnBanner;
    private Button floatingPill;
    private Button primaryButton;
    private boolean fullscreen;
    private boolean keyboardVisible;
    private int insetTop, insetBottom, insetLeft, insetRight, imeBottom;

    private WebView webView;
    private WebView popupWebView;
    private FrameLayout popupHost;
    private FrameLayout webHost;
    private LinearLayout errorOverlay;
    private TextView errorText;
    private TextView subtitle;
    private ProgressBar progress;
    private ValueCallback<Uri[]> fileCallback;
    private boolean finished;
    private boolean renderGone;
    // v3.0: hasil deteksi persentase dari teks Usage yang tampil.
    private int detectedUsagePercent = Logic.USAGE_UNKNOWN;
    private long detectedUsageAt;
    private boolean usageScanActive;
    private final Runnable usageScanRunnable = new Runnable() {
        @Override
        public void run() {
            if (!usageScanActive || finished) return;
            scanVisibleUsage();
            uiHandler.postDelayed(this, 2500);
        }
    };

    // Unduhan lokal (v2.1) + hook blob (v2.9)
    private Downloads.Request pendingDownload;
    private WeakReference<WebView> pendingDownloadSource;
    private Downloads.BlobCapture activeBlobCapture;
    private BlobSession activeBlobSession;
    private Downloads.BlobCapture pendingBlobCapture;
    private String pendingBlobName;
    private volatile long lastBlobChunkAt;
    private boolean failDialogShowing;
    private boolean documentStartSupported;
    private boolean webMessageSupported;
    /** Kanal pesan per frame muse.ai (frameId -> proxy balas). */
    private final Map<String, FrameChannel> frameChannels =
            new LinkedHashMap<>();
    /** Pemberitahuan klik unduh blob terakhir dari hook. */
    private final List<ClickNotice> clickNotices = new ArrayList<>();
    /** Mengunci transisi sesi blob (bridge jalan di thread JavaBridge). */
    private final Object blobLock = new Object();
    private final android.os.Handler uiHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    /** Satu frame yang memasang hook dan bisa diminta membaca blob-nya. */
    private static final class FrameChannel {
        String frameId;
        JavaScriptReplyProxy proxy;
        String originHost = "";
        boolean mainFrame;
        WeakReference<WebView> webView;
        long atMs;
    }

    /** Klik anchor blob yang dilihat hook (URL + nama download asli). */
    private static final class ClickNotice {
        String url;
        String name = "";
        String frameId;
        WeakReference<WebView> webView;
        long atMs;
    }

    /**
     * Satu tangkapan blob berjalan: dua jalur baca yang mungkin (frame
     * asal klik via kanal pesan, frame utama via bridge), meta pertama
     * mengunci jalurnya, gagal hanya bila kedua jalur gagal.
     */
    private final class BlobSession {
        Downloads.BlobCapture capture;
        Downloads.Request request;
        String token;
        String url;
        WeakReference<WebView> source;
        String expectedFrameId;
        int framePath = Logic.PATH_NOT_STARTED;
        int mainPath = Logic.PATH_NOT_STARTED;
        int lockedPath = Logic.SRC_NONE;
        String frameError;
        String mainError;
        WeakReference<EditText> nameInput;
        String initialDialogName = "";
    }

    // ---------- lifecycle ----------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent i = getIntent();
        isNew = "new".equals(i.getStringExtra(EXTRA_MODE));
        profileName = i.getStringExtra(EXTRA_PROFILE);
        if (profileName == null) profileName = "";
        accountName = i.getStringExtra(EXTRA_NAME);
        if (accountName == null || accountName.isEmpty()) {
            accountName = isNew ? "Akun baru" : "Akun";
        }
        dark = i.getBooleanExtra(EXTRA_DARK, true);
        fullscreen = Logic.resolveFullscreenPref(
                getSharedPreferences("multi_muse", MODE_PRIVATE)
                        .contains(PREF_FULLSCREEN)
                        ? getSharedPreferences("multi_muse", MODE_PRIVATE)
                                .getBoolean(PREF_FULLSCREEN, false)
                        : null);
        commandMode = i.getStringExtra(EXTRA_COMMAND_MODE);
        if (commandMode == null) commandMode = "";
        commandTitle = i.getStringExtra(EXTRA_COMMAND_TITLE);
        if (commandTitle == null) commandTitle = "";
        commandTarget = Logic.normalizeTargetChat(
                i.getStringExtra(EXTRA_COMMAND_TARGET));
        commandText = i.getStringExtra(EXTRA_COMMAND_TEXT);
        if (commandText == null) commandText = "";
        isolated = i.getBooleanExtra(EXTRA_ISOLATED, false)
                && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
        applyPalette();
        buildUi();
        applySystemBars();
        refreshChrome();
        if (fullscreen) {
            toast("Mode layar penuh. Ketuk pill \u2713\u22ee di tepi kanan "
                    + "untuk menampilkan bar lagi.");
        } else if (!getSharedPreferences("multi_muse", MODE_PRIVATE)
                .getBoolean(PREF_SEEN_FULLSCREEN_HINT, false)) {
            getSharedPreferences("multi_muse", MODE_PRIVATE).edit()
                    .putBoolean(PREF_SEEN_FULLSCREEN_HINT, true).apply();
            toast("Ketuk tombol \u26f6 di bar atas untuk layar penuh.");
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::handleBack);
        }
        webView.loadUrl(MUSE_URL);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopUsageScan();
        flushCookies();
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
        startUsageScan();
    }

    // ---------- deteksi persentase dari teks Usage yang tampil (v3.0) ----------

    private void startUsageScan() {
        if (usageScanActive) return;
        usageScanActive = true;
        uiHandler.postDelayed(usageScanRunnable, 1200);
    }

    private void stopUsageScan() {
        usageScanActive = false;
        uiHandler.removeCallbacks(usageScanRunnable);
    }

    /**
     * Pindai teks yang sedang tampil di frame utama muse.ai.
     * Skrip hanya mengembalikan potongan di sekitar kata kunci usage;
     * parser konservatif yang memutuskan. Popup login tidak dipindai.
     */
    private void scanVisibleUsage() {
        WebView view = webView;
        if (view == null || popupWebView != null || renderGone) return;
        String url = view.getUrl();
        if (!Logic.isMuseOriginUrl(url)) return;
        try {
            view.evaluateJavascript(UsageScripts.scanScript(), value -> {
                if (finished || value == null || "null".equals(value)) return;
                String snippet;
                try {
                    Object parsed = new org.json.JSONTokener(value).nextValue();
                    snippet = parsed instanceof String ? (String) parsed : "";
                } catch (Exception e) {
                    return;
                }
                int percent = Logic.parseWeeklyUsagePercent(snippet);
                if (percent == Logic.USAGE_UNKNOWN) return;
                boolean changed = percent != detectedUsagePercent;
                detectedUsagePercent = percent;
                detectedUsageAt = System.currentTimeMillis();
                if (changed) {
                    toast(accountName + ": " + percent + "%");
                }
            });
        } catch (Exception ignored) {
            // Halaman sedang berpindah; pemindaian berikutnya mencoba lagi.
        }
    }

    /** Lampirkan hasil deteksi persentase ke intent hasil. */
    private void putUsageResult(Intent data) {
        data.putExtra(RESULT_USAGE_PERCENT, detectedUsagePercent);
        data.putExtra(RESULT_USAGE_AT, detectedUsageAt);
    }

    @Override
    protected void onDestroy() {
        stopUsageScan();
        if (activeBlobCapture != null && !activeBlobCapture.isDone()) {
            // Sumber blob: adalah halaman di layar ini; layar ditutup di
            // tengah pembacaan = tangkapan dibatalkan. Yang sudah tertangkap
            // utuh dan sedang disimpan tetap diselesaikan (lihat Downloads).
            activeBlobCapture.abortForPageClosed();
        }
        activeBlobCapture = null;
        activeBlobSession = null;
        synchronized (blobLock) {
            frameChannels.clear();
            clickNotices.clear();
        }
        destroyWebView(popupWebView);
        popupWebView = null;
        destroyWebView(webView);
        webView = null;
        super.onDestroy();
    }

    private void destroyWebView(WebView w) {
        if (w == null) return;
        try {
            if (w.getParent() instanceof ViewGroup) {
                ((ViewGroup) w.getParent()).removeView(w);
            }
            w.stopLoading();
            w.setWebViewClient(null);
            w.setWebChromeClient(null);
            w.destroy();
        } catch (Exception ignored) {
        }
    }

    @Override
    @Deprecated
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (finished) return;
        if (popupWebView != null) {
            if (popupWebView.canGoBack()) popupWebView.goBack();
            else closePopup();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        if (fullscreen) {
            setFullscreen(false);
            return;
        }
        if (!commandMode.isEmpty()) finishCommand("closed");
        else if (isNew) confirmCancelNew();
        else finishExisting(false);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updatePrimaryLabel();
        if (rootLayout != null) rootLayout.requestApplyInsets();
    }

    // ---------- tema & helper ----------

    private void applyPalette() {
        if (dark) {
            cBg = 0xFF0A1122; cSurface = 0xFF16203D; cText = 0xFFF2F5FF;
            cMuted = 0xFFA9B6D3; cAccent = 0xFF2DD4BF; cOnAccent = 0xFF04211C;
            cBorder = 0xFF2A3A66;
        } else {
            cBg = 0xFFF3F6FB; cSurface = 0xFFFFFFFF; cText = 0xFF0F1B33;
            cMuted = 0xFF55677F; cAccent = 0xFF0D9488; cOnAccent = 0xFFFFFFFF;
            cBorder = 0xFFD8E2EF;
        }
        getWindow().setStatusBarColor(cBg);
        getWindow().setNavigationBarColor(cBg);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        return g;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private Button barButton(String label, int fill, int fg, String desc) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(15);
        b.setTextColor(fg);
        b.setTypeface(Typeface.create("sans", Typeface.BOLD));
        b.setAllCaps(false);
        b.setBackground(rounded(fill, 16));
        b.setMinHeight(dp(48));
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setContentDescription(desc);
        return b;
    }

    private Button iconButton(String glyph, String desc) {
        Button b = new Button(this);
        b.setText(glyph);
        b.setTextSize(20);
        b.setTextColor(cText);
        b.setAllCaps(false);
        b.setBackground(rounded(cSurface, 14));
        b.setMinWidth(dp(48));
        b.setMinHeight(dp(48));
        b.setPadding(0, 0, 0, 0);
        b.setContentDescription(desc);
        return b;
    }

    // ---------- UI ----------

    private void buildUi() {
        // v2.2: chrome ramping agar halaman Muse tampil semaksimal mungkin.
        // Bar atas 56dp satu baris, bar bawah 64dp satu baris, progress
        // melayang di atas WebView (0dp), penjelasan pindah ke dialog Info.
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(cBg);
        rootLayout.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        WindowInsets.Type.systemBars()
                                | WindowInsets.Type.displayCutout());
                insetTop = sys.top;
                insetBottom = sys.bottom;
                insetLeft = sys.left;
                insetRight = sys.right;
                imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
            } else {
                insetTop = insets.getSystemWindowInsetTop();
                insetBottom = insets.getSystemWindowInsetBottom();
                insetLeft = insets.getSystemWindowInsetLeft();
                insetRight = insets.getSystemWindowInsetRight();
                imeBottom = 0; // adjustResize menangani keyboard di API lama
            }
            float density = getResources().getDisplayMetrics().density;
            keyboardVisible = Logic.isKeyboardVisible(
                    Math.round(imeBottom / density),
                    Math.round(insetBottom / density));
            refreshChrome();
            return WindowInsets.CONSUMED;
        });

        // ---- Bar atas ramping (56dp) ----
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(4), dp(4), dp(4), dp(4));
        topBar.setBackgroundColor(cBg);

        Button back = iconButton("←", isNew
                ? "Kembali / batalkan tambah akun"
                : "Kembali ke daftar akun");
        back.setOnClickListener(v -> handleBack());
        topBar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(isNew ? "Login akun baru" : accountName, 16, cText, true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(title);
        subtitle = text("muse.ai", 11, cMuted, false);
        subtitle.setMaxLines(1);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(subtitle);
        LinearLayout.LayoutParams titlesP = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        titlesP.leftMargin = dp(6);
        titlesP.rightMargin = dp(2);
        topBar.addView(titles, titlesP);

        Button refresh = iconButton("⟳", "Muat ulang halaman");
        refresh.setOnClickListener(v -> {
            hideError();
            if (popupWebView != null) popupWebView.reload();
            else if (webView != null) webView.reload();
        });
        topBar.addView(refresh, new LinearLayout.LayoutParams(dp(48), dp(48)));

        Button full = iconButton("⛶", "Layar penuh: sembunyikan bar aplikasi "
                + "agar halaman Muse memenuhi layar");
        full.setOnClickListener(v -> setFullscreen(true));
        topBar.addView(full, new LinearLayout.LayoutParams(dp(48), dp(48)));

        Button menu = iconButton("⋮", "Menu lain: info, browser, selesai, tutup");
        menu.setOnClickListener(this::showMenu);
        topBar.addView(menu, new LinearLayout.LayoutParams(dp(48), dp(48)));

        rootLayout.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        if (!isolated) {
            // Peringatan sesi berbagi tetap terlihat, tapi satu baris ramping.
            warnBanner = text("⚠ Sesi slot ini berbagi dengan slot lain — ketuk info",
                    13, 0xFFB45309, true);
            warnBanner.setMaxLines(1);
            warnBanner.setEllipsize(TextUtils.TruncateAt.END);
            warnBanner.setGravity(Gravity.CENTER_VERTICAL);
            warnBanner.setPadding(dp(16), 0, dp(16), 0);
            warnBanner.setMinHeight(dp(48));
            warnBanner.setBackgroundColor(dark ? 0xFF3A2A08 : 0xFFFEF3C7);
            warnBanner.setClickable(true);
            warnBanner.setFocusable(true);
            warnBanner.setContentDescription("Peringatan: sesi slot ini berbagi "
                    + "dengan slot lain. Ketuk untuk info lengkap.");
            warnBanner.setOnClickListener(v -> dialogInfo());
            rootLayout.addView(warnBanner, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        }

        // ---- Area WebView (mengambil semua sisa ruang) ----
        webHost = new FrameLayout(this);
        webView = createWebView();
        webHost.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildErrorOverlay();

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(0);
        FrameLayout.LayoutParams progressP = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        progressP.gravity = Gravity.TOP;
        webHost.addView(progress, progressP);

        // Pill melayang jalan keluar mode layar penuh: tepi kanan tengah,
        // jauh dari message box + navigasi bawah Muse.
        floatingPill = new Button(this);
        floatingPill.setText("✓\n⋮");
        floatingPill.setTextSize(15);
        floatingPill.setTextColor(cText);
        floatingPill.setTypeface(Typeface.create("sans", Typeface.BOLD));
        floatingPill.setAllCaps(false);
        floatingPill.setPadding(0, dp(4), 0, dp(4));
        GradientDrawable pillBg = rounded(cSurface, 24);
        pillBg.setStroke(dp(1), cAccent);
        floatingPill.setBackground(pillBg);
        floatingPill.setAlpha(0.82f);
        floatingPill.setContentDescription("Tampilkan bar aplikasi lagi "
                + "(keluar layar penuh) untuk Selesai, Tutup, atau menu lain");
        floatingPill.setOnClickListener(v -> setFullscreen(false));
        FrameLayout.LayoutParams pillP = new FrameLayout.LayoutParams(dp(48), dp(64));
        pillP.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        pillP.rightMargin = dp(6);
        webHost.addView(floatingPill, pillP);

        if (!commandMode.isEmpty()) buildCommandBanner();

        rootLayout.addView(webHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // ---- Bar bawah satu baris ramping (64dp) ----
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bottomBar.setBackgroundColor(cBg);

        primaryButton = barButton("", 0xFF2DD4BF, 0xFF04211C,
                isNew ? "Saya sudah login, simpan akun baru ini"
                        : "Selesai dan tandai akun ini sudah login");
        updatePrimaryLabel();
        primaryButton.setOnClickListener(v -> doPrimary());
        bottomBar.addView(primaryButton, new LinearLayout.LayoutParams(
                0, dp(48), 1));

        Button close = barButton(isNew ? "Batal" : "Tutup", cSurface, cText,
                isNew ? "Batalkan tambah akun, jangan simpan"
                        : "Tutup tanpa menandai login");
        close.setTextSize(14);
        close.setMinWidth(dp(72));
        close.setOnClickListener(v -> {
            if (!commandMode.isEmpty()) finishCommand("closed");
            else if (isNew) confirmCancelNew();
            else finishExisting(false);
        });
        LinearLayout.LayoutParams closeP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        closeP.leftMargin = dp(8);
        bottomBar.addView(close, closeP);

        Button browser = barButton("Browser", cSurface, cText,
                "Buka halaman ini di browser (jalan keluar bila login "
                        + "ditolak di aplikasi)");
        browser.setTextSize(14);
        browser.setMinWidth(dp(84));
        browser.setOnClickListener(v -> openInBrowser());
        LinearLayout.LayoutParams browserP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        browserP.leftMargin = dp(8);
        bottomBar.addView(browser, browserP);

        rootLayout.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

        setContentView(rootLayout);
        rootLayout.requestApplyInsets();
    }

    private boolean isCommandSend() { return "send".equals(commandMode); }

    /**
     * Banner pengingat Ruang Perintah: melayang di atas WebView (tidak
     * menjepit halaman), bisa disembunyikan, hilang di layar penuh dan
     * saat keyboard tampil. Bukan otomasi: pengguna yang membuat chat
     * baru, menempel, dan menekan kirim sendiri.
     */
    private void buildCommandBanner() {
        commandBanner = new LinearLayout(this);
        commandBanner.setOrientation(LinearLayout.VERTICAL);
        commandBanner.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable bg = rounded(cSurface, 18);
        bg.setStroke(dp(1), cAccent);
        commandBanner.setBackground(bg);
        commandBanner.setAlpha(0.97f);
        commandBanner.setElevation(dp(6));

        String targetText;
        if (Logic.TARGET_CHAT_BARU.equals(commandTarget)) {
            targetText = "chat baru \u2018" + commandTitle + "\u2019";
        } else {
            targetText = Logic.targetChatLabel(commandTarget).toLowerCase();
        }
        String msg = isCommandSend()
                ? "Target: " + targetText + " \u2014 perintah sudah tersalin. "
                        + (Logic.TARGET_CHAT_BARU.equals(commandTarget)
                                ? "Buat chat baru, tempel, lalu kirim."
                                : "Tempel lalu kirim.")
                : "Cek laporan \u2018" + commandTitle + "\u2019 di " + targetText
                        + ", salin laporannya, lalu kembali untuk menempelnya "
                        + "di papan antrean.";
        TextView label = text(msg, 14, cText, true);
        label.setMaxLines(3);
        label.setEllipsize(TextUtils.TruncateAt.END);
        commandBanner.addView(label);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rowP.topMargin = dp(8);
        Button copy = barButton("Salin lagi", cBg, cText,
                "Salin lagi perintah ke clipboard");
        copy.setTextSize(14);
        copy.setOnClickListener(v -> copyCommandText());
        row.addView(copy, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button done = barButton(isCommandSend() ? "\u2713 Sudah terkirim" : "\u2713 Selesai cek",
                0xFF2DD4BF, 0xFF04211C,
                isCommandSend()
                        ? "Tandai perintah sudah saya kirim dan kembali ke papan antrean"
                        : "Selesai mengecek, kembali ke papan antrean");
        done.setTextSize(14);
        done.setOnClickListener(v -> finishCommand(isCommandSend() ? "sent" : "checked"));
        LinearLayout.LayoutParams doneP = new LinearLayout.LayoutParams(0, dp(48), 1.2f);
        doneP.leftMargin = dp(8);
        row.addView(done, doneP);
        Button hide = iconButton("\u2715", "Sembunyikan pengingat perintah");
        hide.setOnClickListener(v -> {
            commandBannerHidden = true;
            refreshChrome();
            toast("Pengingat disembunyikan. Tombol "
                    + (isCommandSend() ? "Sudah terkirim" : "Selesai cek")
                    + " tetap ada di bar bawah dan menu \u22ee.");
        });
        LinearLayout.LayoutParams hideP = new LinearLayout.LayoutParams(dp(48), dp(48));
        hideP.leftMargin = dp(8);
        row.addView(hide, hideP);
        commandBanner.addView(row, rowP);

        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.gravity = Gravity.TOP;
        bp.setMargins(dp(10), dp(10), dp(10), 0);
        webHost.addView(commandBanner, bp);
    }

    private void copyCommandText() {
        try {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(
                        "Perintah Multi Muse", commandText));
                toast("Perintah tersalin lagi.");
                return;
            }
        } catch (Exception ignored) {
        }
        toast("Tidak dapat menyalin ke clipboard.");
    }

    private void finishCommand(String action) {
        if (finished) return;
        finished = true;
        flushCookies();
        Intent data = new Intent();
        data.putExtra(RESULT_PROFILE, profileName);
        data.putExtra(RESULT_LOGIN_CONFIRMED, "sent".equals(action));
        data.putExtra(RESULT_COMMAND_ACTION, action);
        putUsageResult(data);
        setResult(RESULT_OK, data);
        finish();
    }

    private void doPrimary() {
        if (!commandMode.isEmpty()) {
            finishCommand(isCommandSend() ? "sent" : "checked");
        } else if (isNew) dialogSaveNewAccount();
        else finishExisting(true);
    }

    private void updatePrimaryLabel() {
        if (primaryButton == null) return;
        int widthDp = getResources().getConfiguration().screenWidthDp;
        float fontScale = getResources().getConfiguration().fontScale;
        if (!commandMode.isEmpty()) {
            boolean compact = widthDp < 400 || fontScale > 1.15f;
            primaryButton.setText(isCommandSend()
                    ? (compact ? "\u2713 Terkirim" : "\u2713 Sudah terkirim")
                    : (compact ? "\u2713 Selesai cek" : "\u2713 Selesai cek laporan"));
            primaryButton.setContentDescription(isCommandSend()
                    ? "Tandai perintah sudah saya kirim dan kembali ke papan antrean"
                    : "Selesai mengecek laporan, kembali ke papan antrean");
            return;
        }
        primaryButton.setText(Logic.primaryActionLabel(isNew, widthDp, fontScale));
    }

    /** Terapkan visibilitas bar/pill + padding insets sesuai mode saat ini. */
    private void refreshChrome() {
        if (rootLayout == null) return;
        if (topBar != null) {
            topBar.setVisibility(Logic.topBarVisible(fullscreen)
                    ? View.VISIBLE : View.GONE);
        }
        if (warnBanner != null) {
            warnBanner.setVisibility(!fullscreen ? View.VISIBLE : View.GONE);
        }
        if (bottomBar != null) {
            bottomBar.setVisibility(
                    Logic.bottomBarVisible(fullscreen, keyboardVisible)
                            ? View.VISIBLE : View.GONE);
        }
        if (commandBanner != null) {
            commandBanner.setVisibility(
                    !commandBannerHidden && !fullscreen && !keyboardVisible
                            ? View.VISIBLE : View.GONE);
            if (commandBanner.getVisibility() == View.VISIBLE) {
                commandBanner.bringToFront();
            }
        }
        if (floatingPill != null) {
            floatingPill.setVisibility(Logic.floatingPillVisible(fullscreen)
                    ? View.VISIBLE : View.GONE);
            if (fullscreen) floatingPill.bringToFront();
        }
        int top = fullscreen ? 0 : insetTop;
        int bottom = keyboardVisible ? imeBottom
                : (fullscreen ? 0 : insetBottom);
        rootLayout.setPadding(insetLeft, top, insetRight, bottom);
    }

    private void setFullscreen(boolean on) {
        fullscreen = on;
        getSharedPreferences("multi_muse", MODE_PRIVATE).edit()
                .putBoolean(PREF_FULLSCREEN, on).apply();
        applySystemBars();
        refreshChrome();
        if (rootLayout != null) rootLayout.requestApplyInsets();
        if (on) {
            toast("Layar penuh. Ketuk pill ✓⋮ di tepi kanan untuk bar lagi.");
        }
    }

    private void applySystemBars() {
        boolean on = fullscreen;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller =
                    getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (on) {
                    controller.hide(WindowInsets.Type.statusBars()
                            | WindowInsets.Type.navigationBars());
                } else {
                    controller.show(WindowInsets.Type.statusBars()
                            | WindowInsets.Type.navigationBars());
                }
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (on) {
                flags |= View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    private void showMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        if (!commandMode.isEmpty()) {
            popup.getMenu().add(0, 6, 0, isCommandSend()
                    ? "✓ Sudah terkirim" : "✓ Selesai cek laporan");
            popup.getMenu().add(0, 7, 1, "Salin perintah lagi");
            if (commandBannerHidden) {
                popup.getMenu().add(0, 8, 2, "Tampilkan pengingat perintah");
            }
        }
        popup.getMenu().add(0, 1, 3, "⛶ Layar penuh");
        popup.getMenu().add(0, 2, 1, isNew
                ? "✓ Sudah login — simpan akun"
                : "✓ Selesai — saya sudah login");
        popup.getMenu().add(0, 3, 2, "Buka di browser");
        popup.getMenu().add(0, 4, 3, "Info & keamanan");
        popup.getMenu().add(0, 5, 4, isNew ? "Batalkan tambah akun" : "Tutup");
        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: setFullscreen(true); return true;
                case 2: doPrimary(); return true;
                case 3: openInBrowser(); return true;
                case 4: dialogInfo(); return true;
                case 5:
                    if (!commandMode.isEmpty()) finishCommand("closed");
                    else if (isNew) confirmCancelNew();
                    else finishExisting(false);
                    return true;
                case 6:
                    finishCommand(isCommandSend() ? "sent" : "checked");
                    return true;
                case 7: copyCommandText(); return true;
                case 8:
                    commandBannerHidden = false;
                    refreshChrome();
                    return true;
                default: return false;
            }
        });
        popup.show();
    }

    /** Info yang dulu memenuhi layar permanen, sekarang di dialog. */
    private void dialogInfo() {
        StringBuilder msg = new StringBuilder();
        if (isolated) {
            msg.append(isNew
                    ? "Login/daftar dulu di halaman resmi ini. Akun baru "
                            + "tersimpan setelah Anda menekan tombol simpan.\n\n"
                    : "Sesi akun ini tersimpan terpisah dari slot lain "
                            + "di perangkat ini.\n\n");
        } else {
            msg.append("⚠ WebView perangkat ini tidak mendukung profil "
                    + "terpisah, jadi sesi login slot ini berbagi dengan "
                    + "slot lain. Perbarui Android System WebView/Chrome "
                    + "agar tiap akun terpisah.\n\n");
        }
        if (!commandMode.isEmpty()) {
            msg.append("Ruang Perintah: aplikasi hanya menyalin perintah "
                    + "dan menampilkan pengingat. Anda sendiri yang membuat "
                    + "chat baru, menempel, menekan kirim, dan mengecek "
                    + "laporannya.\n\n");
        }
        msg.append("Login hanya di halaman resmi yang tampil "
                + "(periksa alamat host di bar atas). Bila penyedia login, "
                + "misalnya Google, menolak masuk dari dalam aplikasi, "
                + "gunakan \"Browser\".\n\n"
                + "Berkas yang Anda unduh di sini tersimpan lokal di folder "
                + "Download/Multi Muse.\n\n"
                + "Layar penuh: ketuk tombol ⛶ di bar atas. Untuk keluar, "
                + "ketuk pill ✓⋮ di tepi kanan tengah layar, tekan tombol "
                + "kembali HP, atau usap dari tepi layar. Pilihan mode ini "
                + "diingat aplikasi.\n\n"
                + "Saat keyboard tampil, bar bawah aplikasi disembunyikan "
                + "otomatis agar kotak pesan Muse tidak tertutup.");
        new AlertDialog.Builder(this)
                .setTitle("Info layar akun")
                .setMessage(msg.toString())
                .setPositiveButton("Mengerti", null)
                .show();
    }


    private void buildErrorOverlay() {
        errorOverlay = new LinearLayout(this);
        errorOverlay.setOrientation(LinearLayout.VERTICAL);
        errorOverlay.setGravity(Gravity.CENTER);
        errorOverlay.setPadding(dp(28), dp(28), dp(28), dp(28));
        errorOverlay.setBackgroundColor(cBg);
        errorOverlay.setVisibility(View.GONE);
        errorOverlay.addView(text("Halaman tidak dapat dimuat", 20, cText, true));
        errorText = text("", 15, cMuted, false);
        errorText.setGravity(Gravity.CENTER);
        errorText.setPadding(0, dp(10), 0, dp(18));
        errorOverlay.addView(errorText);
        Button retry = barButton("Coba lagi", 0xFF2DD4BF, 0xFF04211C,
                "Coba muat ulang halaman");
        retry.setOnClickListener(v -> {
            hideError();
            if (renderGone) recreate(); // WebView lama sudah mati, buat ulang
            else if (webView != null) webView.reload();
        });
        errorOverlay.addView(retry, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Button browser = barButton("Buka di browser", cSurface, cText,
                "Buka muse.ai di browser");
        browser.setOnClickListener(v -> openInBrowser());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(10);
        errorOverlay.addView(browser, bp);
        webHost.addView(errorOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void showError(String message) {
        if (errorOverlay == null) return;
        errorText.setText(message);
        errorOverlay.setVisibility(View.VISIBLE);
        errorOverlay.bringToFront();
    }

    private void hideError() {
        if (errorOverlay != null) errorOverlay.setVisibility(View.GONE);
    }

    // ---------- WebView ----------

    private WebView createWebView() {
        WebView w = new WebView(this);
        if (isolated && Logic.isOwnProfileName(profileName)) {
            // Profil terisolasi per slot: cookie & storage terpisah.
            // Harus dipasang sebelum halaman apa pun dimuat.
            WebViewCompat.setProfile(w, profileName);
        }
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        // User-agent bawaan WebView, TIDAK dipalsukan.

        CookieManager cookies = cookieManager();
        cookies.setAcceptCookie(true);
        // Cookie pihak ketiga diperlukan alur login resmi (mis. Google).
        cookies.setAcceptThirdPartyCookies(w, true);

        w.setWebViewClient(new Client());
        w.setWebChromeClient(new Chrome());
        // Unduhan ditangani DI DALAM aplikasi dan disimpan lokal ke
        // Download/Multi Muse (v2.1), bukan dilempar ke browser eksternal
        // yang tidak membawa sesi login slot ini.
        w.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                onDownloadRequested(w, url, userAgent, contentDisposition,
                        mimeType, contentLength));
        // Bridge khusus blob jalur frame utama: hanya menerima potongan
        // bertoken acak untuk unduhan yang baru pengguna klik.
        w.addJavascriptInterface(new BlobBridge(), BlobScripts.BRIDGE_OBJECT);
        installBlobHook(w);
        return w;
    }

    /**
     * Pasang hook penahan blob SEBELUM halaman membuat blob (v2.9):
     * document-start script + kanal pesan per frame, keduanya hanya
     * untuk origin muse.ai dan subdomain-nya (termasuk subframe di
     * origin itu). Origin lain tidak dipasangi hook dan tidak bisa
     * memakai kanal pesan. Bila fitur tidak didukung WebView perangkat,
     * cadangan suntikan onPageStarted/onPageFinished di frame utama
     * (lihat Client) dan jalur fetch/XHR lama tetap dipakai.
     */
    private void installBlobHook(WebView w) {
        webMessageSupported = WebViewFeature.isFeatureSupported(
                WebViewFeature.WEB_MESSAGE_LISTENER);
        if (webMessageSupported) {
            try {
                WebViewCompat.addWebMessageListener(w,
                        BlobScripts.MESSAGE_OBJECT,
                        BlobScripts.allowedOrigins(),
                        new BlobMessageListener());
            } catch (Exception e) {
                webMessageSupported = false;
            }
        }
        documentStartSupported = WebViewFeature.isFeatureSupported(
                WebViewFeature.DOCUMENT_START_SCRIPT);
        if (documentStartSupported) {
            try {
                WebViewCompat.addDocumentStartJavaScript(w,
                        BlobScripts.hookScript(),
                        BlobScripts.allowedOrigins());
            } catch (Exception e) {
                documentStartSupported = false;
            }
        }
    }

    /**
     * Kanal pesan frame muse.ai -> aplikasi. Hanya menerima: siap,
     * pemberitahuan klik unduh blob (URL + nama, tanpa isi), dan
     * meta/potongan/selesai/gagal bertoken untuk unduhan yang aplikasi
     * sendiri minta dari frame itu. Origin diperiksa ulang di sini
     * walaupun daftar origin sudah membatasinya.
     */
    private class BlobMessageListener
            implements WebViewCompat.WebMessageListener {
        @Override
        public void onPostMessage(WebView view, WebMessageCompat message,
                                  Uri sourceOrigin, boolean isMainFrame,
                                  JavaScriptReplyProxy replyProxy) {
            try {
                if (sourceOrigin == null
                        || !"https".equals(sourceOrigin.getScheme())
                        || !Logic.isMuseHost(sourceOrigin.getHost())) {
                    return;
                }
                String data = message.getData();
                if (data == null || data.length() > 600_000) return;
                JSONObject o = new JSONObject(data);
                String type = o.optString("type", "");
                String frameId = o.optString("frame", "");
                if (frameId.isEmpty() || frameId.length() > 64) return;
                rememberFrameChannel(view, frameId, replyProxy,
                        sourceOrigin.getHost(), isMainFrame);
                if ("ready".equals(type)) {
                    return;
                }
                if ("click".equals(type)) {
                    onBlobClickNotice(view, frameId,
                            o.optString("url", ""), o.optString("name", ""));
                    return;
                }
                String token = o.optString("token", "");
                if ("meta".equals(type)) {
                    onBlobMeta(Logic.SRC_HELD_FRAME, frameId, token,
                            o.optLong("size", -1), o.optString("mime", ""),
                            o.optString("name", ""),
                            o.optString("source", ""));
                } else if ("chunk".equals(type)) {
                    onBlobChunk(Logic.SRC_HELD_FRAME, frameId, token,
                            o.optString("data", ""));
                } else if ("complete".equals(type)) {
                    onBlobComplete(Logic.SRC_HELD_FRAME, frameId, token);
                } else if ("fail".equals(type)) {
                    onBlobPathFail(Logic.SRC_HELD_FRAME, frameId, token,
                            o.optString("code", ""));
                }
            } catch (Exception ignored) {
                // Pesan rusak dari halaman diabaikan; unduhan yang sah
                // tetap dijaga watchdog dan jalur cadangan.
            }
        }
    }

    private void rememberFrameChannel(WebView view, String frameId,
                                      JavaScriptReplyProxy proxy,
                                      String host, boolean isMainFrame) {
        synchronized (blobLock) {
            FrameChannel ch = frameChannels.get(frameId);
            if (ch == null) {
                ch = new FrameChannel();
                ch.frameId = frameId;
                frameChannels.put(frameId, ch);
                while (frameChannels.size() > 32) {
                    Iterator<String> it = frameChannels.keySet().iterator();
                    it.next();
                    it.remove();
                }
            }
            ch.proxy = proxy;
            ch.originHost = host == null ? "" : host;
            ch.mainFrame = isMainFrame;
            ch.webView = new WeakReference<>(view);
            ch.atMs = System.currentTimeMillis();
        }
    }

    private CookieManager cookieManager() {
        if (isolated && Logic.isOwnProfileName(profileName)) {
            Profile profile = ProfileStore.getInstance().getOrCreateProfile(profileName);
            return profile.getCookieManager();
        }
        return CookieManager.getInstance();
    }

    private void flushCookies() {
        try {
            cookieManager().flush();
        } catch (Exception ignored) {
        }
    }

    private void updateSubtitle(String url) {
        if (subtitle == null || url == null) return;
        try {
            String host = Uri.parse(url).getHost();
            subtitle.setText(host != null ? host : url);
        } catch (Exception ignored) {
        }
    }

    private class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return handleUrl(request.getUrl());
        }

        @SuppressWarnings("deprecation")
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleUrl(Uri.parse(url));
        }

        private boolean handleUrl(Uri uri) {
            if (uri == null) return true;
            String scheme = uri.getScheme();
            if ("http".equals(scheme) || "https".equals(scheme)
                    || "about".equals(scheme) || "data".equals(scheme)
                    || "blob".equals(scheme)) {
                return false; // muat di WebView (halaman resmi & penyedia loginnya)
            }
            // mailto/tel/sms/intent/aplikasi lain -> serahkan ke sistem.
            try {
                Intent intent;
                if ("intent".equals(scheme)) {
                    intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                    String fallback = intent.getStringExtra("browser_fallback_url");
                    if (intent.resolveActivity(getPackageManager()) == null
                            && fallback != null) {
                        webView.loadUrl(fallback);
                        return true;
                    }
                } else {
                    intent = new Intent(Intent.ACTION_VIEW, uri);
                }
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                toast("Tidak ada aplikasi untuk membuka tautan ini.");
            } catch (Exception e) {
                toast("Tautan tidak dapat dibuka.");
            }
            return true;
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            hideError();
            updateSubtitle(url);
            progress.setVisibility(View.VISIBLE);
            // Cadangan bila document-start tidak didukung: pasang hook
            // sedini mungkin di frame utama muse.ai (idempoten).
            if (!documentStartSupported && Logic.isMuseOriginUrl(url)) {
                view.evaluateJavascript(BlobScripts.hookScript(), null);
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            updateSubtitle(url);
            progress.setVisibility(View.INVISIBLE);
            flushCookies();
            // Sabuk pengaman: pastikan hook terpasang di frame utama
            // muse.ai sebelum pengguna mengklik unduh (idempoten, tidak
            // membungkus ulang bila document-start sudah memasangnya).
            if (Logic.isMuseOriginUrl(url)) {
                view.evaluateJavascript(BlobScripts.hookScript(), null);
            }
        }

        @Override
        public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
            updateSubtitle(url);
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request,
                                    WebResourceError error) {
            if (request.isForMainFrame()) {
                progress.setVisibility(View.INVISIBLE);
                showError("Periksa koneksi internet/VPN Anda, lalu coba lagi.\n("
                        + error.getDescription() + ")");
            }
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel(); // jangan pernah lanjut melewati error sertifikat
            progress.setVisibility(View.INVISIBLE);
            showError("Koneksi tidak aman (sertifikat bermasalah), halaman dibatalkan "
                    + "demi keamanan. Periksa jaringan/VPN Anda lalu coba lagi.");
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            renderGone = true;
            progress.setVisibility(View.INVISIBLE);
            showError("Mesin WebView berhenti. Ketuk Coba lagi untuk memuat ulang.");
            return true;
        }
    }

    private class Chrome extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            progress.setProgress(newProgress);
            progress.setVisibility(newProgress >= 100 ? View.INVISIBLE : View.VISIBLE);
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = callback;
            try {
                startActivityForResult(params.createIntent(), REQ_FILE_CHOOSER);
                return true;
            } catch (Exception e) {
                fileCallback = null;
                toast("Tidak dapat membuka pemilih berkas.");
                return false;
            }
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog,
                                      boolean isUserGesture, Message resultMsg) {
            // Jendela popup (mis. login Google) tetap memakai profil slot yang sama.
            closePopup();
            popupWebView = createWebView();
            popupHost = new FrameLayout(LoginActivity.this);
            popupHost.setBackgroundColor(cBg);
            LinearLayout col = new LinearLayout(LoginActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout bar = new LinearLayout(LoginActivity.this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(dp(12), dp(4), dp(4), dp(4));
            TextView label = text("Jendela login", 16, cText, true);
            bar.addView(label, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button close = iconButton("✕", "Tutup jendela login");
            close.setOnClickListener(v -> closePopup());
            bar.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
            col.addView(bar);
            col.addView(popupWebView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            popupHost.addView(col, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            webHost.addView(popupHost, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(popupWebView);
            resultMsg.sendToTarget();
            return true;
        }

        @Override
        public void onCloseWindow(WebView window) {
            if (window == popupWebView) closePopup();
        }
    }

    private void closePopup() {
        if (popupHost != null && popupHost.getParent() instanceof ViewGroup) {
            ((ViewGroup) popupHost.getParent()).removeView(popupHost);
        }
        popupHost = null;
        destroyWebView(popupWebView);
        popupWebView = null;
        flushCookies();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && fileCallback != null) {
            Uri[] result = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
    }


    // ---------- unduhan lokal (v2.1) ----------

    private void onDownloadRequested(WebView source, String url, String userAgent,
                                     String contentDisposition, String mimeType,
                                     long contentLength) {
        if (url == null || url.isEmpty()) {
            toast("Tautan unduhan tidak valid.");
            return;
        }
        String lower = url.toLowerCase();
        boolean isHttp = lower.startsWith("https://") || lower.startsWith("http://");
        boolean isBlob = lower.startsWith("blob:");
        boolean isData = lower.startsWith("data:");
        if (!isHttp && !isBlob && !isData) {
            // Skema lain (mis. intent:) serahkan ke sistem seperti tautan biasa.
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e) {
                toast("Jenis unduhan ini tidak didukung di dalam aplikasi.");
            }
            return;
        }

        Downloads.Request request = new Downloads.Request();
        request.url = url;
        request.userAgent = userAgent;
        request.isBlob = isBlob;
        request.isData = isData;
        request.mime = mimeType;
        request.contentLength = contentLength;
        if (isData) {
            if (request.mime == null || request.mime.isEmpty()) {
                request.mime = Downloads.dataUrlMime(url);
            }
            if (request.contentLength < 0) {
                request.contentLength = Downloads.dataUrlSize(url);
            }
        }
        String fallback = "unduhan-muse-"
                + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",
                        java.util.Locale.US).format(new java.util.Date());
        // v2.9: nama asli dari atribut download klik anchor (dilihat
        // hook) menang atas nama generik; sanitasi tetap berlaku.
        ClickNotice notice = isBlob ? findClickNotice(source, url) : null;
        request.fileName = isBlob
                ? Logic.resolveBlobFileName(
                        notice != null ? notice.name : "",
                        contentDisposition, request.mime, fallback)
                : Logic.resolveDownloadFileName(
                        url, contentDisposition, request.mime, fallback);

        Downloads.BlobCapture capture = null;
        if (isBlob) {
            // Baca blob SEGERA, sebelum dialog konfirmasi (v2.8), kini
            // dari salinan yang ditahan hook sejak sebelum klik (v2.9)
            // atau cadangan fetch/XHR. Tangkapan masuk cache privat;
            // hanya disimpan ke Download/Multi Muse bila pengguna
            // menekan Unduh, Batal membuang tangkapannya.
            if (activeBlobCapture != null && !activeBlobCapture.isDone()) {
                toast("Unduhan dari halaman sebelumnya masih berjalan. "
                        + "Tunggu selesai dulu.");
                return;
            }
            capture = startBlobCapture(source, request, notice);
            if (capture == null) return;
        }
        dialogConfirmDownload(source, request, capture);
    }

    private void dialogConfirmDownload(WebView source, Downloads.Request request,
                                       Downloads.BlobCapture capture) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));

        EditText nameInput = new EditText(this);
        nameInput.setHint("Nama berkas");
        nameInput.setText(request.fileName);
        nameInput.setSelection(nameInput.getText().length());
        nameInput.setSingleLine(true);
        nameInput.setTextSize(16);
        nameInput.setMinHeight(dp(52));
        nameInput.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(120)});
        nameInput.setContentDescription("Nama berkas hasil unduhan, bisa diubah");
        box.addView(nameInput);

        TextView infoText = text("", 14, cText, false);
        infoText.setPadding(0, dp(10), 0, 0);
        box.addView(infoText);

        if (Logic.isApk(request.fileName, request.mime)) {
            TextView warn = text("⚠ Ini berkas aplikasi (APK). Aplikasi tidak "
                    + "menginstall-nya otomatis. Install hanya bila Anda "
                    + "mempercayai sumbernya; Android akan meminta izin "
                    + "install seperti biasa saat Anda membukanya.",
                    13, 0xFFB45309, true);
            warn.setPadding(0, dp(10), 0, 0);
            box.addView(warn);
        }
        if (request.url.toLowerCase().startsWith("http://")) {
            TextView warn = text("⚠ Koneksi unduhan ini tidak terenkripsi "
                    + "(HTTP, bukan HTTPS), jadi berkas bisa diubah/dilihat "
                    + "di tengah jalan. Lanjut hanya bila Anda yakin.",
                    13, 0xFFB4232E, true);
            warn.setPadding(0, dp(10), 0, 0);
            box.addView(warn);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        boolean[] decided = {false};
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Unduh berkas ini?")
                .setView(scroll)
                .setPositiveButton("Unduh", (d, w) -> {
                    decided[0] = true;
                    String edited = Logic.sanitizeFileName(
                            nameInput.getText().toString());
                    if (edited.isEmpty()) edited = request.fileName;
                    if (Logic.extensionOf(edited).isEmpty()) {
                        String ext = Logic.extensionForMime(request.mime);
                        if (ext.isEmpty()) ext = Logic.extensionOf(request.fileName);
                        if (!ext.isEmpty()) edited = edited + "." + ext;
                    }
                    request.fileName = edited;
                    if (capture != null) {
                        ensurePermissionsThenConfirmBlob(capture, edited);
                        return;
                    }
                    // Cookie sesi slot: hanya untuk unduhan http/https yang
                    // pengguna minta ini, hanya di memori (lihat Downloads).
                    if (!request.isData) {
                        try {
                            request.cookie = cookieManager().getCookie(request.url);
                        } catch (Exception ignored) {
                            request.cookie = null;
                        }
                        request.referer = source != null ? source.getUrl() : null;
                    }
                    ensurePermissionsThenStart(request, source);
                })
                .setNegativeButton("Batal", null)
                .create();
        dialog.setOnDismissListener(d -> {
            // Batal/back/tutup dialog sebelum Unduh: buang tangkapan blob,
            // tidak ada berkas yang masuk Download/Multi Muse.
            if (!decided[0] && capture != null) {
                capture.cancel();
                clearBlobCapture(capture);
            }
        });
        dialog.show();
        if (capture != null) {
            synchronized (blobLock) {
                if (activeBlobSession != null
                        && activeBlobSession.capture == capture) {
                    activeBlobSession.nameInput =
                            new WeakReference<>(nameInput);
                    activeBlobSession.initialDialogName =
                            nameInput.getText().toString();
                }
            }
        }
        updateDownloadDialogInfo(infoText, request, capture, dialog);
    }

    /** Info dialog + status tangkapan blob, diperbarui selagi dialog tampil. */
    private void updateDownloadDialogInfo(TextView infoText,
                                          Downloads.Request request,
                                          Downloads.BlobCapture capture,
                                          AlertDialog dialog) {
        if (!dialog.isShowing()) return;
        StringBuilder info = new StringBuilder();
        info.append("Jenis: ").append(Logic.kindLabel(request.fileName, request.mime));
        long size = capture != null && capture.total() > 0
                ? capture.total() : request.contentLength;
        info.append("\nUkuran: ").append(size > 0
                ? Logic.formatSize(size) : "tidak diketahui");
        info.append("\nTersimpan di: ").append(Downloads.FOLDER_LABEL)
                .append(" (folder dibuat otomatis di penyimpanan lokal HP ini)");
        if (Logic.kindLabel(request.fileName, request.mime).equals("Gambar")
                || Logic.kindLabel(request.fileName, request.mime).equals("Video")) {
            info.append("\nGambar/video juga akan muncul di Galeri.");
        }
        boolean failed = false;
        if (capture != null && capture.source() != Logic.SRC_NONE) {
            info.append("\nSumber: ")
                    .append(Logic.blobSourceLabel(capture.source()));
        }
        if (capture != null) {
            int state = capture.state();
            if (state == Logic.BlobFlow.CAPTURING) {
                info.append("\n\nMenyiapkan berkas dari halaman… ")
                        .append(Logic.formatSize(capture.bytes()))
                        .append(" terbaca. Anda bisa langsung menekan Unduh; "
                                + "berkas disimpan begitu selesai dibaca.");
            } else if (state == Logic.BlobFlow.CAPTURED) {
                info.append("\n\nBerkas sudah siap (")
                        .append(Logic.formatSize(capture.bytes()))
                        .append("). Tekan Unduh untuk menyimpannya.");
            } else if (state == Logic.BlobFlow.FAILED) {
                failed = true;
                info.append("\n\n⚠ ").append(capture.failure() != null
                        ? capture.failure()
                        : "Berkas dari halaman tidak dapat dibaca.");
            }
            if (state == Logic.BlobFlow.CAPTURING) {
                String pending = pendingPathError(capture);
                if (pending != null) {
                    info.append("\nSatu cara baca gagal [kode: ")
                            .append(pending)
                            .append("], mencoba cara lain…");
                }
            }
        }
        infoText.setText(info.toString());
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) positive.setEnabled(!failed);
        if (capture != null && !capture.isDone()
                && capture.state() == Logic.BlobFlow.CAPTURING) {
            infoText.postDelayed(() -> updateDownloadDialogInfo(
                    infoText, request, capture, dialog), 400);
        }
    }

    /**
     * Permission seminimal mungkin: Android 10+ tidak butuh permission
     * storage (MediaStore membuat folder Download/Multi Muse otomatis).
     * Android lama butuh WRITE_EXTERNAL_STORAGE saat unduhan pertama
     * (folder dibuat dengan mkdirs). Notifikasi progres (Android 13+)
     * diminta sopan sekali; ditolak pun unduhan tetap jalan.
     */
    private List<String> neededDownloadPermissions() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                && !getSharedPreferences("multi_muse", MODE_PRIVATE)
                        .getBoolean("asked_notifications", false)) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        return needed;
    }

    private void ensurePermissionsThenStart(Downloads.Request request, WebView source) {
        List<String> needed = neededDownloadPermissions();
        if (needed.isEmpty()) {
            startDownload(request, source);
            return;
        }
        pendingDownload = request;
        pendingDownloadSource = new WeakReference<>(source);
        requestPermissions(needed.toArray(new String[0]),
                REQ_DOWNLOAD_PERMISSIONS);
    }

    private void ensurePermissionsThenConfirmBlob(Downloads.BlobCapture capture,
                                                  String finalName) {
        List<String> needed = neededDownloadPermissions();
        if (needed.isEmpty()) {
            confirmBlob(capture, finalName);
            return;
        }
        // Tangkapan sudah aman di cache; jeda izin tidak membunuh blob lagi.
        pendingBlobCapture = capture;
        pendingBlobName = finalName;
        requestPermissions(needed.toArray(new String[0]),
                REQ_DOWNLOAD_PERMISSIONS);
    }

    private void confirmBlob(Downloads.BlobCapture capture, String finalName) {
        if (!capture.confirm(finalName, downloadCallback(capture))) {
            toast(capture.failure() != null ? capture.failure()
                    : "Berkas dari halaman tidak dapat dibaca. Ketuk tombol "
                            + "unduh berkas itu lagi di halaman.");
            clearBlobCapture(capture);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_DOWNLOAD_PERMISSIONS) return;
        getSharedPreferences("multi_muse", MODE_PRIVATE).edit()
                .putBoolean("asked_notifications", true).apply();
        Downloads.Request request = pendingDownload;
        WebView source = pendingDownloadSource != null
                ? pendingDownloadSource.get() : null;
        Downloads.BlobCapture capture = pendingBlobCapture;
        String blobName = pendingBlobName;
        pendingDownload = null;
        pendingDownloadSource = null;
        pendingBlobCapture = null;
        pendingBlobName = null;
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
            if (request != null) request.cookie = null;
            if (capture != null) {
                capture.cancel();
                clearBlobCapture(capture);
            }
            toast("Unduhan dibatalkan: izin penyimpanan diperlukan di Android "
                    + "versi ini untuk menyimpan ke " + Downloads.FOLDER_LABEL + ".");
            return;
        }
        // Izin notifikasi ditolak tidak menghalangi unduhan.
        if (capture != null) {
            confirmBlob(capture, blobName);
        } else if (request != null) {
            startDownload(request, source);
        }
    }

    private Downloads.Callback downloadCallback(Downloads.BlobCapture capture) {
        return new Downloads.Callback() {
            @Override
            public void onDone(Downloads.Record record) {
                if (capture != null) clearBlobCapture(capture);
                // Toast + notifikasi "Buka file" sudah ditangani Downloads.
            }

            @Override
            public void onFail(Downloads.Request request, String message) {
                if (capture != null) clearBlobCapture(capture);
                if (isFinishing() || isDestroyed() || failDialogShowing) {
                    request.cookie = null;
                    return;
                }
                failDialogShowing = true;
                AlertDialog.Builder builder = new AlertDialog.Builder(LoginActivity.this)
                        .setTitle("Unduhan gagal")
                        .setMessage(message);
                if (request.isBlob) {
                    // Blob lama sudah tidak ada; tombol "Coba lagi" yang
                    // mengulang fetch yang sama tidak akan pernah berhasil.
                    // Jalan yang benar: ketuk unduh lagi di halaman.
                    builder.setPositiveButton("Tutup", (d, w) -> {
                        failDialogShowing = false;
                        request.cookie = null;
                    });
                } else {
                    builder.setPositiveButton("Coba lagi", (d, w) -> {
                                failDialogShowing = false;
                                WebView source = popupWebView != null
                                        ? popupWebView : webView;
                                ensurePermissionsThenStart(request, source);
                            })
                            .setNegativeButton("Tutup", (d, w) -> {
                                failDialogShowing = false;
                                request.cookie = null;
                            });
                }
                builder.setOnCancelListener(d -> {
                            failDialogShowing = false;
                            request.cookie = null;
                        })
                        .show();
            }
        };
    }

    private void startDownload(Downloads.Request request, WebView source) {
        // Hanya http/https dan data:; blob: lewat startBlobCapture.
        Downloads.start(this, request, downloadCallback(null));
    }

    // ---------- tangkapan blob v2.9: hook tertahan + cadangan ----------

    /** Pemberitahuan klik hook yang cocok dengan unduhan yang baru berbunyi. */
    private ClickNotice findClickNotice(WebView source, String url) {
        synchronized (blobLock) {
            long now = System.currentTimeMillis();
            ClickNotice best = null;
            Iterator<ClickNotice> it = clickNotices.iterator();
            while (it.hasNext()) {
                ClickNotice n = it.next();
                if (now - n.atMs > Logic.CLICK_NOTICE_WINDOW_MS + 30_000) {
                    it.remove();
                    continue;
                }
                WebView owner = n.webView != null ? n.webView.get() : null;
                if (owner != null && source != null && owner != source) {
                    continue;
                }
                if (Logic.clickNoticeMatches(n.url, n.atMs, url, now)) {
                    best = n; // yang paling baru menang
                }
            }
            return best;
        }
    }

    /**
     * Hook melihat klik anchor blob: simpan frame asal + nama download
     * asli. Bila tangkapan untuk URL itu sudah berjalan dari frame utama
     * dan belum terkunci, mulai juga jalur frame asal (meta pertama yang
     * mengunci). Isi berkas tidak dibaca hanya karena klik ini —
     * pembacaan dimulai aplikasi setelah DownloadListener berbunyi.
     */
    private void onBlobClickNotice(WebView view, String frameId,
                                   String url, String name) {
        if (url == null || !url.startsWith("blob:") || url.length() > 2048) {
            return;
        }
        ClickNotice notice = new ClickNotice();
        notice.url = url;
        notice.name = name == null ? ""
                : name.substring(0, Math.min(name.length(), 300));
        notice.frameId = frameId;
        notice.webView = new WeakReference<>(view);
        notice.atMs = System.currentTimeMillis();
        BlobSession session;
        synchronized (blobLock) {
            clickNotices.add(notice);
            while (clickNotices.size() > 20) clickNotices.remove(0);
            session = activeBlobSession;
        }
        if (session == null || !url.equals(session.url)) return;
        if (session.capture.state() != Logic.BlobFlow.CAPTURING) return;
        updateNameFromPage(session, notice.name);
        synchronized (blobLock) {
            if (session.lockedPath != Logic.SRC_NONE
                    || session.framePath != Logic.PATH_NOT_STARTED) {
                return;
            }
        }
        startFrameRead(session, notice);
    }

    /**
     * Mulai membaca blob yang baru pengguna klik, SEGERA, ke cache
     * privat. Urutan sumber v2.9: (1) salinan tertahan hook di frame
     * asal klik bila hook memberi tahu frame-nya, (2) salinan tertahan
     * hook di frame utama, (3) fetch(blobUrl), (4) XHR. Jalur yang
     * gagal memulai jalur cadangan; meta pertama mengunci jalur agar
     * potongan tidak tercampur. Token acak per unduhan; hanya blob
     * persis yang pengguna klik yang diminta.
     */
    private Downloads.BlobCapture startBlobCapture(WebView source,
                                                   Downloads.Request request,
                                                   ClickNotice notice) {
        if (source == null) {
            toast("Halaman asal unduhan sudah tertutup, berkas tidak dapat "
                    + "dibaca. Buka lagi berkasnya lalu ketuk unduh lagi.");
            return null;
        }
        Downloads.BlobCapture capture = new Downloads.BlobCapture(this, request);
        try {
            capture.begin();
        } catch (Exception e) {
            toast(e.getMessage() != null ? e.getMessage()
                    : Logic.formatBlobError(Logic.ERR_CACHE, null));
            return null;
        }
        BlobSession session = new BlobSession();
        session.capture = capture;
        session.request = request;
        session.token = UUID.randomUUID().toString();
        session.url = request.url;
        session.source = new WeakReference<>(source);
        synchronized (blobLock) {
            activeBlobSession = session;
            activeBlobCapture = capture;
        }
        lastBlobChunkAt = System.currentTimeMillis();

        boolean hasFrame;
        synchronized (blobLock) {
            hasFrame = notice != null
                    && frameChannels.containsKey(notice.frameId);
        }
        if (Logic.firstBlobPath(hasFrame) == Logic.SRC_HELD_FRAME) {
            startFrameRead(session, notice);
            // Bila frame asal tidak kunjung menjawab (proxy basi dsb.),
            // jalur frame utama dimulai menyusul; meta pertama mengunci.
            uiHandler.postDelayed(() -> {
                synchronized (blobLock) {
                    if (activeBlobSession != session
                            || session.lockedPath != Logic.SRC_NONE
                            || session.mainPath != Logic.PATH_NOT_STARTED
                            || capture.state() != Logic.BlobFlow.CAPTURING) {
                        return;
                    }
                }
                startMainRead(session);
            }, 3_000);
        } else {
            startMainRead(session);
        }

        // Watchdog: halaman berhenti mengirim = gagal jujur bertahap+kode
        // setelah 2 menit tanpa meta/potongan baru.
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                synchronized (blobLock) {
                    if (activeBlobSession != session
                            || capture.state() != Logic.BlobFlow.CAPTURING) {
                        return;
                    }
                }
                if (System.currentTimeMillis() - lastBlobChunkAt > 120_000) {
                    capture.captureFailed(Logic.formatBlobError(
                            Logic.ERR_WATCHDOG, null));
                    sendStopToFrame(session);
                    return;
                }
                uiHandler.postDelayed(this, 30_000);
            }
        }, 30_000);
        return capture;
    }

    /** Minta frame asal klik membaca salinan tertahannya (bertoken). */
    private void startFrameRead(BlobSession session, ClickNotice notice) {
        FrameChannel channel;
        synchronized (blobLock) {
            if (session.framePath != Logic.PATH_NOT_STARTED) return;
            session.expectedFrameId = notice.frameId;
            channel = frameChannels.get(notice.frameId);
            if (channel == null || channel.proxy == null) {
                session.framePath = Logic.PATH_FAILED;
                session.frameError = Logic.ERR_NO_HELD_BLOB;
            } else {
                session.framePath = Logic.PATH_RUNNING;
            }
        }
        if (channel == null || channel.proxy == null) {
            maybeStartFallback(session, Logic.SRC_HELD_FRAME);
            return;
        }
        JavaScriptReplyProxy proxy = channel.proxy;
        uiHandler.post(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("type", "read");
                req.put("token", session.token);
                req.put("url", session.url);
                proxy.postMessage(req.toString());
            } catch (Exception e) {
                onBlobPathFail(Logic.SRC_HELD_FRAME, notice.frameId,
                        session.token, Logic.ERR_NO_HELD_BLOB);
            }
        });
    }

    /** Baca dari frame utama: tertahan hook -> fetch -> XHR (di skrip). */
    private void startMainRead(BlobSession session) {
        WebView source;
        synchronized (blobLock) {
            if (session.mainPath != Logic.PATH_NOT_STARTED) return;
            session.mainPath = Logic.PATH_RUNNING;
            source = session.source != null ? session.source.get() : null;
        }
        if (source == null) {
            onBlobPathFail(Logic.SRC_HELD_MAIN, null, session.token,
                    Logic.ERR_PAGE_CLOSED);
            return;
        }
        String script = BlobScripts.readScript(session.token, session.url);
        uiHandler.post(() -> {
            try {
                source.evaluateJavascript(script, null);
            } catch (Exception e) {
                onBlobPathFail(Logic.SRC_HELD_MAIN, null, session.token,
                        Logic.ERR_BLOB_GONE);
            }
        });
    }

    /** Setelah satu jalur gagal: mulai cadangan / beri tenggang / menyerah. */
    private void maybeStartFallback(BlobSession session, int failedPath) {
        boolean startMain = false;
        boolean graceForClick = false;
        boolean failNow = false;
        synchronized (blobLock) {
            if (session.lockedPath != Logic.SRC_NONE) return;
            if (session.capture.state() != Logic.BlobFlow.CAPTURING) return;
            if (Logic.shouldFailCapture(session.framePath, session.mainPath)) {
                failNow = true;
            } else if (failedPath == Logic.SRC_HELD_FRAME
                    && Logic.shouldStartFallback(session.framePath,
                            session.mainPath)) {
                startMain = true;
            } else if (failedPath == Logic.SRC_HELD_MAIN
                    && session.framePath == Logic.PATH_NOT_STARTED) {
                // Pemberitahuan klik hook mungkin masih dalam perjalanan;
                // beri tenggang singkat sebelum menyerah. Tanpa kanal
                // pesan, pemberitahuan tidak akan pernah datang.
                if (webMessageSupported) graceForClick = true;
                else {
                    session.framePath = Logic.PATH_FAILED;
                    session.frameError = Logic.ERR_NO_HELD_BLOB;
                    failNow = true;
                }
            }
        }
        if (startMain) {
            startMainRead(session);
        } else if (graceForClick) {
            uiHandler.postDelayed(() -> {
                synchronized (blobLock) {
                    if (activeBlobSession != session
                            || session.lockedPath != Logic.SRC_NONE
                            || session.framePath != Logic.PATH_NOT_STARTED
                            || session.capture.state()
                                    != Logic.BlobFlow.CAPTURING) {
                        return;
                    }
                    session.framePath = Logic.PATH_FAILED;
                    session.frameError = Logic.ERR_NO_HELD_BLOB;
                }
                failSession(session);
            }, 1_500);
        } else if (failNow) {
            failSession(session);
        }
    }

    /** Kedua jalur gagal: gagal akhir bertahap + kedua kode (diagnostik). */
    private void failSession(BlobSession session) {
        String primary;
        String secondary;
        synchronized (blobLock) {
            primary = session.mainError != null
                    ? session.mainError : session.frameError;
            secondary = session.mainError != null
                    ? session.frameError : null;
        }
        session.capture.captureFailed(
                Logic.formatBlobError(primary, secondary));
        sendStopToFrame(session);
    }

    private void sendStopToFrame(BlobSession session) {
        FrameChannel channel;
        synchronized (blobLock) {
            channel = session.expectedFrameId == null ? null
                    : frameChannels.get(session.expectedFrameId);
        }
        if (channel == null || channel.proxy == null) return;
        JavaScriptReplyProxy proxy = channel.proxy;
        uiHandler.post(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("type", "stop");
                req.put("token", session.token);
                proxy.postMessage(req.toString());
            } catch (Exception ignored) {
            }
        });
    }

    /** Kode jalur yang sudah gagal selagi jalur lain masih mencoba. */
    private String pendingPathError(Downloads.BlobCapture capture) {
        synchronized (blobLock) {
            BlobSession session = activeBlobSession;
            if (session == null || session.capture != capture) return null;
            if (session.lockedPath != Logic.SRC_NONE) return null;
            if (session.framePath == Logic.PATH_FAILED) {
                return session.frameError;
            }
            if (session.mainPath == Logic.PATH_FAILED) {
                return session.mainError;
            }
            return null;
        }
    }

    /** Nama asli dari halaman masuk dialog bila pengguna belum mengubahnya. */
    private void updateNameFromPage(BlobSession session, String pageName) {
        if (pageName == null || pageName.trim().isEmpty()) return;
        String resolved = Logic.resolveBlobFileName(pageName, null,
                session.request.mime, session.request.fileName);
        if (resolved.isEmpty() || resolved.equals(session.request.fileName)) {
            return;
        }
        uiHandler.post(() -> {
            synchronized (blobLock) {
                if (activeBlobSession != session) return;
                if (session.capture.state() == Logic.BlobFlow.SAVING
                        || session.capture.isDone()) {
                    return;
                }
                EditText input = session.nameInput != null
                        ? session.nameInput.get() : null;
                if (input == null) {
                    // Dialog belum tampil: nama dialog akan memakai ini.
                    session.request.fileName = resolved;
                    return;
                }
                if (!input.getText().toString()
                        .equals(session.initialDialogName)) {
                    return; // pengguna sudah mengubah nama sendiri
                }
                session.request.fileName = resolved;
                session.initialDialogName = resolved;
                input.setText(resolved);
                input.setSelection(resolved.length());
            }
        });
    }

    private BlobSession sessionForToken(String token) {
        synchronized (blobLock) {
            BlobSession session = activeBlobSession;
            if (session == null || token == null
                    || !token.equals(session.token)) {
                return null;
            }
            return session;
        }
    }

    private boolean frameMatches(BlobSession session, int path,
                                 String frameId) {
        if (path != Logic.SRC_HELD_FRAME) return true;
        return session.expectedFrameId != null
                && session.expectedFrameId.equals(frameId);
    }

    /**
     * Meta dari satu jalur: yang pertama mengunci jalur baca, jalur lain
     * ditolak (dan diminta berhenti) agar isi berkas tidak tercampur.
     */
    private boolean onBlobMeta(int path, String frameId, String token,
                               long size, String mime, String name,
                               String sourceTag) {
        BlobSession session = sessionForToken(token);
        if (session == null) return false;
        if (size < 0) {
            onBlobPathFail(path, frameId, token, Logic.ERR_UNKNOWN);
            return false;
        }
        boolean ok;
        synchronized (blobLock) {
            if (session.capture.state() != Logic.BlobFlow.CAPTURING) {
                return false;
            }
            if (!frameMatches(session, path, frameId)) return false;
            if (!Logic.acceptBlobMeta(session.lockedPath, path)) {
                sendStopToFrame(session);
                return false;
            }
            session.lockedPath = path;
            if (path == Logic.SRC_HELD_FRAME) {
                session.framePath = Logic.PATH_LOCKED;
            } else {
                session.mainPath = Logic.PATH_LOCKED;
            }
            int source = Logic.blobSourceFromTag(sourceTag);
            session.capture.setSource(
                    source != Logic.SRC_NONE ? source : path);
            lastBlobChunkAt = System.currentTimeMillis();
            ok = session.capture.meta(size, mime);
        }
        if (ok) updateNameFromPage(session, name);
        else sendStopToFrame(session);
        return ok;
    }

    private boolean onBlobChunk(int path, String frameId, String token,
                                String base64Chunk) {
        BlobSession session = sessionForToken(token);
        // Potongan sah maks 256 KB -> base64 ~350 ribu karakter.
        if (session == null || base64Chunk == null
                || base64Chunk.length() > 400_000) {
            return false;
        }
        synchronized (blobLock) {
            if (session.lockedPath != path) return false;
            if (!frameMatches(session, path, frameId)) return false;
            lastBlobChunkAt = System.currentTimeMillis();
            return session.capture.writeChunk(base64Chunk);
        }
    }

    private void onBlobComplete(int path, String frameId, String token) {
        BlobSession session = sessionForToken(token);
        if (session == null) return;
        synchronized (blobLock) {
            if (session.lockedPath != path) return;
            if (!frameMatches(session, path, frameId)) return;
            lastBlobChunkAt = System.currentTimeMillis();
            session.capture.captureComplete();
        }
    }

    private void onBlobPathFail(int path, String frameId, String token,
                                String code) {
        BlobSession session = sessionForToken(token);
        if (session == null) return;
        String safeCode = sanitizeErrorCode(code);
        boolean lockedFail = false;
        synchronized (blobLock) {
            if (!frameMatches(session, path, frameId)) return;
            if (session.lockedPath == path) {
                lockedFail = true;
            } else if (session.lockedPath != Logic.SRC_NONE) {
                return; // jalur lain sudah mengunci; kegagalan ini abaikan
            } else if (path == Logic.SRC_HELD_FRAME) {
                if (session.framePath == Logic.PATH_FAILED) return;
                session.framePath = Logic.PATH_FAILED;
                session.frameError = safeCode;
            } else {
                if (session.mainPath == Logic.PATH_FAILED) return;
                session.mainPath = Logic.PATH_FAILED;
                session.mainError = safeCode;
            }
        }
        if (lockedFail) {
            session.capture.captureFailed(
                    Logic.formatBlobError(safeCode, null));
            sendStopToFrame(session);
        } else {
            maybeStartFallback(session, path);
        }
    }

    /** Hanya kode yang dikenal yang ditampilkan; teks halaman tidak lolos. */
    private static String sanitizeErrorCode(String code) {
        if (Logic.ERR_NO_HELD_BLOB.equals(code)
                || Logic.ERR_BLOB_GONE.equals(code)
                || Logic.ERR_TOO_LARGE.equals(code)
                || Logic.ERR_CHUNK_WRITE.equals(code)
                || Logic.ERR_WATCHDOG.equals(code)
                || Logic.ERR_PAGE_CLOSED.equals(code)) {
            return code;
        }
        return Logic.ERR_UNKNOWN;
    }

    private void clearBlobCapture(Downloads.BlobCapture capture) {
        BlobSession session;
        synchronized (blobLock) {
            session = activeBlobSession;
            if (activeBlobCapture == capture) {
                activeBlobCapture = null;
                activeBlobSession = null;
            } else {
                session = null;
            }
        }
        // Minta frame berhenti mengirim (mis. pengguna menekan Batal).
        if (session != null && session.capture == capture) {
            sendStopToFrame(session);
        }
    }

    /**
     * Jembatan blob jalur frame utama -> aplikasi. Halaman mana pun bisa
     * MELIHAT objek ini, tetapi hanya potongan dengan token acak
     * tangkapan aktif yang diterima, dan token itu hanya diketahui skrip
     * yang kita suntikkan untuk blob yang baru pengguna klik unduhnya.
     */
    private class BlobBridge {
        @JavascriptInterface
        public boolean meta(String token, long size, String mime,
                            String name, String source) {
            return onBlobMeta(Logic.SRC_HELD_MAIN, null, token, size, mime,
                    name, source);
        }

        @JavascriptInterface
        public boolean chunk(String token, String base64Chunk) {
            return onBlobChunk(Logic.SRC_HELD_MAIN, null, token, base64Chunk);
        }

        @JavascriptInterface
        public void complete(String token) {
            onBlobComplete(Logic.SRC_HELD_MAIN, null, token);
        }

        @JavascriptInterface
        public void fail(String token, String code) {
            onBlobPathFail(Logic.SRC_HELD_MAIN, null, token, code);
        }
    }

    // ---------- alur selesai / batal / simpan ----------

    private void openInBrowser() {
        String url = MUSE_URL;
        WebView active = popupWebView != null ? popupWebView : webView;
        if (active != null && active.getUrl() != null
                && active.getUrl().startsWith("http")) {
            url = active.getUrl();
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            toast("Dibuka di browser. Sesi browser terpisah dari sesi di aplikasi.");
        } catch (Exception e) {
            toast("Tidak ada browser untuk membuka halaman ini.");
        }
    }

    private void finishExisting(boolean loginConfirmed) {
        if (finished) return;
        finished = true;
        flushCookies();
        Intent data = new Intent();
        data.putExtra(RESULT_PROFILE, profileName);
        data.putExtra(RESULT_LOGIN_CONFIRMED, loginConfirmed);
        putUsageResult(data);
        setResult(RESULT_OK, data);
        finish();
    }

    private void confirmCancelNew() {
        new AlertDialog.Builder(this)
                .setTitle("Batalkan tambah akun?")
                .setMessage("Akun baru tidak akan disimpan, dan sesi login yang "
                        + "baru saja Anda buat di layar ini akan dibersihkan.")
                .setPositiveButton("Ya, batalkan", (d, w) -> cancelNew())
                .setNegativeButton("Lanjut login", null)
                .show();
    }

    private void cancelNew() {
        if (finished) return;
        finished = true;
        Intent data = new Intent();
        data.putExtra(RESULT_PROFILE, profileName);
        data.putExtra(RESULT_LOGIN_CONFIRMED, false);
        setResult(RESULT_CANCELED, data);
        finish(); // MainActivity membersihkan profil calon ini
    }

    /** Form nama/avatar/label — baru tampil SETELAH pengguna login. */
    private void dialogSaveNewAccount() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));

        EditText nameInput = new EditText(this);
        nameInput.setHint("Nama akun");
        nameInput.setText(accountName);
        nameInput.setSelection(nameInput.getText().length());
        nameInput.setSingleLine(true);
        nameInput.setTextSize(16);
        nameInput.setMinHeight(dp(52));
        nameInput.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(40)});
        box.addView(nameInput);

        EditText initialInput = new EditText(this);
        initialInput.setHint("Inisial avatar (maks 2 huruf)");
        initialInput.setText(Logic.sanitizeInitial("", accountName));
        initialInput.setSingleLine(true);
        initialInput.setTextSize(16);
        initialInput.setMinHeight(dp(52));
        initialInput.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(2)});
        box.addView(initialInput);

        EditText labelInput = new EditText(this);
        labelInput.setHint("Label / email pengingat (opsional)");
        labelInput.setSingleLine(true);
        labelInput.setTextSize(16);
        labelInput.setMinHeight(dp(52));
        labelInput.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(80)});
        box.addView(labelInput);

        TextView warn = text("⚠ Jangan isi password di label. Sesi login Anda "
                + "tersimpan oleh WebView di profil slot ini, bukan oleh aplikasi.",
                13, 0xFFB4232E, true);
        warn.setPadding(0, dp(10), 0, dp(4));
        box.addView(warn);

        TextView pickLabel = text("Pilih warna avatar:", 15, cText, true);
        pickLabel.setPadding(0, dp(10), 0, dp(8));
        box.addView(pickLabel);

        final int[] chosen = {MainActivity.AVATAR_COLORS[0]};
        List<Button> buttons = new ArrayList<>();
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 5; c++) {
                int idx = r * 5 + c;
                Button b = new Button(this);
                b.setText("A");
                b.setTextColor(Color.WHITE);
                b.setTypeface(Typeface.DEFAULT_BOLD);
                b.setAllCaps(false);
                b.setMinHeight(dp(52));
                b.setContentDescription("Warna " + MainActivity.COLOR_NAMES[idx]);
                final int color = MainActivity.AVATAR_COLORS[idx];
                b.setOnClickListener(v -> {
                    chosen[0] = color;
                    refreshSwatches(buttons, chosen[0]);
                });
                buttons.add(b);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(56), 1);
                p.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(b, p);
            }
            box.addView(row);
        }
        refreshSwatches(buttons, chosen[0]);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Simpan akun baru")
                .setView(scroll)
                .setPositiveButton("Simpan akun", null) // dipasang di bawah agar bisa validasi
                .setNegativeButton("Kembali", null)
                .create();
        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = nameInput.getText().toString().trim();
                    if (name.isEmpty()) {
                        nameInput.setError("Nama tidak boleh kosong");
                        return; // dialog tetap terbuka
                    }
                    if (finished) return;
                    finished = true;
                    flushCookies();
                    Intent data = new Intent();
                    data.putExtra(RESULT_PROFILE, profileName);
                    data.putExtra(RESULT_LOGIN_CONFIRMED, true);
                    data.putExtra(RESULT_NAME, name);
                    data.putExtra(RESULT_INITIAL, Logic.sanitizeInitial(
                            initialInput.getText().toString(), name));
                    data.putExtra(RESULT_COLOR, chosen[0]);
                    data.putExtra(RESULT_LABEL, labelInput.getText().toString().trim());
                    putUsageResult(data);
                    setResult(RESULT_OK, data);
                    dialog.dismiss();
                    finish();
                }));
        dialog.show();
    }

    private void refreshSwatches(List<Button> buttons, int chosenColor) {
        for (int k = 0; k < buttons.size(); k++) {
            GradientDrawable o = new GradientDrawable();
            o.setShape(GradientDrawable.OVAL);
            o.setColor(MainActivity.AVATAR_COLORS[k]);
            if (MainActivity.AVATAR_COLORS[k] == chosenColor) {
                o.setStroke(dp(3), cAccent);
            }
            buttons.get(k).setBackground(o);
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }
}
