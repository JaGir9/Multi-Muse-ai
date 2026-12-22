package id.multimuse.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.text.InputType;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewFeature;

/**
 * Multi Muse — pengelola slot akun lokal dengan login di dalam aplikasi.
 *
 * v2.0: tiap slot punya profil WebView terisolasi (AndroidX WebKit
 * multi-profile) sehingga sesi login tiap akun tidak saling menimpa.
 * Tambah akun = login dulu di halaman resmi muse.ai di dalam aplikasi,
 * baru slot tersimpan setelah pengguna mengonfirmasi. Jumlah slot bebas.
 *
 * Batasan yang disengaja:
 * - Aplikasi tidak membaca/menyimpan password atau token; sesi disimpan
 *   WebView di profil slot masing-masing di perangkat ini. Cookie hanya
 *   diteruskan sebagai header unduhan berkas yang pengguna minta sendiri,
 *   di memori saja (v2.1, lihat Downloads).
 * - Berkas yang pengguna unduh di dalam aplikasi tersimpan lokal di
 *   Download/Multi Muse; reset data aplikasi tidak menghapusnya.
 * - Status "Login" adalah tanda berdasarkan konfirmasi pengguna setelah
 *   login, bukan pembacaan sesi asli oleh aplikasi.
 * - Tab VPN hanya mendeteksi VPN perangkat; aplikasi tidak menyediakan VPN.
 * - Ruang Perintah (v2.3) manual: pengguna yang menempel/mengirim perintah
 *   dan menempel laporan; aplikasi tidak mengotomatisasi akun.
 * - Geser urutan profil (v2.4): tekan-tahan kartu akun lalu seret, atau
 *   tombol Geser di panel detail. Hanya posisi berubah; identitas dan
 *   sesi tiap akun tetap milik akun yang sama.
 * - Ketuk lingkaran avatar akun (v2.6) langsung membuka akun itu;
 *   ketuk badan kartu memilih akun dan memperbarui panel detail di
 *   bawah tanpa membuka dan tanpa menggeser posisi scroll (v2.7) —
 *   pengguna scroll sendiri bila ingin edit/cek detail.
 */
public class MainActivity extends Activity {

    private static final String PREFS = "multi_muse";
    private static final String KEY_DATA = "data_v1";
    private static final String KEY_THEME = "theme"; // gelap | terang | sistem
    private static final String KEY_PENDING_DELETE = "pending_profile_deletes";
    private static final int REQ_LOGIN_NEW = 1001;
    private static final int REQ_LOGIN_EXISTING = 1002;
    private static final int REQ_COMMAND = 1003;
    private static final String KEY_COMMANDS = "commands_v1";
    private static final String MUSE_URL = "https://muse.ai";
    private static final String VERSION = "3.0";
    private static final String KEY_FULLSCREEN = "fullscreen_web";

    static final int[] AVATAR_COLORS = {
            0xFF14B8A6, 0xFFF59E0B, 0xFFEF4444, 0xFF8B5CF6,
            0xFF3B82F6, 0xFFEC4899, 0xFF22C55E, 0xFF0EA5E9,
            0xFFF97316, 0xFF64748B
    };
    static final String[] COLOR_NAMES = {
            "Teal", "Kuning", "Merah", "Ungu", "Biru",
            "Pink", "Hijau", "Langit", "Oranye", "Abu"
    };

    static class Account {
        long id;
        String name = "";
        String initial = "A";
        int color = AVATAR_COLORS[0];
        boolean markedLogin;
        long lastOpened;
        String label = ""; // opsional, mis. email — BUKAN password
        String note = "";
        // v3.0: persentase pemakaian mingguan slot ini (-1 = belum ada
        // data), waktu terakhir diperbarui, dan sumbernya
        // ("detected" dari teks Usage yang tampil / "manual").
        int usagePercent = Logic.USAGE_UNKNOWN;
        long usageUpdatedAt;
        String usageSource = "";
        String profile = ""; // nama profil WebView terisolasi milik slot ini
    }

    // ---------- Ruang Perintah (v2.3): manual, berurutan ----------
    // Aplikasi hanya menyusun perintah, menyalin ke clipboard atas ketukan
    // pengguna, membuka slot, dan mencatat status/laporan yang pengguna
    // tandai/tempel sendiri. Tidak ada pengiriman/pembacaan otomatis.

    static class CommandEntry {
        long accountId;
        String accountNameSnapshot = "";
        int status = Logic.CMD_BELUM;
        long openedAt, sentAt, checkedAt;
        String reportSummary = "";
        int attempts = 1;
    }

    static class Command {
        long id;
        String title = "";
        String body = "";
        String targetChat = Logic.defaultTargetChat(); // default: chat baru
        boolean includeStatus = true;
        long createdAt;
        boolean archived;
        final List<CommandEntry> entries = new ArrayList<>();
    }

    // Palet (diisi ulang tiap rebuild sesuai tema)
    private boolean dark;
    private int cBg, cSurface, cSurface2, cText, cMuted, cAccent, cOnAccent,
            cBorder, cDetailBg, cDetailText, cDetailMuted, cChipBg, cDangerBg, cDangerText;

    private final List<Account> accounts = new ArrayList<>();
    private long activeId = -1;
    private long selectedId = -1;
    private long nextId = 1;
    private String themePref = "gelap";
    private int currentTab = 0; // 0 Akun, 1 Perintah, 2 Monitor, 3 VPN, 4 Atur

    private String pendingCandidateProfile = ""; // profil calon akun baru (belum tersimpan)
    private long pendingOpenAccountId = -1;      // slot yang sedang dibuka di LoginActivity

    private final List<Command> commands = new ArrayList<>();
    private long nextCommandId = 1;
    private long openCommandId = -1;   // papan antrean yang sedang dibuka
    private boolean creatingCommand;   // form buat perintah sedang tampil
    private long pendingCommandId = -1;
    private long pendingCommandAccountId = -1;
    // Draft form buat perintah (bertahan melewati rebuild/rotasi).
    private String draftTitle = "", draftBody = "", draftRepo = "", draftSkill = "";
    private String draftTemplate = "bebas";
    private String draftTargetChat = Logic.defaultTargetChat();
    private boolean draftIncludeStatus = true;
    private boolean draftSelectAll = true;
    private final java.util.Set<Long> draftSelected = new java.util.HashSet<>();

    private FrameLayout root;
    private LinearLayout contentHost;
    private LinearLayout navHost;
    private TextView vpnChip;

    // ---------- geser urutan profil (v2.4) ----------
    private ScrollView accountScroll;
    private final List<View> gridCards = new ArrayList<>();
    private int gridCols = 3;
    private boolean dragging;
    private View dragView;
    private long dragAccountId = -1;
    private int dragFromIndex = -1;
    private int dragToIndex = -1;
    private float dragStartRawX, dragStartRawY;
    private float dragLastRawX, dragLastRawY;
    private int dragStartScrollY;
    private final List<float[]> dragCellCenters = new ArrayList<>();
    private float dragPitchX, dragPitchY;
    private Runnable dragAutoScroll;

    // ---------- lifecycle ----------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingCandidateProfile =
                    savedInstanceState.getString("pendingCandidateProfile", "");
            pendingOpenAccountId = savedInstanceState.getLong("pendingOpenAccountId", -1);
            pendingCommandId = savedInstanceState.getLong("pendingCommandId", -1);
            pendingCommandAccountId =
                    savedInstanceState.getLong("pendingCommandAccountId", -1);
            openCommandId = savedInstanceState.getLong("openCommandId", -1);
            currentTab = savedInstanceState.getInt("currentTab", 0);
        }
        load();
        // Hapus profil sisa (batal/hapus/reset sesi lalu) SEBELUM WebView
        // apa pun dibuat di proses ini: deleteProfile menolak profil yang
        // sudah ter-load di memori.
        processPendingProfileDeletions();
        Downloads.cleanupPending(this);
        rebuild();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("pendingCandidateProfile", pendingCandidateProfile);
        outState.putLong("pendingOpenAccountId", pendingOpenAccountId);
        outState.putLong("pendingCommandId", pendingCommandId);
        outState.putLong("pendingCommandAccountId", pendingCommandAccountId);
        outState.putLong("openCommandId", openCommandId);
        outState.putInt("currentTab", currentTab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Perbarui chip VPN + waktu relatif saat kembali ke aplikasi.
        if (root != null) rebuild();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        rebuild(); // kolom grid / dua panel menyesuaikan ukuran & orientasi baru
    }

    // ---------- penyimpanan lokal ----------

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private void load() {
        themePref = prefs().getString(KEY_THEME, "gelap");
        String raw = prefs().getString(KEY_DATA, null);
        accounts.clear();
        boolean migrated = false;
        if (raw != null) {
            try {
                JSONObject o = new JSONObject(raw);
                activeId = o.optLong("activeId", -1);
                selectedId = o.optLong("selectedId", -1);
                nextId = o.optLong("nextId", 1);
                JSONArray arr = o.optJSONArray("accounts");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) { // tanpa batas jumlah slot
                        JSONObject a = arr.getJSONObject(i);
                        Account ac = new Account();
                        ac.id = a.optLong("id", i + 1);
                        ac.name = a.optString("name", Logic.defaultSlotName(i + 1));
                        ac.initial = Logic.sanitizeInitial(a.optString("initial", ""), ac.name);
                        ac.color = a.optInt("color", AVATAR_COLORS[i % AVATAR_COLORS.length]);
                        ac.markedLogin = a.optBoolean("markedLogin", false);
                        ac.lastOpened = a.optLong("lastOpened", 0);
                        ac.label = a.optString("label", "");
                        ac.note = a.optString("note", "");
                        // Data lama (v2.9 ke bawah) belum punya field ini:
                        // optInt default -1 = kartu tampil —% (migrasi aman).
                        ac.usagePercent = Logic.sanitizeUsagePercent(
                                a.optInt("usagePercent", Logic.USAGE_UNKNOWN));
                        ac.usageUpdatedAt = a.optLong("usageUpdatedAt", 0);
                        ac.usageSource = a.optString("usageSource", "");
                        ac.profile = a.optString("profile", "");
                        if (!Logic.isOwnProfileName(ac.profile)) {
                            // Migrasi v1 -> v2: beri profil terisolasi sendiri.
                            ac.profile = newProfileName();
                            migrated = true;
                        }
                        accounts.add(ac);
                    }
                }
                // v2.4: urutan profil tersimpan diterapkan lagi apa adanya.
                applySavedOrder(o.optString("order", ""));
            } catch (Exception ignored) {
                accounts.clear();
            }
        }
        if (raw == null) seedDefaults(); // hanya pemasangan pertama
        if (accounts.isEmpty()) {
            activeId = -1;
            selectedId = -1;
        } else {
            if (find(activeId) == null) activeId = accounts.get(accounts.size() - 1).id;
            if (find(selectedId) == null) selectedId = activeId;
        }
        if (migrated) save();
        loadCommands();
    }

    private void loadCommands() {
        commands.clear();
        nextCommandId = 1;
        String raw = prefs().getString(KEY_COMMANDS, null);
        if (raw == null) return;
        try {
            JSONObject o = new JSONObject(raw);
            nextCommandId = o.optLong("nextCommandId", 1);
            JSONArray arr = o.optJSONArray("commands");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject j = arr.getJSONObject(i);
                Command c = new Command();
                c.id = j.optLong("id", i + 1);
                c.title = j.optString("title", "Perintah");
                c.body = j.optString("body", "");
                c.targetChat = Logic.normalizeTargetChat(j.optString("targetChat", ""));
                c.includeStatus = j.optBoolean("includeStatus", true);
                c.createdAt = j.optLong("createdAt", 0);
                c.archived = j.optBoolean("archived", false);
                JSONArray es = j.optJSONArray("entries");
                if (es != null) {
                    for (int k = 0; k < es.length(); k++) {
                        JSONObject e = es.getJSONObject(k);
                        CommandEntry en = new CommandEntry();
                        en.accountId = e.optLong("accountId", -1);
                        en.accountNameSnapshot = e.optString("name", "Akun");
                        en.status = e.optInt("status", Logic.CMD_BELUM);
                        en.openedAt = e.optLong("openedAt", 0);
                        en.sentAt = e.optLong("sentAt", 0);
                        en.checkedAt = e.optLong("checkedAt", 0);
                        en.reportSummary = e.optString("report", "");
                        en.attempts = Math.max(1, e.optInt("attempts", 1));
                        c.entries.add(en);
                    }
                }
                commands.add(c);
                if (c.id >= nextCommandId) nextCommandId = c.id + 1;
            }
        } catch (Exception ignored) {
            commands.clear();
        }
    }

    private void saveCommands() {
        try {
            JSONObject o = new JSONObject();
            o.put("nextCommandId", nextCommandId);
            JSONArray arr = new JSONArray();
            for (Command c : commands) {
                JSONObject j = new JSONObject();
                j.put("id", c.id);
                j.put("title", c.title);
                j.put("body", c.body);
                j.put("targetChat", c.targetChat);
                j.put("includeStatus", c.includeStatus);
                j.put("createdAt", c.createdAt);
                j.put("archived", c.archived);
                JSONArray es = new JSONArray();
                for (CommandEntry en : c.entries) {
                    JSONObject e = new JSONObject();
                    e.put("accountId", en.accountId);
                    e.put("name", en.accountNameSnapshot);
                    e.put("status", en.status);
                    e.put("openedAt", en.openedAt);
                    e.put("sentAt", en.sentAt);
                    e.put("checkedAt", en.checkedAt);
                    e.put("report", en.reportSummary);
                    e.put("attempts", en.attempts);
                    es.put(e);
                }
                j.put("entries", es);
                arr.put(j);
            }
            o.put("commands", arr);
            prefs().edit().putString(KEY_COMMANDS, o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private Command findCommand(long id) {
        for (Command c : commands) if (c.id == id) return c;
        return null;
    }

    private void copyToClipboard(String label, String text, String toastMsg) {
        try {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
                toast(toastMsg);
                return;
            }
        } catch (Exception ignored) {
        }
        toast("Tidak dapat menyalin ke clipboard.");
    }

    private void seedDefaults() {
        accounts.clear();
        nextId = 1;
        addSeed("Muse", "M", 0xFF0F766E);
        addSeed("Akun 2", "A", AVATAR_COLORS[0]);
        addSeed("Akun 3", "A", AVATAR_COLORS[1]);
        addSeed("Akun 4", "A", AVATAR_COLORS[2]);
        activeId = accounts.get(3).id;
        selectedId = activeId;
    }

    private void addSeed(String name, String initial, int color) {
        Account a = new Account();
        a.id = nextId++;
        a.name = name;
        a.initial = initial;
        a.color = color;
        a.markedLogin = false; // jujur: belum ada sesi login di profilnya
        a.profile = newProfileName();
        accounts.add(a);
    }

    private String newProfileName() {
        return Logic.profileName(UUID.randomUUID().toString());
    }

    private void save() {
        try {
            JSONObject o = new JSONObject();
            o.put("activeId", activeId);
            o.put("selectedId", selectedId);
            o.put("nextId", nextId);
            JSONArray arr = new JSONArray();
            for (Account a : accounts) {
                JSONObject j = new JSONObject();
                j.put("id", a.id);
                j.put("name", a.name);
                j.put("initial", a.initial);
                j.put("color", a.color);
                j.put("markedLogin", a.markedLogin);
                j.put("lastOpened", a.lastOpened);
                j.put("label", a.label);
                j.put("note", a.note);
                j.put("usagePercent", a.usagePercent);
                j.put("usageUpdatedAt", a.usageUpdatedAt);
                j.put("usageSource", a.usageSource);
                j.put("profile", a.profile);
                arr.put(j);
            }
            o.put("accounts", arr);
            // v2.4: urutan profil eksplisit, selain urutan array di atas.
            List<Long> ids = new ArrayList<>();
            for (Account a : accounts) ids.add(a.id);
            o.put("order", Logic.encodeOrder(ids));
            prefs().edit().putString(KEY_DATA, o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private Account find(long id) {
        for (Account a : accounts) if (a.id == id) return a;
        return null;
    }

    /** Posisi akun saat ini di urutan (1-based); berubah saat digeser. */
    private int positionOf(Account a) {
        return accounts.indexOf(a) + 1;
    }

    /** Terapkan urutan id tersimpan; akun baru di akhir, yang terhapus diabaikan. */
    private void applySavedOrder(String rawOrder) {
        if (accounts.size() < 2) return;
        List<Long> current = new ArrayList<>();
        for (Account a : accounts) current.add(a.id);
        List<Long> ordered = Logic.applyOrder(current, Logic.decodeOrder(rawOrder));
        List<Account> reordered = new ArrayList<>();
        for (Long id : ordered) {
            Account a = find(id);
            if (a != null) reordered.add(a);
        }
        if (reordered.size() == accounts.size()) {
            accounts.clear();
            accounts.addAll(reordered);
        }
    }

    private int markedCount() {
        int n = 0;
        for (Account a : accounts) if (a.markedLogin) n++;
        return n;
    }


    // ---------- profil WebView terisolasi per slot ----------

    static boolean multiProfileSupported() {
        try {
            return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Bersihkan profil sesi satu slot (batal tambah / hapus slot / reset).
     * deleteProfile menolak profil yang sudah ter-load di memori proses ini,
     * jadi bila ditolak: kosongkan cookie+storage-nya sekarang juga, lalu
     * antrekan penghapusan penuh pada cold start berikutnya.
     */
    private void cleanupProfile(String profile) {
        if (!Logic.isOwnProfileName(profile) || !multiProfileSupported()) return;
        try {
            ProfileStore.getInstance().deleteProfile(profile);
            return; // terhapus (atau memang tidak ada)
        } catch (IllegalStateException loadedInMemory) {
            // lanjut ke pembersihan manual + antrean di bawah
        } catch (Exception ignored) {
            return;
        }
        try {
            Profile p = ProfileStore.getInstance().getOrCreateProfile(profile);
            p.getCookieManager().removeAllCookies(null);
            p.getCookieManager().flush();
            p.getWebStorage().deleteAllData();
        } catch (Exception ignored) {
        }
        queuePendingProfileDelete(profile);
    }

    private void queuePendingProfileDelete(String profile) {
        try {
            JSONArray arr = new JSONArray(
                    prefs().getString(KEY_PENDING_DELETE, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                if (profile.equals(arr.optString(i))) return;
            }
            arr.put(profile);
            prefs().edit().putString(KEY_PENDING_DELETE, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** Jalankan di awal proses, sebelum WebView/profil apa pun diakses. */
    private void processPendingProfileDeletions() {
        if (!multiProfileSupported()) return;
        try {
            JSONArray arr = new JSONArray(
                    prefs().getString(KEY_PENDING_DELETE, "[]"));
            if (arr.length() == 0) return;
            JSONArray remaining = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                String profile = arr.optString(i);
                if (!Logic.isOwnProfileName(profile)) continue;
                try {
                    ProfileStore.getInstance().deleteProfile(profile);
                } catch (Exception e) {
                    remaining.put(profile); // coba lagi cold start berikutnya
                }
            }
            prefs().edit().putString(KEY_PENDING_DELETE, remaining.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    // ---------- alur login di dalam aplikasi ----------

    private void warnIfNotIsolated(Runnable proceed) {
        if (multiProfileSupported()) {
            proceed.run();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Profil terpisah tidak didukung")
                .setMessage("WebView di perangkat ini belum mendukung profil "
                        + "terpisah, jadi sesi login semua slot akan BERBAGI dan "
                        + "bisa saling menimpa. Perbarui Android System WebView "
                        + "atau Chrome agar tiap akun benar-benar terpisah.\n\n"
                        + "Tetap lanjut login di dalam aplikasi?")
                .setPositiveButton("Tetap lanjut", (d, w) -> proceed.run())
                .setNeutralButton("Buka di browser", (d, w) -> openInBrowser())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openInBrowser() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MUSE_URL)));
        } catch (Exception e) {
            toast("Tidak ada browser untuk membuka muse.ai.");
        }
    }

    /** Tambah akun: login DULU di dalam aplikasi, slot dibuat setelah simpan. */
    private void startAddAccount() {
        warnIfNotIsolated(() -> {
            pendingCandidateProfile = newProfileName();
            Intent i = new Intent(this, LoginActivity.class);
            i.putExtra(LoginActivity.EXTRA_MODE, "new");
            i.putExtra(LoginActivity.EXTRA_PROFILE, pendingCandidateProfile);
            i.putExtra(LoginActivity.EXTRA_NAME,
                    Logic.defaultSlotName(accounts.size() + 1));
            i.putExtra(LoginActivity.EXTRA_DARK, dark);
            i.putExtra(LoginActivity.EXTRA_ISOLATED, multiProfileSupported());
            startActivityForResult(i, REQ_LOGIN_NEW);
        });
    }

    /** Buka slot yang sudah ada dengan profil terisolasinya sendiri. */
    private void openAccount(Account a) {
        warnIfNotIsolated(() -> {
            pendingOpenAccountId = a.id;
            selectedId = a.id;
            save();
            Intent i = new Intent(this, LoginActivity.class);
            i.putExtra(LoginActivity.EXTRA_MODE, "existing");
            i.putExtra(LoginActivity.EXTRA_PROFILE, a.profile);
            i.putExtra(LoginActivity.EXTRA_NAME, a.name);
            i.putExtra(LoginActivity.EXTRA_DARK, dark);
            i.putExtra(LoginActivity.EXTRA_ISOLATED, multiProfileSupported());
            startActivityForResult(i, REQ_LOGIN_EXISTING);
        });
    }

    /**
     * Buka satu slot untuk Ruang Perintah. Aplikasi hanya menyalin perintah
     * (mode kirim) dan membuka layar akun; pengguna sendiri yang membuat chat
     * baru, menempel, dan menekan kirim. Mode cek hanya membuka akun.
     */
    private void openAccountForCommand(Command cmd, CommandEntry entry, boolean sendMode) {
        Account a = find(entry.accountId);
        if (a == null) {
            toast("Slot ini sudah dihapus, sesinya tidak dibuka.");
            return;
        }
        warnIfNotIsolated(() -> {
            String finalText = Logic.finalCommandText(cmd.body, cmd.includeStatus);
            if (sendMode) {
                copyToClipboard("Perintah Multi Muse", finalText,
                        "Perintah tersalin. Buat "
                                + (Logic.TARGET_CHAT_BARU.equals(cmd.targetChat)
                                        ? "chat baru" : Logic.targetChatLabel(cmd.targetChat)
                                                .toLowerCase())
                                + ", tempel, lalu kirim.");
                entry.status = Logic.CMD_DIBUKA;
            }
            entry.openedAt = System.currentTimeMillis();
            entry.accountNameSnapshot = a.name;
            pendingCommandId = cmd.id;
            pendingCommandAccountId = a.id;
            pendingOpenAccountId = a.id;
            selectedId = a.id;
            save();
            saveCommands();
            Intent i = new Intent(this, LoginActivity.class);
            i.putExtra(LoginActivity.EXTRA_MODE, "existing");
            i.putExtra(LoginActivity.EXTRA_PROFILE, a.profile);
            i.putExtra(LoginActivity.EXTRA_NAME, a.name);
            i.putExtra(LoginActivity.EXTRA_DARK, dark);
            i.putExtra(LoginActivity.EXTRA_ISOLATED, multiProfileSupported());
            i.putExtra(LoginActivity.EXTRA_COMMAND_MODE, sendMode ? "send" : "check");
            i.putExtra(LoginActivity.EXTRA_COMMAND_TITLE, cmd.title);
            i.putExtra(LoginActivity.EXTRA_COMMAND_TARGET, cmd.targetChat);
            i.putExtra(LoginActivity.EXTRA_COMMAND_TEXT, finalText);
            startActivityForResult(i, REQ_COMMAND);
        });
    }

    /**
     * v3.0: simpan persentase yang terdeteksi dari teks Usage yang
     * tampil saat akun ini dibuka (dikembalikan LoginActivity).
     * Hanya angka 0..100 yang diterima; selain itu data lama utuh.
     */
    private void applyDetectedUsage(Intent data, Account a) {
        if (data == null || a == null) return;
        int percent = data.getIntExtra(
                LoginActivity.RESULT_USAGE_PERCENT, Logic.USAGE_UNKNOWN);
        if (percent < 0 || percent > 100) return;
        a.usagePercent = percent;
        a.usageUpdatedAt = data.getLongExtra(
                LoginActivity.RESULT_USAGE_AT, System.currentTimeMillis());
        a.usageSource = Logic.USAGE_SOURCE_DETECTED;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_LOGIN_NEW) {
            String profile = data != null
                    ? data.getStringExtra(LoginActivity.RESULT_PROFILE) : null;
            if (profile == null || profile.isEmpty()) profile = pendingCandidateProfile;
            boolean confirmed = resultCode == RESULT_OK && data != null
                    && data.getBooleanExtra(LoginActivity.RESULT_LOGIN_CONFIRMED, false);
            if (Logic.shouldCreateSlot(confirmed)) {
                // Baru sekarang slot dibuat: login sudah terjadi & dikonfirmasi.
                Account a = new Account();
                a.id = nextId++;
                a.name = data.getStringExtra(LoginActivity.RESULT_NAME);
                if (a.name == null || a.name.trim().isEmpty()) {
                    a.name = Logic.defaultSlotName(accounts.size() + 1);
                }
                a.initial = Logic.sanitizeInitial(
                        data.getStringExtra(LoginActivity.RESULT_INITIAL), a.name);
                a.color = data.getIntExtra(LoginActivity.RESULT_COLOR, AVATAR_COLORS[0]);
                a.label = data.getStringExtra(LoginActivity.RESULT_LABEL);
                if (a.label == null) a.label = "";
                a.profile = profile;
                a.markedLogin = true;
                a.lastOpened = System.currentTimeMillis();
                applyDetectedUsage(data, a);
                accounts.add(a);
                selectedId = a.id;
                if (activeId == -1) activeId = a.id;
                save();
                toast(a.name + " tersimpan dan ditandai login.");
            } else {
                // Batal sebelum simpan: tidak ada slot, sesi calon dibersihkan.
                cleanupProfile(profile);
                toast("Tambah akun dibatalkan. Tidak ada slot yang dibuat.");
            }
            pendingCandidateProfile = "";
            rebuild();
        } else if (requestCode == REQ_LOGIN_EXISTING) {
            Account a = find(pendingOpenAccountId);
            if (a != null && resultCode == RESULT_OK) {
                a.lastOpened = System.currentTimeMillis();
                applyDetectedUsage(data, a);
                if (data != null && data.getBooleanExtra(
                        LoginActivity.RESULT_LOGIN_CONFIRMED, false)) {
                    a.markedLogin = true;
                }
                selectedId = a.id;
                save();
            }
            pendingOpenAccountId = -1;
            rebuild();
        } else if (requestCode == REQ_COMMAND) {
            Command cmd = findCommand(pendingCommandId);
            Account a = find(pendingCommandAccountId);
            String action = data != null
                    ? data.getStringExtra(LoginActivity.RESULT_COMMAND_ACTION) : null;
            if (cmd != null) {
                for (CommandEntry en : cmd.entries) {
                    if (en.accountId == pendingCommandAccountId) {
                        if ("sent".equals(action)) {
                            en.status = Logic.CMD_TERKIRIM;
                            en.sentAt = System.currentTimeMillis();
                            if (a != null) {
                                a.markedLogin = true;
                                a.lastOpened = System.currentTimeMillis();
                            }
                            toast("Ditandai terkirim ke "
                                    + en.accountNameSnapshot
                                    + ". Lanjut akun berikutnya atau cek nanti.");
                        } else if ("checked".equals(action)) {
                            en.checkedAt = System.currentTimeMillis();
                        }
                        break;
                    }
                }
                openCommandId = cmd.id;
                saveCommands();
            }
            if (a != null && resultCode == RESULT_OK) {
                a.lastOpened = System.currentTimeMillis();
                applyDetectedUsage(data, a);
                selectedId = a.id;
            }
            pendingCommandId = -1;
            pendingCommandAccountId = -1;
            pendingOpenAccountId = -1;
            currentTab = 1; // kembali ke papan antrean Ruang Perintah
            save();
            rebuild();
        }
    }

    // ---------- tema & helper UI ----------

    private void applyPalette() {
        if ("terang".equals(themePref)) dark = false;
        else if ("sistem".equals(themePref)) {
            int mode = getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            dark = mode == Configuration.UI_MODE_NIGHT_YES;
        } else dark = true;

        if (dark) {
            cBg = 0xFF0A1122; cSurface = 0xFF16203D; cSurface2 = 0xFF1C2A4E;
            cText = 0xFFF2F5FF; cMuted = 0xFFA9B6D3; cAccent = 0xFF2DD4BF;
            cOnAccent = 0xFF04211C; cBorder = 0xFF2A3A66;
            cDetailBg = 0xFFFFFFFF; cDetailText = 0xFF111827; cDetailMuted = 0xFF5B6472;
            cChipBg = 0xFF0B3B35; cDangerBg = 0xFFFDE8E9; cDangerText = 0xFFB4232E;
        } else {
            cBg = 0xFFF3F6FB; cSurface = 0xFFFFFFFF; cSurface2 = 0xFFEAF1F8;
            cText = 0xFF0F1B33; cMuted = 0xFF55677F; cAccent = 0xFF0D9488;
            cOnAccent = 0xFFFFFFFF; cBorder = 0xFFD8E2EF;
            cDetailBg = 0xFFFFFFFF; cDetailText = 0xFF111827; cDetailMuted = 0xFF5B6472;
            cChipBg = 0xFFCCFBF1; cDangerBg = 0xFFFDE8E9; cDangerText = 0xFFB4232E;
        }
        getWindow().setStatusBarColor(cBg);
        getWindow().setNavigationBarColor(cBg);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int fill, float radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        if (strokeDp > 0) g.setStroke(dp(strokeDp), strokeColor);
        return g;
    }

    private GradientDrawable dashed(int fill, float radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        g.setStroke(dp(2), strokeColor, dp(7), dp(5));
        return g;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(true);
        return t;
    }

    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private Button actionButton(String label, int fill, int fg, String desc) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(15);
        b.setTextColor(fg);
        b.setTypeface(Typeface.create("sans", Typeface.BOLD));
        b.setAllCaps(false);
        b.setBackground(rounded(fill, 16, 0, 0));
        b.setMinHeight(dp(52));
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setContentDescription(desc);
        return b;
    }

    /** Avatar lingkaran berwarna + titik hijau bila bertanda login. */
    private View avatarView(Account a, int sizeDp) {
        return avatarView(a, sizeDp, null);
    }

    /**
     * Avatar kartu akun (v2.6): bila onOpen != null, lingkaran avatar
     * adalah target ketuk untuk langsung membuka akun (ripple lingkaran
     * sebagai affordance), sedangkan badan kartu membuka panel detail.
     * Tekan-tahan avatar tetap memulai drag urutan kartu induknya.
     */
    private View avatarView(Account a, int sizeDp, View.OnClickListener onOpen) {
        FrameLayout f = new FrameLayout(this);
        f.setLayoutParams(new FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        TextView t = text(a.initial, sizeDp * 0.42f, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(a.color);
        t.setBackground(oval);
        t.setContentDescription(onOpen == null ? "Avatar " + a.name : null);
        if (onOpen != null) {
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.OVAL);
            mask.setColor(Color.WHITE);
            f.setForeground(new RippleDrawable(
                    ColorStateList.valueOf(0x55FFFFFF), null, mask));
            f.setClickable(true);
            f.setFocusable(true);
            f.setContentDescription("Buka " + a.name);
            f.setOnClickListener(onOpen);
        }
        f.addView(t, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (a.markedLogin) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(0xFF22C55E);
            d.setStroke(dp(2), dark ? cSurface : Color.WHITE);
            dot.setBackground(d);
            int s = dp(Math.max(14, sizeDp / 4));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(s, s);
            p.gravity = Gravity.BOTTOM | Gravity.END;
            f.addView(dot, p);
        }
        return f;
    }

    private boolean vpnActive() {
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    // ---------- kerangka utama ----------

    private void rebuild() {
        // Rebuild (rotasi/tema/kembali ke aplikasi) membatalkan drag yang
        // sedang berjalan tanpa mengubah urutan tersimpan.
        stopDragAutoScroll();
        dragging = false;
        dragView = null;
        dragAccountId = -1;
        applyPalette();
        // v2.2: hormati window insets (status/nav bar/cutout) agar tidak
        // ada konten tumpang tindih bar sistem, termasuk landscape.
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        root = new FrameLayout(this);
        root.setBackgroundColor(cBg);
        LinearLayout mainColumn = vbox();
        // v2.6: header/konten/nav tidak boleh saling menggambar menimpa
        // (judul & petunjuk sempat tumpang tindih). Drag kartu
        // tetap bebas di dalam ScrollView grid itu sendiri.
        mainColumn.setClipChildren(true);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        WindowInsets.Type.systemBars()
                                | WindowInsets.Type.displayCutout());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(),
                        insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),
                        insets.getSystemWindowInsetBottom());
            }
            return WindowInsets.CONSUMED;
        });

        // Header (lebih ramping di layar pendek/landscape)
        boolean shortScreen = getResources().getConfiguration().screenHeightDp < 500;
        LinearLayout header = hbox();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClipChildren(true);
        header.setBackgroundColor(cBg);
        header.setElevation(dp(2));
        header.setMinimumHeight(dp(shortScreen ? 56 : 76));
        header.setPadding(dp(20), dp(shortScreen ? 8 : 16), dp(20), dp(6));
        LinearLayout titles = vbox();
        TextView appTitle = text("Multi Muse", shortScreen ? 22 : 28, cText, true);
        appTitle.setMaxLines(1);
        appTitle.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(appTitle);
        if (!shortScreen) {
            // v3.0: subtitle boleh dua baris agar tidak terpotong
            // chip VPN di font besar (dulu "satu te...").
            TextView sub = text("Semua akun Muse Papa, satu tempat", 14, cMuted, false);
            sub.setMaxLines(2);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            titles.addView(sub);
        }
        header.addView(titles, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        boolean vpn = vpnActive();
        vpnChip = text(vpn ? "VPN • Aktif" : "VPN • Tidak aktif", 13,
                dark ? 0xFF5EEAD4 : 0xFF0F766E, true);
        vpnChip.setPadding(dp(12), dp(10), dp(12), dp(10));
        vpnChip.setMaxLines(1);
        vpnChip.setEllipsize(TextUtils.TruncateAt.END);
        vpnChip.setMinHeight(dp(48));
        vpnChip.setGravity(Gravity.CENTER);
        vpnChip.setBackground(rounded(cChipBg, 24, cAccent, 1));
        vpnChip.setClickable(true);
        vpnChip.setFocusable(true);
        vpnChip.setContentDescription(vpn
                ? "VPN perangkat aktif. Ketuk untuk membuka tab VPN."
                : "VPN perangkat tidak terdeteksi. Ketuk untuk membuka tab VPN.");
        vpnChip.setOnClickListener(v -> { currentTab = 3; rebuild(); });
        LinearLayout.LayoutParams chipP = lp(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        chipP.leftMargin = dp(12);
        header.addView(vpnChip, chipP);
        mainColumn.addView(header, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        contentHost = vbox();
        contentHost.setClipChildren(true);
        mainColumn.addView(contentHost, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        navHost = hbox();
        navHost.setPadding(dp(12), dp(4), dp(12), dp(6));
        navHost.setBackgroundColor(cBg);
        mainColumn.addView(navHost, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        buildNav();

        root.addView(mainColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        switch (currentTab) {
            case 1: buildCommands(); break;
            case 2: buildMonitor(); break;
            case 3: buildVpn(); break;
            case 4: buildSettings(); break;
            default: buildAccounts(); break;
        }
        setContentView(root);
        root.requestApplyInsets();
    }

    private void buildNav() {
        navHost.removeAllViews();
        String[][] tabs = {
                {"⌂", "Akun"}, {"➤", "Perintah"}, {"◉", "Monitor"},
                {"⛨", "VPN"}, {"⚙", "Atur"}
        };
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            boolean sel = currentTab == i;
            LinearLayout item = vbox();
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(4), dp(4), dp(4), dp(4));
            item.setMinimumHeight(dp(52));
            item.setBackground(rounded(sel ? cChipBg : Color.TRANSPARENT, 18, 0, 0));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription("Tab " + tabs[i][1] + (sel ? ", terpilih" : ""));
            TextView icon = text(tabs[i][0], 20, sel ? cAccent : cMuted, true);
            icon.setGravity(Gravity.CENTER);
            TextView label = text(tabs[i][1], 12, sel ? cAccent : cMuted, sel);
            label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            item.addView(icon);
            item.addView(label);
            item.setOnClickListener(v -> { currentTab = idx; rebuild(); });
            LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            p.setMargins(dp(4), 0, dp(4), 0);
            navHost.addView(item, p);
        }
    }

    private ScrollView scrollOf(View child) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        // Kartu yang bergeser saat drag boleh melintasi batas baris.
        s.setClipChildren(false);
        s.setClipToPadding(false);
        s.addView(child);
        return s;
    }

    private int screenWidthDp() {
        return getResources().getConfiguration().screenWidthDp;
    }

    // ---------- tab Akun ----------

    private void buildAccounts() {
        // v2.7: rebuild (mis. setelah ketuk badan kartu memilih akun)
        // tidak boleh menggerakkan posisi scroll grid. Tangkap posisi
        // ScrollView lama dan pulihkan ke yang baru setelah layout.
        final int preservedScrollY = accountScroll != null
                ? accountScroll.getScrollY() : 0;
        boolean twoPane = screenWidthDp() >= 840;
        if (twoPane) {
            LinearLayout row = hbox();
            LinearLayout left = vbox();
            left.setPadding(dp(20), dp(8), dp(10), dp(20));
            fillGridSection(left);
            LinearLayout right = vbox();
            right.setPadding(dp(10), dp(8), dp(20), dp(20));
            Account sel = find(selectedId);
            if (sel != null) right.addView(detailPanel(sel));
            accountScroll = scrollOf(left);
            restoreAccountScroll(preservedScrollY);
            row.addView(accountScroll, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f));
            row.addView(scrollOf(right), lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            contentHost.addView(row, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
        } else {
            LinearLayout col = vbox();
            col.setPadding(dp(20), dp(8), dp(20), dp(20));
            fillGridSection(col);
            Account sel = find(selectedId);
            if (sel != null) {
                LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 0);
                p.topMargin = dp(18);
                col.addView(detailPanel(sel), p);
            }
            accountScroll = scrollOf(col);
            restoreAccountScroll(preservedScrollY);
            contentHost.addView(accountScroll, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
            // v2.7: TIDAK ada auto-scroll ke panel detail. Panel di
            // bawah grid tetap ter-update mengikuti akun terpilih;
            // pengguna scroll sendiri bila ingin edit/cek.
        }
    }

    private void restoreAccountScroll(final int scrollY) {
        if (scrollY <= 0 || accountScroll == null) return;
        final ScrollView target = accountScroll;
        // Set segera (menghindari kedip posisi atas) lalu tegaskan
        // sekali lagi setelah layout pertama selesai, karena
        // ScrollView bisa menjepit scrollY sebelum konten terukur.
        target.scrollTo(0, scrollY);
        target.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int orr, int ob) {
                target.removeOnLayoutChangeListener(this);
                target.scrollTo(0, scrollY);
            }
        });
    }

    private void fillGridSection(LinearLayout host) {
        // v2.6: judul seksi + hitungan satu baris yang tidak saling
        // menimpa walau font sistem besar; petunjuk dipersingkat.
        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView sectionTitle = text("Akun Muse", 22, cText, true);
        sectionTitle.setMaxLines(1);
        sectionTitle.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(sectionTitle,
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView count = text(accounts.size() + " akun",
                13, cAccent, false);
        count.setGravity(Gravity.END);
        LinearLayout.LayoutParams countP = lp(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        countP.leftMargin = dp(12);
        head.addView(count, countP);
        host.addView(head, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        TextView note = text("Ketuk avatar untuk membuka; ketuk kartu "
                + "untuk detail; tahan-seret untuk urutan.",
                13, cMuted, false);
        LinearLayout.LayoutParams np = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        np.topMargin = dp(4);
        np.bottomMargin = dp(12);
        host.addView(note, np);

        int w = screenWidthDp();
        int cols = w >= 1100 ? 5 : w >= 840 ? 4 : w >= 600 ? 4 : 3;
        gridCols = cols;
        host.setClipChildren(false);

        List<View> cards = new ArrayList<>();
        gridCards.clear();
        for (Account a : accounts) {
            View card = accountCard(a);
            cards.add(card);
            gridCards.add(card);
        }
        cards.add(addCard()); // selalu di akhir, bukan bagian urutan

        for (int i = 0; i < cards.size(); i += cols) {
            LinearLayout row = hbox();
            row.setClipChildren(false);
            for (int j = 0; j < cols; j++) {
                LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                p.setMargins(dp(5), dp(5), dp(5), dp(5));
                if (i + j < cards.size()) row.addView(cards.get(i + j), p);
                else row.addView(new View(this), p);
            }
            host.addView(row);
        }
    }

    /** Warna persentase/bar: hijau rendah, kuning menengah, merah tinggi. */
    private int usageColor(int percent) {
        switch (Logic.usageLevel(percent)) {
            case 1: return dark ? 0xFF4ADE80 : 0xFF15803D;
            case 2: return dark ? 0xFFFACC15 : 0xFFB45309;
            case 3: return dark ? 0xFFF87171 : 0xFFB4232E;
            default: return cMuted;
        }
    }

    /** Bar tipis persentase; kosong bila belum ada data. */
    private View usageBarView(int percent, int trackColor) {
        LinearLayout track = hbox();
        track.setBackground(rounded(trackColor, 3, 0, 0));
        int value = Logic.sanitizeUsagePercent(percent);
        if (value > 0) {
            View fill = new View(this);
            fill.setBackground(rounded(usageColor(value), 3, 0, 0));
            track.addView(fill, lp(0, dp(6), value));
            if (value < 100) {
                track.addView(new View(this), lp(0, dp(6), 100 - value));
            }
        } else {
            track.addView(new View(this), lp(0, dp(6), 1));
        }
        return track;
    }

    private View accountCard(Account a) {
        boolean isActive = a.id == activeId;
        boolean isSelected = a.id == selectedId;
        FrameLayout card = new FrameLayout(this);
        card.setMinimumHeight(dp(148));
        card.setBackground(rounded(isActive && dark ? 0xFF0C2E2A : cSurface, 24,
                isSelected ? cAccent : cBorder, isSelected ? 2 : 1));
        card.setClickable(true);
        card.setFocusable(true);
        // v3.0: kartu bersih — nama + persentase saja (semua akun
        // memang sudah login; tulisan Login/Aktif sekarang dihapus).
        card.setContentDescription(a.name + ", "
                + (a.usagePercent == Logic.USAGE_UNKNOWN
                        ? "persentase belum ada data"
                        : a.usagePercent + " persen")
                + ", posisi " + positionOf(a) + " dari " + accounts.size()
                + (isActive ? ", dipantau" : "")
                + ". Ketuk kartu untuk detail/edit; ketuk lingkaran avatar"
                + " untuk langsung membuka akun ini"
                + (accounts.size() > 1
                        ? ". Tekan-tahan lalu seret untuk menggeser urutan." : "."));
        // v2.6/v2.7: ketuk badan kartu = pilih akun + panel detail di
        // bawah ter-update, TANPA auto-scroll turun (posisi grid tetap);
        // ketuk lingkaran avatar = langsung membuka akun.
        card.setOnClickListener(v -> {
            selectedId = a.id;
            save();
            rebuild();
        });
        // v2.4: tekan-tahan memulai drag urutan; geser biasa tetap
        // men-scroll halaman. Drag yang dilepas/dibatalkan ditelan
        // onDragTouch sehingga tidak berubah jadi ketuk detail/buka.
        card.setOnLongClickListener(v -> startDrag(card, a));
        card.setOnTouchListener((v, event) -> onDragTouch(v, event));

        LinearLayout inner = vbox();
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(dp(8), dp(16), dp(8), dp(14));
        View avatar = avatarView(a, 64, v -> openAccount(a));
        // Drag juga bisa dimulai dari avatar: tekan-tahan mengangkat
        // kartu induk, dan sentuhan selama drag diteruskan ke handler
        // kartu agar pelepasan tidak berubah jadi ketuk-buka.
        avatar.setOnLongClickListener(v -> startDrag(card, a));
        avatar.setOnTouchListener((v, event) -> onDragTouch(card, event));
        inner.addView(avatar);
        TextView name = text(a.name, 17, cText, true);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        nameP.topMargin = dp(10);
        inner.addView(name, nameP);
        TextView pct = text(Logic.formatUsagePercent(a.usagePercent), 15,
                usageColor(a.usagePercent), true);
        pct.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams pctP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        pctP.topMargin = dp(2);
        inner.addView(pct, pctP);
        View bar = usageBarView(a.usagePercent,
                dark ? 0xFF24345E : 0xFFD8E2EF);
        LinearLayout.LayoutParams barP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(6), 0);
        barP.setMargins(dp(10), dp(6), dp(10), 0);
        inner.addView(bar, barP);
        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (isActive) {
            TextView badge = text("DIPANTAU", 10, cOnAccent, true);
            badge.setPadding(dp(10), dp(4), dp(10), dp(4));
            badge.setBackground(rounded(0xFF5EEAD4, 12, 0, 0));
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.gravity = Gravity.TOP | Gravity.END;
            bp.setMargins(0, dp(10), dp(10), 0);
            card.addView(badge, bp);
        }

        return card;
    }

    private View addCard() {
        LinearLayout card = vbox();
        card.setGravity(Gravity.CENTER);
        card.setMinimumHeight(dp(148));
        card.setPadding(dp(8), dp(16), dp(8), dp(14));
        card.setBackground(dashed(dark ? cSurface : cSurface2, 24, cAccent));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(
                "Tambah akun baru: login dulu di dalam aplikasi, lalu simpan");
        TextView plus = text("+", 34, cAccent, false);
        plus.setGravity(Gravity.CENTER);
        card.addView(plus);
        TextView t = text("Tambah", 17, cAccent, true);
        t.setGravity(Gravity.CENTER);
        card.addView(t);
        TextView s = text("Login lalu simpan", 12, cMuted, false);
        s.setGravity(Gravity.CENTER);
        card.addView(s);
        card.setOnClickListener(v -> startAddAccount());
        return card;
    }

    // ---------- geser urutan profil: drag (v2.4) ----------
    // Tekan-tahan kartu akun untuk mengangkatnya, seret ke posisi lain,
    // kartu lain bergeser memberi ruang, lepas untuk menaruh. Kartu yang
    // diseret tetap di parent-nya (translation + elevasi) agar aliran
    // sentuhan tidak batal; urutan list hanya diubah saat dilepas.

    private boolean startDrag(View card, Account a) {
        if (dragging || accounts.size() < 2) return false;
        int index = accounts.indexOf(a);
        if (index < 0 || gridCards.size() != accounts.size()
                || card.getWidth() == 0 || card.getHeight() == 0) {
            return false;
        }
        dragCellCenters.clear();
        int[] loc = new int[2];
        for (View c : gridCards) {
            c.getLocationOnScreen(loc);
            dragCellCenters.add(new float[]{
                    loc[0] + c.getWidth() / 2f, loc[1] + c.getHeight() / 2f});
        }
        dragPitchX = gridCols > 1 && dragCellCenters.size() > 1
                ? dragCellCenters.get(1)[0] - dragCellCenters.get(0)[0]
                : card.getWidth() + dp(10);
        dragPitchY = dragCellCenters.size() > gridCols
                ? dragCellCenters.get(gridCols)[1] - dragCellCenters.get(0)[1]
                : card.getHeight() + dp(10);
        if (dragPitchX <= 0) dragPitchX = card.getWidth() + dp(10);
        if (dragPitchY <= 0) dragPitchY = card.getHeight() + dp(10);

        dragging = true;
        dragView = card;
        dragAccountId = a.id;
        dragFromIndex = index;
        dragToIndex = index;
        selectedId = a.id;
        dragStartRawX = dragLastRawX;
        dragStartRawY = dragLastRawY;
        dragStartScrollY = accountScroll != null ? accountScroll.getScrollY() : 0;

        // Umpan balik visual: terangkat, membesar sedikit, border aksen.
        card.setBackground(rounded(
                a.id == activeId && dark ? 0xFF0C2E2A : cSurface, 24, cAccent, 2));
        card.animate().scaleX(1.05f).scaleY(1.05f).setDuration(120).start();
        card.setElevation(dp(14));
        card.setAlpha(0.97f);
        if (card.getParent() instanceof View) {
            // Baris ikut terangkat agar kartu tidak tertutup baris lain.
            ((View) card.getParent()).setElevation(dp(14));
        }
        if (accountScroll != null) {
            accountScroll.requestDisallowInterceptTouchEvent(true);
        }
        card.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        startDragAutoScroll();
        return true;
    }

    private boolean onDragTouch(View v, MotionEvent event) {
        dragLastRawX = event.getRawX();
        dragLastRawY = event.getRawY();
        if (!dragging || v != dragView) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                updateDragPosition();
                return true;
            case MotionEvent.ACTION_UP:
                finishDrag(true);
                return true; // jangan sampai jadi klik pilih biasa
            case MotionEvent.ACTION_CANCEL:
                finishDrag(false);
                return true;
            default:
                return true;
        }
    }

    private void updateDragPosition() {
        if (!dragging || dragView == null || dragCellCenters.isEmpty()) return;
        float fingerDx = dragLastRawX - dragStartRawX;
        float fingerDy = dragLastRawY - dragStartRawY;
        int scrollY = accountScroll != null ? accountScroll.getScrollY() : 0;
        int scrollDelta = scrollY - dragStartScrollY;
        // Kartu tetap di bawah jari walau halaman ikut ter-scroll.
        dragView.setTranslationX(fingerDx);
        dragView.setTranslationY(fingerDy + scrollDelta);

        float[] first = dragCellCenters.get(0);
        float[] home = dragCellCenters.get(dragFromIndex);
        int target = Logic.dragTargetIndex(
                home[0] + fingerDx, home[1] + fingerDy,
                first[0], first[1] - scrollDelta,
                dragPitchX, dragPitchY, gridCols, accounts.size());
        if (target >= 0 && target != dragToIndex) {
            dragToIndex = target;
            dragView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            // Kartu lain bergeser memberi ruang (live).
            for (int i = 0; i < gridCards.size(); i++) {
                if (i == dragFromIndex) continue;
                int visual = Logic.visualIndexDuringDrag(i, dragFromIndex, dragToIndex);
                float dx = (visual % gridCols - i % gridCols) * dragPitchX;
                float dy = (visual / gridCols - i / gridCols) * dragPitchY;
                gridCards.get(i).animate().translationX(dx).translationY(dy)
                        .setDuration(160).start();
            }
        }
    }

    private void startDragAutoScroll() {
        stopDragAutoScroll();
        dragAutoScroll = new Runnable() {
            @Override
            public void run() {
                if (!dragging || accountScroll == null) return;
                int[] loc = new int[2];
                accountScroll.getLocationOnScreen(loc);
                int top = loc[1];
                int bottom = loc[1] + accountScroll.getHeight();
                int edge = dp(72);
                int step = 0;
                if (dragLastRawY < top + edge) step = -dp(14);
                else if (dragLastRawY > bottom - edge) step = dp(14);
                if (step != 0) {
                    accountScroll.scrollBy(0, step);
                    updateDragPosition();
                }
                if (dragView != null) dragView.postDelayed(this, 16);
            }
        };
        if (dragView != null) dragView.postDelayed(dragAutoScroll, 16);
    }

    private void stopDragAutoScroll() {
        if (dragAutoScroll != null && dragView != null) {
            dragView.removeCallbacks(dragAutoScroll);
        }
        dragAutoScroll = null;
    }

    private void finishDrag(boolean commit) {
        stopDragAutoScroll();
        if (accountScroll != null) {
            accountScroll.requestDisallowInterceptTouchEvent(false);
        }
        Account a = find(dragAccountId);
        boolean changed = commit && a != null
                && Logic.moveInList(accounts, dragFromIndex, dragToIndex);
        dragging = false;
        dragView = null;
        long movedId = dragAccountId;
        int newPos = dragToIndex + 1;
        dragAccountId = -1;
        dragFromIndex = -1;
        dragToIndex = -1;
        if (changed) {
            selectedId = movedId;
            save();
            toast(a.name + " sekarang di posisi " + newPos + ".");
        }
        // Rebuild memulihkan semua translation/scale dan memperbarui
        // grid, panel detail (Posisi), Monitor, dan pilihan perintah.
        rebuild();
    }

    /** Tombol Geser kiri/kanan di panel detail: pindah satu posisi. */
    private void moveAccountBy(Account a, int delta) {
        int index = accounts.indexOf(a);
        if (!Logic.moveBy(accounts, index, delta)) return;
        selectedId = a.id;
        save();
        rebuild();
        toast(a.name + " sekarang di posisi " + positionOf(a) + ".");
    }


    // ---------- panel detail ----------

    private View detailPanel(Account a) {
        LinearLayout panel = vbox();
        panel.setPadding(dp(20), dp(20), dp(20), dp(20));
        panel.setBackground(rounded(cDetailBg, 28, dark ? 0 : cBorder, dark ? 0 : 1));

        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(avatarView(a, 68));
        LinearLayout names = vbox();
        LinearLayout.LayoutParams namesP = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        namesP.leftMargin = dp(16);
        TextView detailName = text(a.name, 24, cDetailText, true);
        detailName.setMaxLines(2);
        detailName.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(detailName);
        names.addView(text("Posisi " + positionOf(a) + " dari " + accounts.size()
                + (a.id == activeId ? " • Dipantau" : ""), 14, cDetailMuted, false));
        top.addView(names, namesP);
        TextView badge = text(a.markedLogin ? "● Login" : "○ Belum login", 14,
                a.markedLogin ? 0xFF047857 : cDetailMuted, true);
        badge.setPadding(dp(14), dp(8), dp(14), dp(8));
        badge.setBackground(rounded(a.markedLogin ? 0xFFD1FAE5 : 0xFFF1F5F9, 20, 0, 0));
        top.addView(badge);
        panel.addView(top);

        addDetailRow(panel, "Status sesi",
                a.markedLogin ? "Sudah login (konfirmasi Anda)" : "Belum login");
        // v3.0: persentase mingguan + kapan/sumber terakhir diperbarui.
        String usageValue = Logic.formatUsagePercent(a.usagePercent);
        if (a.usagePercent != Logic.USAGE_UNKNOWN) {
            String source = Logic.usageSourceLabel(a.usageSource);
            usageValue += " • " + Logic.relativeTime(
                    System.currentTimeMillis(), a.usageUpdatedAt)
                    + (source.isEmpty() ? "" : " (" + source + ")");
        } else {
            usageValue += " • belum ada data";
        }
        addDetailRow(panel, "Pemakaian", usageValue);
        View detailBar = usageBarView(a.usagePercent, 0xFFE5E7EB);
        LinearLayout.LayoutParams detailBarP = lp(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6), 0);
        detailBarP.topMargin = dp(6);
        panel.addView(detailBar, detailBarP);
        addDetailRow(panel, "Terakhir dibuka",
                Logic.relativeTime(System.currentTimeMillis(), a.lastOpened));
        addDetailRow(panel, "VPN",
                vpnActive() ? "Terhubung (VPN perangkat)" : "Tidak terdeteksi");
        if (!a.label.isEmpty()) addDetailRow(panel, "Label", a.label);
        if (!a.note.isEmpty()) addDetailRow(panel, "Catatan", a.note);

        Button open = actionButton("Buka akun", 0xFF2DD4BF, 0xFF04211C,
                "Buka dan login " + a.name + " di dalam aplikasi (situs resmi muse.ai)");
        LinearLayout.LayoutParams openP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        openP.topMargin = dp(18);
        panel.addView(open, openP);
        open.setOnClickListener(v -> openAccount(a));

        TextView hint = text("Membuka https://muse.ai di dalam aplikasi dengan "
                + "sesi terpisah khusus slot ini. Login dilakukan sendiri oleh "
                + "Anda di halaman resmi.", 12, cDetailMuted, false);
        LinearLayout.LayoutParams hintP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        hintP.topMargin = dp(8);
        panel.addView(hint, hintP);

        // v2.4: geser urutan satu posisi (alternatif presisi dari drag).
        if (accounts.size() > 1) {
            int pos = positionOf(a);
            Button geserKiri = actionButton("← Geser", 0xFFCCFBF1, 0xFF0F766E,
                    "Geser " + a.name + " ke posisi sebelumnya"
                            + (pos > 1 ? ", posisi " + (pos - 1) : ". Sudah di posisi pertama"));
            geserKiri.setEnabled(pos > 1);
            geserKiri.setAlpha(pos > 1 ? 1f : 0.45f);
            geserKiri.setOnClickListener(v -> moveAccountBy(a, -1));
            Button geserKanan = actionButton("Geser →", 0xFFCCFBF1, 0xFF0F766E,
                    "Geser " + a.name + " ke posisi berikutnya"
                            + (pos < accounts.size()
                                    ? ", posisi " + (pos + 1)
                                    : ". Sudah di posisi terakhir"));
            geserKanan.setEnabled(pos < accounts.size());
            geserKanan.setAlpha(pos < accounts.size() ? 1f : 0.45f);
            geserKanan.setOnClickListener(v -> moveAccountBy(a, 1));
            panel.addView(buttonRow(geserKiri, geserKanan));
        }

        Button rename = actionButton("Ganti nama", 0xFFE5E7EB, 0xFF111827,
                "Ganti nama " + a.name);
        rename.setOnClickListener(v -> dialogRename(a));
        Button delete = actionButton("Hapus", cDangerBg, cDangerText,
                "Hapus slot " + a.name);
        delete.setOnClickListener(v -> dialogDelete(a));
        panel.addView(buttonRow(rename, delete));

        Button avatar = actionButton("Atur avatar", 0xFFCCFBF1, 0xFF0F766E,
                "Atur avatar " + a.name);
        avatar.setOnClickListener(v -> dialogAvatar(a));
        Button toggle = actionButton(
                a.markedLogin ? "Batalkan tanda login" : "Tandai login",
                0xFFCCFBF1, 0xFF0F766E,
                (a.markedLogin ? "Batalkan tanda login " : "Tandai login ") + a.name);
        toggle.setOnClickListener(v -> {
            a.markedLogin = !a.markedLogin;
            save(); rebuild();
            toast(a.markedLogin
                    ? a.name + " ditandai sudah login."
                    : "Tanda login " + a.name + " dibatalkan.");
        });
        panel.addView(buttonRow(avatar, toggle));

        Button editLabel = actionButton("Label & catatan", 0xFFE5E7EB, 0xFF111827,
                "Edit label dan catatan " + a.name);
        editLabel.setOnClickListener(v -> dialogLabel(a));
        if (a.id != activeId) {
            Button makeActive = actionButton("Jadikan aktif", 0xFFCCFBF1, 0xFF0F766E,
                    "Jadikan " + a.name + " akun aktif yang dipantau");
            makeActive.setOnClickListener(v -> {
                activeId = a.id;
                save(); rebuild();
                toast(a.name + " sekarang aktif dan dipantau.");
            });
            panel.addView(buttonRow(makeActive, editLabel));
        } else {
            LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0);
            p.topMargin = dp(10);
            panel.addView(editLabel, p);
        }

        Button editUsage = actionButton("Edit persen", 0xFFE5E7EB, 0xFF111827,
                "Edit persentase pemakaian " + a.name + " secara manual");
        LinearLayout.LayoutParams usageP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        usageP.topMargin = dp(10);
        panel.addView(editUsage, usageP);
        editUsage.setOnClickListener(v -> dialogUsage(a));
        return panel;
    }

    private void addDetailRow(LinearLayout panel, String key, String value) {
        LinearLayout row = hbox();
        row.setPadding(0, dp(10), 0, dp(2));
        row.addView(text(key, 15, cDetailMuted, false),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView v = text(value, 15, cDetailText, true);
        v.setGravity(Gravity.END);
        row.addView(v, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        panel.addView(row);
    }

    private LinearLayout buttonRow(Button left, Button right) {
        LinearLayout row = hbox();
        LinearLayout.LayoutParams p1 = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p1.topMargin = dp(10);
        p1.rightMargin = dp(5);
        LinearLayout.LayoutParams p2 = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p2.topMargin = dp(10);
        p2.leftMargin = dp(5);
        row.addView(left, p1);
        row.addView(right, p2);
        return row;
    }


    // ---------- dialog ----------

    private EditText dialogInput(String hint, String value, int maxLen) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSelection(e.getText().length());
        e.setSingleLine(true);
        e.setTextSize(16);
        e.setMinHeight(dp(52));
        if (maxLen > 0) e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        return e;
    }

    private View dialogBox(View... views) {
        // Scrollable: dialog avatar/label tetap muat di landscape/font besar.
        LinearLayout box = vbox();
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        for (View v : views) box.addView(v);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        return scroll;
    }

    private void dialogRename(Account a) {
        EditText input = dialogInput("Nama akun", a.name, 40);
        new AlertDialog.Builder(this)
                .setTitle("Ganti nama")
                .setView(dialogBox(input))
                .setPositiveButton("Simpan", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) { toast("Nama tidak boleh kosong."); return; }
                    a.name = name;
                    save(); rebuild();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void dialogDelete(Account a) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus " + a.name + "?")
                .setMessage("Slot ini, catatan lokalnya, dan sesi login tersimpan "
                        + "di perangkat ini akan dihapus/dibersihkan. Akun Muse "
                        + "Anda sendiri tidak terpengaruh.")
                .setPositiveButton("Hapus", (d, w) -> {
                    String profile = a.profile;
                    accounts.remove(a);
                    if (accounts.isEmpty()) {
                        activeId = -1;
                        selectedId = -1;
                    } else {
                        if (activeId == a.id) activeId = accounts.get(0).id;
                        if (selectedId == a.id) selectedId = activeId;
                    }
                    save();
                    cleanupProfile(profile);
                    rebuild();
                    toast(a.name + " dihapus dan sesinya dibersihkan.");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void dialogAvatar(Account a) {
        EditText initial = dialogInput("Inisial (maks 2 huruf)", a.initial, 2);
        initial.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        TextView pickLabel = text("Pilih warna avatar:", 15, cText, true);
        pickLabel.setPadding(0, dp(14), 0, dp(8));
        LinearLayout swatches = vbox();
        final int[] chosen = {a.color};
        List<Button> buttons = new ArrayList<>();
        for (int r = 0; r < 2; r++) {
            LinearLayout row = hbox();
            for (int c = 0; c < 5; c++) {
                int idx = r * 5 + c;
                Button b = new Button(this);
                b.setText("A");
                b.setTextColor(Color.WHITE);
                b.setTypeface(Typeface.DEFAULT_BOLD);
                b.setAllCaps(false);
                b.setMinHeight(dp(52));
                b.setContentDescription("Warna " + COLOR_NAMES[idx]);
                GradientDrawable oval = new GradientDrawable();
                oval.setShape(GradientDrawable.OVAL);
                oval.setColor(AVATAR_COLORS[idx]);
                if (AVATAR_COLORS[idx] == chosen[0]) oval.setStroke(dp(3), cAccent);
                b.setBackground(oval);
                final int color = AVATAR_COLORS[idx];
                b.setOnClickListener(v -> {
                    chosen[0] = color;
                    for (int k = 0; k < buttons.size(); k++) {
                        GradientDrawable o = new GradientDrawable();
                        o.setShape(GradientDrawable.OVAL);
                        o.setColor(AVATAR_COLORS[k]);
                        if (AVATAR_COLORS[k] == chosen[0]) o.setStroke(dp(3), cAccent);
                        buttons.get(k).setBackground(o);
                    }
                });
                buttons.add(b);
                LinearLayout.LayoutParams p = lp(0, dp(56), 1);
                p.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(b, p);
            }
            swatches.addView(row);
        }
        new AlertDialog.Builder(this)
                .setTitle("Atur avatar")
                .setView(dialogBox(initial, pickLabel, swatches))
                .setPositiveButton("Simpan", (d, w) -> {
                    a.initial = Logic.sanitizeInitial(
                            initial.getText().toString(), a.name);
                    a.color = chosen[0];
                    save(); rebuild();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void dialogLabel(Account a) {
        EditText label = dialogInput("Label / email (opsional)", a.label, 80);
        EditText note = dialogInput("Catatan (opsional)", a.note, 160);
        TextView warn = text("⚠ Jangan pernah mengisi password, token, atau kode "
                + "verifikasi di sini. Kolom ini hanya label pengingat untuk Anda.",
                13, cDangerText, true);
        warn.setPadding(0, dp(12), 0, 0);
        new AlertDialog.Builder(this)
                .setTitle("Label & catatan")
                .setView(dialogBox(label, note, warn))
                .setPositiveButton("Simpan", (d, w) -> {
                    a.label = label.getText().toString().trim();
                    a.note = note.getText().toString().trim();
                    save(); rebuild();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Edit manual persentase; kosong = kembali ke —% (belum ada data). */
    private void dialogUsage(Account a) {
        EditText input = dialogInput("Persen (0-100), kosongkan untuk —%",
                a.usagePercent == Logic.USAGE_UNKNOWN
                        ? "" : String.valueOf(a.usagePercent), 6);
        input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setContentDescription("Persentase pemakaian " + a.name);
        TextView hint = text("Angka ini juga terisi sendiri bila Anda membuka "
                + "akun ini lalu melihat Settings > General > Usage. "
                + "Kosongkan untuk menghapus datanya.", 13, cMuted, false);
        hint.setPadding(0, dp(12), 0, 0);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Persentase " + a.name)
                .setView(dialogBox(input, hint))
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null)
                .create();
        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    int parsed = Logic.parseManualUsageInput(
                            input.getText().toString());
                    if (parsed == -2) {
                        input.setError("Isi angka 0 sampai 100, atau kosongkan");
                        return;
                    }
                    a.usagePercent = parsed;
                    a.usageUpdatedAt = System.currentTimeMillis();
                    a.usageSource = parsed == Logic.USAGE_UNKNOWN
                            ? "" : Logic.USAGE_SOURCE_MANUAL;
                    save(); rebuild();
                    dialog.dismiss();
                    toast(parsed == Logic.USAGE_UNKNOWN
                            ? "Persentase " + a.name + " dikosongkan."
                            : a.name + ": " + parsed + "%.");
                }));
        dialog.show();
    }

    // ---------- tab Perintah (Ruang Perintah v2.3) ----------

    private void buildCommands() {
        if (creatingCommand) {
            buildCommandCreate();
            return;
        }
        Command open = findCommand(openCommandId);
        if (open != null) {
            buildCommandBoard(open);
            return;
        }
        openCommandId = -1;
        LinearLayout col = pageColumn();
        col.addView(text("Ruang Perintah", 24, cText, true));
        TextView note = text("Tulis perintah sekali, kirim berurutan ke banyak "
                + "akun (tempel + kirim oleh Anda sendiri), tiap akun "
                + "mengerjakannya paralel, lalu cek laporannya satu-satu. "
                + "Target bawaan: chat baru agar bersih. Aplikasi tidak "
                + "mengirim atau membaca pesan otomatis.", 14, cMuted, false);
        note.setPadding(0, dp(4), 0, dp(14));
        col.addView(note);

        Button create = actionButton("+ Buat perintah baru", 0xFF2DD4BF, 0xFF04211C,
                "Buat perintah baru untuk banyak akun");
        col.addView(create, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        create.setOnClickListener(v -> {
            draftTitle = ""; draftBody = ""; draftRepo = ""; draftSkill = "";
            draftTemplate = "bebas";
            draftTargetChat = Logic.defaultTargetChat();
            draftIncludeStatus = true;
            draftSelectAll = true;
            draftSelected.clear();
            for (Account a : accounts) draftSelected.add(a.id);
            creatingCommand = true;
            rebuild();
        });

        if (commands.isEmpty()) {
            TextView empty = text("Belum ada perintah. Contoh: install skill "
                    + "yang sama ke semua akun — tulis sekali di sini, lalu "
                    + "kirim berurutan tanpa mengetik ulang.", 14, cMuted, false);
            empty.setPadding(dp(16), dp(14), dp(16), dp(14));
            empty.setBackground(rounded(cSurface, 18, cBorder, 1));
            LinearLayout.LayoutParams ep = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0);
            ep.topMargin = dp(16);
            col.addView(empty, ep);
            return;
        }
        // Aktif dulu (terbaru di atas), arsip di bawah.
        List<Command> sorted = new ArrayList<>(commands);
        sorted.sort((x, y) -> {
            if (x.archived != y.archived) return x.archived ? 1 : -1;
            return Long.compare(y.createdAt, x.createdAt);
        });
        for (Command c : sorted) col.addView(commandListCard(c));
    }

    private String progressText(Command c) {
        List<Integer> st = new ArrayList<>();
        for (CommandEntry e : c.entries) st.add(e.status);
        int[] p = Logic.commandProgress(st);
        return p[1] + "/" + p[0] + " terkirim • " + p[2] + " selesai • "
                + p[3] + " gagal" + (p[4] > 0 ? " • " + p[4] + " dilewati" : "")
                + (p[5] > 0 ? " • " + p[5] + " belum" : "");
    }

    private View commandListCard(Command c) {
        LinearLayout card = vbox();
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(rounded(cSurface, 20, cBorder, 1));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("Perintah " + c.title + ", "
                + Logic.targetChatLabel(c.targetChat) + ", " + progressText(c)
                + ". Ketuk untuk membuka papan antrean.");
        TextView title = text((c.archived ? "🗄 " : "") + c.title, 17, cText, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(title);
        card.addView(text(Logic.targetChatLabel(c.targetChat) + " • "
                + Logic.relativeTime(System.currentTimeMillis(), c.createdAt)
                + (c.archived ? " • diarsipkan" : ""), 13, cMuted, false));
        TextView prog = text(progressText(c), 14, cAccent, true);
        prog.setPadding(0, dp(6), 0, 0);
        card.addView(prog);
        card.setOnClickListener(v -> { openCommandId = c.id; rebuild(); });
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        p.topMargin = dp(12);
        card.setLayoutParams(p);
        return card;
    }

    private EditText multiInput(String hint, String value, int minLines) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(16);
        e.setTextColor(cText);
        e.setHintTextColor(cMuted);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setMinLines(minLines);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setBackground(rounded(cSurface, 16, cBorder, 1));
        e.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    private EditText singleInput(String hint, String value) {
        EditText e = multiInput(hint, value, 1);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    private void watch(EditText e, java.util.function.Consumer<String> sink) {
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { sink.accept(s.toString()); }
        });
    }

    private CheckBox check(String label, boolean checked, String desc) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextSize(15);
        cb.setTextColor(cText);
        cb.setChecked(checked);
        cb.setMinHeight(dp(48));
        cb.setPadding(dp(6), dp(6), dp(6), dp(6));
        cb.setContentDescription(desc);
        return cb;
    }

    private void buildCommandCreate() {
        LinearLayout col = pageColumn();
        Button back = actionButton("← Semua perintah", cSurface, cText,
                "Kembali ke daftar perintah");
        col.addView(back, lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        back.setOnClickListener(v -> { creatingCommand = false; rebuild(); });

        TextView head = text("Buat perintah baru", 24, cText, true);
        head.setPadding(0, dp(14), 0, dp(4));
        col.addView(head);
        col.addView(text("Perintah ditulis sekali, lalu Anda kirim berurutan "
                + "ke tiap akun dengan tempel + kirim. Target bawaan chat baru "
                + "agar bersih; Anda tinggal mengecek laporannya satu-satu.",
                14, cMuted, false));

        TextView tHead = text("Template", 17, cText, true);
        tHead.setPadding(0, dp(18), 0, dp(8));
        col.addView(tHead);
        String[][] templates = {
                {"install", "Install skill dari GitHub"},
                {"update", "Update skill"},
                {"cek", "Cek skill terpasang"},
                {"bebas", "Perintah bebas"},
        };
        for (int r = 0; r < 2; r++) {
            LinearLayout row = hbox();
            for (int k = 0; k < 2; k++) {
                String[] t = templates[r * 2 + k];
                boolean sel = draftTemplate.equals(t[0]);
                Button b = actionButton(t[1], sel ? 0xFF2DD4BF : cSurface,
                        sel ? 0xFF04211C : cText, "Template " + t[1]);
                b.setTextSize(14);
                final String key = t[0];
                b.setOnClickListener(v -> { draftTemplate = key; rebuild(); });
                LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                p.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(b, p);
            }
            col.addView(row);
        }

        if (!"bebas".equals(draftTemplate)) {
            if (!"cek".equals(draftTemplate)) {
                TextView repoHead = text("Link repo GitHub skill", 15, cText, true);
                repoHead.setPadding(0, dp(14), 0, dp(6));
                col.addView(repoHead);
                EditText repo = singleInput("https://github.com/pemilik/repo-skill",
                        draftRepo);
                repo.setInputType(InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_URI);
                watch(repo, v -> draftRepo = v);
                col.addView(repo, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            }
            TextView skillHead = text("Nama skill", 15, cText, true);
            skillHead.setPadding(0, dp(12), 0, dp(6));
            col.addView(skillHead);
            EditText skill = singleInput("mis. nextcore_cineforge", draftSkill);
            watch(skill, v -> draftSkill = v);
            col.addView(skill, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            Button fill = actionButton("Isi perintah dari template", cSurface2, cText,
                    "Buat isi perintah dari template, link repo, dan nama skill");
            LinearLayout.LayoutParams fp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0);
            fp.topMargin = dp(10);
            col.addView(fill, fp);
            fill.setOnClickListener(v -> {
                if ("install".equals(draftTemplate)) {
                    draftBody = Logic.templateInstallSkill(draftRepo, draftSkill);
                    if (draftTitle.trim().isEmpty()) {
                        draftTitle = "Install skill "
                                + (draftSkill.trim().isEmpty() ? "baru" : draftSkill.trim());
                    }
                } else if ("update".equals(draftTemplate)) {
                    draftBody = Logic.templateUpdateSkill(draftRepo, draftSkill);
                    if (draftTitle.trim().isEmpty()) {
                        draftTitle = "Update skill "
                                + (draftSkill.trim().isEmpty() ? "" : draftSkill.trim());
                    }
                } else {
                    draftBody = Logic.templateCheckSkill(draftSkill);
                    if (draftTitle.trim().isEmpty()) {
                        draftTitle = "Cek skill "
                                + (draftSkill.trim().isEmpty() ? "" : draftSkill.trim());
                    }
                }
                rebuild();
                toast("Perintah terisi dari template. Periksa sebelum dibuat.");
            });
        }

        TextView titleHead = text("Judul perintah (juga judul chat yang disarankan)",
                15, cText, true);
        titleHead.setPadding(0, dp(16), 0, dp(6));
        col.addView(titleHead);
        EditText title = singleInput("mis. Install Skill CineForge", draftTitle);
        watch(title, v -> draftTitle = v);
        col.addView(title, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        TextView bodyHead = text("Isi perintah", 15, cText, true);
        bodyHead.setPadding(0, dp(14), 0, dp(6));
        col.addView(bodyHead);
        EditText body = multiInput("Tulis perintah untuk Muse di tiap akun…",
                draftBody, 6);
        watch(body, v -> draftBody = v);
        col.addView(body, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        CheckBox statusCb = check(
                "Minta laporan berakhir STATUS: SELESAI / STATUS: GAGAL",
                draftIncludeStatus,
                "Tambahkan instruksi format laporan STATUS di akhir perintah");
        statusCb.setOnCheckedChangeListener((b, checked) -> draftIncludeStatus = checked);
        col.addView(statusCb);

        TextView targetHead = text("Target chat di tiap akun", 17, cText, true);
        targetHead.setPadding(0, dp(16), 0, dp(4));
        col.addView(targetHead);
        col.addView(text("Chat baru disarankan agar bersih dan laporan mudah "
                + "dicek satu-satu. Anda sendiri yang membuat chat barunya "
                + "di tiap akun.", 13, cMuted, false));
        RadioGroup targets = new RadioGroup(this);
        targets.setOrientation(screenWidthDp() >= 700
                ? RadioGroup.HORIZONTAL : RadioGroup.VERTICAL);
        String[][] targetOpts = {
                {Logic.TARGET_CHAT_BARU, "Chat baru (disarankan)"},
                {Logic.TARGET_MAIN_CHAT, "Main chat"},
                {Logic.TARGET_CHAT_TERBUKA, "Chat yang sedang terbuka"},
        };
        for (String[] t : targetOpts) {
            RadioButton rb = new RadioButton(this);
            rb.setText(t[1]);
            rb.setTextSize(15);
            rb.setTextColor(cText);
            rb.setMinHeight(dp(52));
            rb.setPadding(dp(8), dp(8), dp(16), dp(8));
            rb.setChecked(draftTargetChat.equals(t[0]));
            rb.setContentDescription("Target " + t[1]);
            final String value = t[0];
            rb.setOnClickListener(v -> draftTargetChat = value);
            targets.addView(rb);
        }
        col.addView(targets);

        TextView slotHead = text("Akun tujuan", 17, cText, true);
        slotHead.setPadding(0, dp(16), 0, dp(4));
        col.addView(slotHead);
        if (accounts.isEmpty()) {
            col.addView(text("Belum ada slot akun. Tambah akun dulu di tab Akun.",
                    14, cDangerText, true));
        }
        CheckBox all = check("Semua akun (" + accounts.size() + ")", draftSelectAll,
                "Pilih semua akun sebagai tujuan perintah");
        all.setOnCheckedChangeListener((b, checked) -> {
            draftSelectAll = checked;
            draftSelected.clear();
            if (checked) for (Account a : accounts) draftSelected.add(a.id);
            rebuild();
        });
        col.addView(all);
        for (Account a : accounts) {
            CheckBox cb = check(a.name + "  •  Posisi " + positionOf(a)
                            + (a.markedLogin ? "  •  login" : "  •  belum login"),
                    draftSelected.contains(a.id),
                    "Jadikan " + a.name + " tujuan perintah");
            cb.setOnCheckedChangeListener((b, checked) -> {
                if (checked) draftSelected.add(a.id);
                else draftSelected.remove(a.id);
                draftSelectAll = draftSelected.size() == accounts.size();
            });
            col.addView(cb);
        }

        Button create = actionButton("Buat perintah", 0xFF2DD4BF, 0xFF04211C,
                "Buat perintah dan papan antreannya");
        LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        cp.topMargin = dp(18);
        col.addView(create, cp);
        create.setOnClickListener(v -> {
            int targetCount = 0;
            for (Account a : accounts) if (draftSelected.contains(a.id)) targetCount++;
            if (!Logic.canCreateCommand(draftBody, targetCount)) {
                toast(draftBody.trim().isEmpty()
                        ? "Isi perintah tidak boleh kosong."
                        : "Pilih minimal satu akun tujuan.");
                return;
            }
            Command c = new Command();
            c.id = nextCommandId++;
            c.title = draftTitle.trim().isEmpty()
                    ? "Perintah " + c.id : draftTitle.trim();
            c.body = draftBody.trim();
            c.targetChat = Logic.normalizeTargetChat(draftTargetChat);
            c.includeStatus = draftIncludeStatus;
            c.createdAt = System.currentTimeMillis();
            for (Account a : accounts) {
                if (!draftSelected.contains(a.id)) continue;
                CommandEntry e = new CommandEntry();
                e.accountId = a.id;
                e.accountNameSnapshot = a.name;
                c.entries.add(e);
            }
            commands.add(c);
            saveCommands();
            creatingCommand = false;
            openCommandId = c.id;
            rebuild();
            toast("Perintah dibuat untuk " + c.entries.size()
                    + " akun. Ketuk Buka akun berikutnya untuk mulai.");
        });
    }

    private String cmdTime(String label, long ts) {
        return ts > 0 ? label + " "
                + Logic.relativeTime(System.currentTimeMillis(), ts) : "";
    }

    private int statusColor(int status) {
        switch (status) {
            case Logic.CMD_SELESAI: return 0xFF047857;
            case Logic.CMD_GAGAL: return cDangerText;
            case Logic.CMD_TERKIRIM: return dark ? 0xFF5EEAD4 : 0xFF0F766E;
            case Logic.CMD_DIBUKA: return 0xFFB45309;
            default: return cMuted;
        }
    }

    private void buildCommandBoard(Command c) {
        LinearLayout col = pageColumn();
        Button back = actionButton("← Semua perintah", cSurface, cText,
                "Kembali ke daftar perintah");
        col.addView(back, lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        back.setOnClickListener(v -> { openCommandId = -1; rebuild(); });

        TextView title = text(c.title, 24, cText, true);
        title.setPadding(0, dp(14), 0, dp(2));
        col.addView(title);
        col.addView(text("Target: " + Logic.targetChatLabel(c.targetChat)
                + (Logic.TARGET_CHAT_BARU.equals(c.targetChat)
                        ? " ‘" + c.title + "’" : "")
                + " • dibuat "
                + Logic.relativeTime(System.currentTimeMillis(), c.createdAt)
                + (c.archived ? " • diarsipkan" : ""), 14, cMuted, false));
        TextView prog = text(progressText(c), 16, cAccent, true);
        prog.setPadding(0, dp(8), 0, dp(12));
        col.addView(prog);

        LinearLayout bodyCard = vbox();
        bodyCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        bodyCard.setBackground(rounded(cSurface, 18, cBorder, 1));
        bodyCard.addView(text("Isi perintah", 13, cMuted, true));
        TextView bodyText = text(Logic.finalCommandText(c.body, c.includeStatus),
                14, cText, false);
        bodyText.setTextIsSelectable(true);
        bodyText.setPadding(0, dp(6), 0, 0);
        bodyCard.addView(bodyText);
        col.addView(bodyCard);

        Button next = actionButton("Buka akun berikutnya", 0xFF2DD4BF, 0xFF04211C,
                "Salin perintah dan buka akun berikutnya yang belum terkirim");
        LinearLayout.LayoutParams np = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        np.topMargin = dp(14);
        col.addView(next, np);
        next.setOnClickListener(v -> openNextCommandEntry(c));

        boolean anyFailed = false;
        for (CommandEntry e : c.entries) if (e.status == Logic.CMD_GAGAL) anyFailed = true;
        Button retry = actionButton("Ulangi yang gagal", cSurface2, cText,
                "Antrekan ulang hanya akun yang gagal");
        retry.setEnabled(anyFailed);
        retry.setAlpha(anyFailed ? 1f : 0.45f);
        Button copy = actionButton("Salin perintah", cSurface, cText,
                "Salin perintah final ke clipboard");
        copy.setOnClickListener(v -> copyToClipboard("Perintah Multi Muse",
                Logic.finalCommandText(c.body, c.includeStatus),
                "Perintah tersalin."));
        retry.setOnClickListener(v -> {
            List<Integer> st = new ArrayList<>();
            for (CommandEntry e : c.entries) st.add(e.status);
            List<Integer> after = Logic.retryFailedStatuses(st);
            int n = 0;
            for (int i = 0; i < c.entries.size(); i++) {
                CommandEntry e = c.entries.get(i);
                if (e.status == Logic.CMD_GAGAL && after.get(i) == Logic.CMD_BELUM) {
                    e.status = Logic.CMD_BELUM;
                    e.attempts++;
                    e.openedAt = 0;
                    e.sentAt = 0;
                    n++;
                }
            }
            saveCommands();
            rebuild();
            toast(n + " akun gagal diantrekan ulang. Yang selesai tidak diganggu.");
        });
        col.addView(buttonRow(retry, copy));

        TextView queueHead = text("Antrean per akun", 19, cText, true);
        queueHead.setPadding(0, dp(22), 0, dp(4));
        col.addView(queueHead);
        col.addView(text("Kirim berurutan, pengerjaan paralel, laporan "
                + "terpisah per akun. Cek satu-satu: buka akun, salin "
                + "laporannya, tempel di sini.", 13, cMuted, false));
        for (CommandEntry e : c.entries) col.addView(commandEntryCard(c, e));

        Button archive = actionButton(c.archived ? "Keluarkan dari arsip" : "Arsipkan",
                cSurface, cText, (c.archived ? "Keluarkan perintah dari arsip"
                        : "Arsipkan perintah ini"));
        archive.setOnClickListener(v -> {
            c.archived = !c.archived;
            saveCommands(); rebuild();
            toast(c.archived ? "Perintah diarsipkan." : "Perintah dikeluarkan dari arsip.");
        });
        Button delete = actionButton("Hapus perintah", cDangerBg, cDangerText,
                "Hapus perintah ini beserta papan antreannya");
        delete.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Hapus perintah ini?")
                .setMessage("Papan antrean dan catatan laporan perintah ‘"
                        + c.title + "’ akan dihapus dari perangkat ini. "
                        + "Chat di akun Muse tidak terpengaruh.")
                .setPositiveButton("Hapus", (d, w) -> {
                    commands.remove(c);
                    openCommandId = -1;
                    saveCommands(); rebuild();
                    toast("Perintah dihapus.");
                })
                .setNegativeButton("Batal", null)
                .show());
        col.addView(buttonRow(archive, delete));
    }

    private void openNextCommandEntry(Command c) {
        List<Integer> st = new ArrayList<>();
        for (CommandEntry e : c.entries) st.add(e.status);
        int idx = Logic.nextQueueIndex(st);
        while (idx >= 0) {
            CommandEntry e = c.entries.get(idx);
            if (find(e.accountId) != null) {
                openAccountForCommand(c, e, true);
                return;
            }
            // Slot sudah dihapus: lewati tanpa membuka sesi yang dibersihkan.
            e.status = Logic.CMD_DILEWATI;
            e.reportSummary = "Slot sudah dihapus sebelum perintah terkirim.";
            st.set(idx, Logic.CMD_DILEWATI);
            idx = Logic.nextQueueIndex(st);
        }
        saveCommands();
        rebuild();
        toast("Semua akun sudah terkirim/selesai/gagal/dilewati. "
                + "Cek laporannya satu-satu di bawah.");
    }

    private View commandEntryCard(Command c, CommandEntry e) {
        Account a = find(e.accountId);
        boolean deleted = a == null;
        String name = deleted ? e.accountNameSnapshot + " (slot terhapus)" : a.name;
        LinearLayout card = vbox();
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(rounded(cSurface, 18, cBorder, 1));
        LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        cp.topMargin = dp(10);
        card.setLayoutParams(cp);

        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        if (!deleted) top.addView(avatarView(a, 44));
        LinearLayout names = vbox();
        LinearLayout.LayoutParams namesP = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        namesP.leftMargin = deleted ? 0 : dp(12);
        TextView nameText = text(name, 16, cText, true);
        nameText.setMaxLines(1);
        nameText.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(nameText);
        String meta = "Percobaan ke-" + e.attempts;
        String opened = cmdTime("dibuka", e.openedAt);
        String sent = cmdTime("terkirim", e.sentAt);
        String checked = cmdTime("dicek", e.checkedAt);
        if (!opened.isEmpty()) meta += " • " + opened;
        if (!sent.isEmpty()) meta += " • " + sent;
        if (!checked.isEmpty()) meta += " • " + checked;
        names.addView(text(meta, 12, cMuted, false));
        top.addView(names, namesP);
        TextView chip = text(Logic.commandStatusLabel(e.status), 13,
                statusColor(e.status), true);
        chip.setPadding(dp(12), dp(7), dp(12), dp(7));
        chip.setBackground(rounded(cChipBg, 16, 0, 0));
        chip.setContentDescription("Status " + name + ": "
                + Logic.commandStatusLabel(e.status));
        top.addView(chip);
        card.addView(top);

        if (!e.reportSummary.isEmpty()) {
            TextView rep = text("Laporan: " + e.reportSummary, 13, cMuted, false);
            rep.setTextIsSelectable(true);
            rep.setPadding(0, dp(10), 0, 0);
            card.addView(rep);
        }

        boolean unsent = e.status == Logic.CMD_BELUM || e.status == Logic.CMD_DIBUKA;
        Button open = actionButton(unsent ? "Buka & kirim" : "Cek akun",
                unsent ? 0xFF2DD4BF : cSurface2,
                unsent ? 0xFF04211C : cText,
                (unsent ? "Salin perintah dan buka " : "Buka untuk mengecek laporan ")
                        + name);
        open.setTextSize(14);
        open.setEnabled(!deleted);
        open.setAlpha(deleted ? 0.45f : 1f);
        open.setOnClickListener(v -> openAccountForCommand(c, e, unsent));
        Button paste = actionButton("Tempel laporan", cSurface, cText,
                "Tempel laporan dari " + name + " untuk ditandai statusnya");
        paste.setTextSize(14);
        paste.setOnClickListener(v -> dialogPasteReport(c, e));
        card.addView(buttonRow(open, paste));

        Button mark = actionButton("Tandai manual", cSurface, cText,
                "Tandai status " + name + " secara manual");
        mark.setTextSize(14);
        mark.setOnClickListener(v -> dialogMarkManual(c, e, null));
        LinearLayout.LayoutParams mp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        mp.topMargin = dp(10);
        card.addView(mark, mp);
        return card;
    }

    private void dialogPasteReport(Command c, CommandEntry e) {
        EditText input = multiInput(
                "Tempel laporan Muse dari akun ini di sini…", "", 6);
        new AlertDialog.Builder(this)
                .setTitle("Tempel laporan — " + e.accountNameSnapshot)
                .setMessage("Aplikasi hanya membaca teks yang Anda tempel "
                        + "sendiri, mencari baris STATUS: SELESAI / "
                        + "STATUS: GAGAL terakhir.")
                .setView(dialogBox(input))
                .setPositiveButton("Simpan laporan", (d, w) -> {
                    String report = input.getText().toString().trim();
                    if (report.isEmpty()) {
                        toast("Laporan kosong, tidak ada yang disimpan.");
                        return;
                    }
                    int parsed = Logic.parseStatusReport(report);
                    if (parsed == Logic.REPORT_NONE) {
                        // Jangan menebak: minta pilihan manual.
                        dialogMarkManual(c, e, report);
                        return;
                    }
                    e.status = parsed == Logic.REPORT_SELESAI
                            ? Logic.CMD_SELESAI : Logic.CMD_GAGAL;
                    e.checkedAt = System.currentTimeMillis();
                    e.reportSummary = Logic.reportSummary(report);
                    saveCommands(); rebuild();
                    toast(e.accountNameSnapshot + " ditandai "
                            + Logic.commandStatusLabel(e.status) + ".");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void dialogMarkManual(Command c, CommandEntry e, String reportOrNull) {
        String[] labels = {"Selesai", "Gagal", "Dilewati", "Terkirim", "Belum dibuka"};
        int[] values = {Logic.CMD_SELESAI, Logic.CMD_GAGAL, Logic.CMD_DILEWATI,
                Logic.CMD_TERKIRIM, Logic.CMD_BELUM};
        new AlertDialog.Builder(this)
                .setTitle("Tandai " + e.accountNameSnapshot)
                .setMessage(reportOrNull != null
                        ? "Laporan yang ditempel tidak punya baris STATUS yang "
                                + "jelas, jadi aplikasi tidak menebak. "
                                + "Pilih statusnya sendiri:"
                        : "Pilih status akun ini untuk perintah ‘" + c.title + "’:")
                .setItems(labels, (d, which) -> {
                    e.status = values[which];
                    e.checkedAt = System.currentTimeMillis();
                    if (reportOrNull != null) {
                        e.reportSummary = Logic.reportSummary(reportOrNull);
                    }
                    if (e.status == Logic.CMD_TERKIRIM && e.sentAt == 0) {
                        e.sentAt = System.currentTimeMillis();
                    }
                    saveCommands(); rebuild();
                    toast(e.accountNameSnapshot + " ditandai "
                            + Logic.commandStatusLabel(e.status) + ".");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------- tab Monitor ----------

    private LinearLayout pageColumn() {
        LinearLayout col = vbox();
        int pad = screenWidthDp() >= 840 ? 48 : 20;
        col.setPadding(dp(pad), dp(8), dp(pad), dp(24));
        contentHost.addView(scrollOf(col), lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return col;
    }

    private View summaryCard(String title, String value, String sub) {
        LinearLayout card = vbox();
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(rounded(cSurface, 22, cBorder, 1));
        card.addView(text(title, 13, cMuted, true));
        card.addView(text(value, 26, cText, true));
        if (sub != null) card.addView(text(sub, 13, cMuted, false));
        return card;
    }

    private void buildMonitor() {
        LinearLayout col = pageColumn();
        col.addView(text("Monitor", 24, cText, true));
        TextView note = text("Ringkasan data lokal di perangkat ini saja. "
                + "Persentase terisi saat Anda membuka akun dan melihat "
                + "halaman Usage, atau diedit manual di panel detail.",
                14, cMuted, false);
        note.setPadding(0, dp(4), 0, dp(16));
        col.addView(note);

        Account active = find(activeId);
        long lastActivity = 0;
        String lastName = "-";
        for (Account a : accounts) {
            if (a.lastOpened > lastActivity) {
                lastActivity = a.lastOpened;
                lastName = a.name;
            }
        }
        boolean wide = screenWidthDp() >= 600;
        View[] cards = {
                summaryCard("Total slot", String.valueOf(accounts.size()), "tanpa batas"),
                summaryCard("Bertanda login", String.valueOf(markedCount()),
                        "konfirmasi Anda"),
                summaryCard("Akun aktif", active != null ? active.name : "-",
                        "dipantau"),
                summaryCard("Aktivitas terakhir",
                        Logic.relativeTime(System.currentTimeMillis(), lastActivity),
                        lastActivity > 0 ? lastName : "belum ada akun dibuka"),
        };
        int cols = wide ? 4 : 2;
        for (int i = 0; i < cards.length; i += cols) {
            LinearLayout row = hbox();
            for (int j = 0; j < cols; j++) {
                LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                p.setMargins(dp(5), dp(5), dp(5), dp(5));
                if (i + j < cards.length) row.addView(cards[i + j], p);
                else row.addView(new View(this), p);
            }
            col.addView(row);
        }

        TextView head = text("Pemakaian per akun", 19, cText, true);
        head.setPadding(0, dp(20), 0, dp(10));
        col.addView(head);
        // v3.0: urut pemakaian terendah dulu; —% (belum ada data) akhir.
        // Urutan grid tidak berubah — ini hanya tampilan Monitor.
        List<Account> byUsage = new ArrayList<>(accounts);
        byUsage.sort((x, y) -> {
            int c = Logic.compareUsageForMonitor(
                    x.usagePercent, y.usagePercent);
            return c != 0 ? c : Integer.compare(
                    accounts.indexOf(x), accounts.indexOf(y));
        });
        for (Account a : byUsage) {
            LinearLayout row = hbox();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            row.setMinimumHeight(dp(64));
            row.setBackground(rounded(cSurface, 18, cBorder, 1));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(a.name + ", "
                    + (a.usagePercent == Logic.USAGE_UNKNOWN
                            ? "persentase belum ada data"
                            : a.usagePercent + " persen")
                    + ", terakhir dibuka "
                    + Logic.relativeTime(System.currentTimeMillis(), a.lastOpened)
                    + ". Ketuk untuk membuka detail di tab Akun.");
            row.addView(avatarView(a, 44));
            LinearLayout names = vbox();
            LinearLayout.LayoutParams namesP = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            namesP.leftMargin = dp(14);
            TextView monitorName = text(
                    a.name + (a.id == activeId ? "  •  DIPANTAU" : ""),
                    16, cText, true);
            monitorName.setMaxLines(1);
            monitorName.setEllipsize(TextUtils.TruncateAt.END);
            names.addView(monitorName);
            names.addView(text("Posisi " + positionOf(a) + " • "
                    + Logic.relativeTime(System.currentTimeMillis(), a.lastOpened),
                    13, cMuted, false));
            View monitorBar = usageBarView(a.usagePercent,
                    dark ? 0xFF24345E : 0xFFD8E2EF);
            LinearLayout.LayoutParams monitorBarP = lp(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(6), 0);
            monitorBarP.topMargin = dp(6);
            names.addView(monitorBar, monitorBarP);
            row.addView(names, namesP);
            row.addView(text(Logic.formatUsagePercent(a.usagePercent),
                    16, usageColor(a.usagePercent), true));
            row.setOnClickListener(v -> {
                selectedId = a.id;
                currentTab = 0;
                save(); rebuild();
            });
            LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0);
            p.bottomMargin = dp(10);
            col.addView(row, p);
        }

        // ---- Unduhan lokal (v2.1) ----
        TextView dlHead = text("Unduhan", 19, cText, true);
        dlHead.setPadding(0, dp(24), 0, dp(4));
        col.addView(dlHead);
        TextView dlNote = text("Berkas yang Anda unduh di dalam aplikasi "
                + "tersimpan lokal di folder " + Downloads.FOLDER_LABEL
                + " (terlihat di File Manager; gambar/video juga di Galeri). "
                + "Ketuk untuk membuka. APK tidak diinstall otomatis.",
                13, cMuted, false);
        dlNote.setPadding(0, 0, 0, dp(10));
        col.addView(dlNote);

        List<Downloads.Record> downloads = Downloads.records(this);
        // Buang catatan yang berkasnya sudah tidak ada (dihapus dari File Manager).
        List<Downloads.Record> alive = new ArrayList<>();
        for (Downloads.Record r : downloads) {
            if (Downloads.recordExists(this, r)) alive.add(r);
            else Downloads.removeRecord(this, r);
            if (alive.size() >= 30) break;
        }
        if (alive.isEmpty()) {
            TextView empty = text("Belum ada unduhan. Buka akun, lalu unduh "
                    + "gambar, video, APK, atau berkas lain dari chat Muse — "
                    + "hasilnya muncul di sini dan di " + Downloads.FOLDER_LABEL + ".",
                    14, cMuted, false);
            empty.setPadding(dp(16), dp(14), dp(16), dp(14));
            empty.setBackground(rounded(cSurface, 18, cBorder, 1));
            col.addView(empty);
        }
        for (Downloads.Record r : alive) {
            LinearLayout row = hbox();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            row.setMinimumHeight(dp(64));
            row.setBackground(rounded(cSurface, 18, cBorder, 1));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(r.name + ", " + Logic.formatSize(r.size)
                    + ", diunduh " + Logic.relativeTime(
                            System.currentTimeMillis(), r.time)
                    + ". Ketuk untuk membuka berkas.");
            TextView glyph = text(downloadGlyph(r), 22, cAccent, true);
            glyph.setGravity(Gravity.CENTER);
            row.addView(glyph, lp(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            LinearLayout names = vbox();
            LinearLayout.LayoutParams namesP = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            namesP.leftMargin = dp(8);
            TextView nameText = text(r.name, 16, cText, true);
            nameText.setMaxLines(2);
            names.addView(nameText);
            names.addView(text(Logic.kindLabel(r.name, r.mime) + " • "
                    + Logic.formatSize(r.size) + " • "
                    + Logic.relativeTime(System.currentTimeMillis(), r.time),
                    13, cMuted, false));
            row.addView(names, namesP);
            row.addView(text("Buka", 14, cAccent, true));
            row.setOnClickListener(v -> {
                if (!Downloads.openRecord(this, r)) {
                    toast("Tidak ada aplikasi untuk membuka berkas ini, atau "
                            + "berkasnya sudah dipindah/dihapus dari "
                            + Downloads.FOLDER_LABEL + ".");
                    rebuild();
                }
            });
            LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0);
            p.bottomMargin = dp(10);
            col.addView(row, p);
        }
    }

    private String downloadGlyph(Downloads.Record r) {
        String kind = Logic.kindLabel(r.name, r.mime);
        if (kind.equals("Gambar")) return "▣";
        if (kind.equals("Video")) return "▶";
        if (kind.equals("Audio")) return "♪";
        if (kind.startsWith("Aplikasi")) return "⬇";
        if (kind.equals("Dokumen PDF")) return "▤";
        if (kind.equals("Arsip terkompresi")) return "▦";
        return "▭";
    }

    // ---------- tab VPN ----------

    private void buildVpn() {
        LinearLayout col = pageColumn();
        col.addView(text("VPN", 24, cText, true));
        boolean vpn = vpnActive();

        LinearLayout card = vbox();
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setBackground(rounded(cSurface, 24, vpn ? cAccent : cBorder, vpn ? 2 : 1));
        card.addView(text(vpn ? "● VPN perangkat aktif" : "○ VPN tidak terdeteksi",
                21, vpn ? cAccent : cText, true));
        TextView desc = text(vpn
                ? "Android melaporkan ada koneksi VPN yang sedang aktif di perangkat ini."
                : "Android tidak melaporkan koneksi VPN aktif saat ini. "
                        + "Nyalakan aplikasi VPN Anda, lalu ketuk Perbarui status.",
                15, cMuted, false);
        desc.setPadding(0, dp(8), 0, 0);
        card.addView(desc);
        LinearLayout.LayoutParams cardP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        cardP.topMargin = dp(16);
        col.addView(card, cardP);

        Button refresh = actionButton("Perbarui status", cSurface2, cText,
                "Perbarui status VPN perangkat");
        LinearLayout.LayoutParams rp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        rp.topMargin = dp(14);
        col.addView(refresh, rp);
        refresh.setOnClickListener(v -> rebuild());

        Button settings = actionButton("Buka pengaturan VPN Android",
                0xFF2DD4BF, 0xFF04211C, "Buka pengaturan VPN Android");
        LinearLayout.LayoutParams sp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        sp.topMargin = dp(10);
        col.addView(settings, sp);
        settings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (Exception ignored) {
                    toast("Tidak dapat membuka pengaturan.");
                }
            }
        });

        TextView explain = text("Penting: Multi Muse tidak menyediakan VPN dan tidak "
                + "mengubah alamat IP Anda. Tab ini hanya mendeteksi apakah VPN "
                + "perangkat (dari aplikasi VPN pilihan Anda) sedang aktif, dan "
                + "membantu membuka pengaturan VPN Android. Internet dipakai "
                + "WebView untuk membuka muse.ai saat Anda login/membuka akun, "
                + "dan untuk mengunduh berkas yang Anda klik sendiri ke folder "
                + Downloads.FOLDER_LABEL + "; aplikasi tidak memeriksa IP publik.",
                14, cMuted, false);
        explain.setPadding(0, dp(18), 0, 0);
        col.addView(explain);
    }

    // ---------- tab Atur ----------

    private void buildSettings() {
        LinearLayout col = pageColumn();
        col.addView(text("Atur", 24, cText, true));

        TextView themeHead = text("Tema", 18, cText, true);
        themeHead.setPadding(0, dp(18), 0, dp(8));
        col.addView(themeHead);

        RadioGroup group = new RadioGroup(this);
        group.setOrientation(screenWidthDp() >= 600
                ? RadioGroup.HORIZONTAL : RadioGroup.VERTICAL);
        String[][] themes = {{"gelap", "Gelap"}, {"terang", "Terang"}, {"sistem", "Sistem"}};
        for (String[] t : themes) {
            RadioButton rb = new RadioButton(this);
            rb.setText(t[1]);
            rb.setTextSize(16);
            rb.setTextColor(cText);
            rb.setMinHeight(dp(52));
            rb.setPadding(dp(8), dp(8), dp(20), dp(8));
            rb.setChecked(themePref.equals(t[0]));
            rb.setContentDescription("Tema " + t[1]);
            final String value = t[0];
            rb.setOnClickListener(v -> {
                themePref = value;
                prefs().edit().putString(KEY_THEME, value).apply();
                rebuild();
            });
            group.addView(rb);
        }
        col.addView(group);

        TextView screenHead = text("Layar akun", 18, cText, true);
        screenHead.setPadding(0, dp(22), 0, dp(8));
        col.addView(screenHead);
        boolean fullscreenPref = Logic.resolveFullscreenPref(
                prefs().contains(KEY_FULLSCREEN)
                        ? prefs().getBoolean(KEY_FULLSCREEN, false) : null);
        TextView screenNote = text("Mode layar penuh menyembunyikan bar atas "
                + "dan bawah aplikasi di layar akun agar halaman Muse "
                + "memenuhi layar. Keluar dengan pill \u2713\u22ee di tepi "
                + "kanan tengah, tombol kembali, atau usap dari tepi. "
                + "Pilihan ini diingat.", 14, cMuted, false);
        col.addView(screenNote);
        Button fullscreenToggle = actionButton(
                fullscreenPref ? "Layar penuh: Aktif" : "Layar penuh: Mati",
                cSurface, cText,
                "Ubah mode layar penuh layar akun, sekarang "
                        + (fullscreenPref ? "aktif" : "mati"));
        LinearLayout.LayoutParams fsP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        fsP.topMargin = dp(12);
        col.addView(fullscreenToggle, fsP);
        fullscreenToggle.setOnClickListener(v -> {
            prefs().edit().putBoolean(KEY_FULLSCREEN, !fullscreenPref).apply();
            rebuild();
            toast(!fullscreenPref
                    ? "Layar penuh aktif untuk layar akun."
                    : "Layar penuh dimatikan.");
        });

        TextView dataHead = text("Data", 18, cText, true);
        dataHead.setPadding(0, dp(22), 0, dp(8));
        col.addView(dataHead);
        TextView dataNote = text("Data slot (nama, avatar, tanda login, catatan, "
                + "persentase pemakaian), "
                + "Ruang Perintah (perintah, antrean, catatan laporan), dan "
                + "sesi login tiap akun tersimpan lokal di perangkat ini saja, "
                + "terpisah per slot. Aplikasi tidak menyimpan password/token dan "
                + "tidak punya server sendiri. Berkas hasil unduhan tersimpan di "
                + "folder publik " + Downloads.FOLDER_LABEL + " dan TIDAK ikut "
                + "terhapus oleh reset data di bawah.", 14, cMuted, false);
        col.addView(dataNote);

        Button reset = actionButton("Reset semua data", cDangerBg, cDangerText,
                "Reset semua data Multi Muse");
        LinearLayout.LayoutParams resetP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        resetP.topMargin = dp(14);
        col.addView(reset, resetP);
        reset.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Reset semua data?")
                .setMessage("Semua slot, Ruang Perintah (perintah, antrean, dan "
                        + "catatan laporan), catatan lokal, dan sesi login tersimpan "
                        + "di perangkat ini akan dihapus/dibersihkan, lalu kembali "
                        + "ke 4 slot awal. Akun Muse Anda sendiri tidak terpengaruh. "
                        + "Berkas di folder " + Downloads.FOLDER_LABEL
                        + " tidak ikut terhapus.")
                .setPositiveButton("Reset", (d, w) -> {
                    prefs().edit().remove(KEY_FULLSCREEN)
                            .remove(KEY_COMMANDS).apply();
                    commands.clear();
                    nextCommandId = 1;
                    openCommandId = -1;
                    creatingCommand = false;
                    List<String> profiles = new ArrayList<>();
                    for (Account a : accounts) profiles.add(a.profile);
                    seedDefaults();
                    save();
                    for (String profile : profiles) cleanupProfile(profile);
                    if (!multiProfileSupported()) {
                        // Tanpa profil terpisah semua slot berbagi satu sesi;
                        // reset sekalian membersihkannya.
                        try {
                            android.webkit.CookieManager.getInstance()
                                    .removeAllCookies(null);
                            android.webkit.WebStorage.getInstance().deleteAllData();
                        } catch (Exception ignored) {
                        }
                    }
                    rebuild();
                    toast("Data direset dan semua sesi dibersihkan.");
                })
                .setNegativeButton("Batal", null)
                .show());

        TextView aboutHead = text("Tentang", 18, cText, true);
        aboutHead.setPadding(0, dp(24), 0, dp(8));
        col.addView(aboutHead);
        TextView about = text("Multi Muse v" + VERSION + "\n\n"
                + "Semua akun Muse dalam satu tempat, tanpa batas jumlah slot. "
                + "Tambah akun = login dulu di halaman resmi muse.ai di dalam "
                + "aplikasi, baru slot tersimpan. Tiap slot punya sesi login "
                + "terpisah di perangkat ini.\n\n"
                + "Urutan profil:\n"
                + "• Tekan-tahan kartu akun lalu seret untuk mengatur urutan, "
                + "atau pakai tombol Geser di panel detail. Urutan tersimpan "
                + "dan berlaku di tab Akun, Monitor, dan pilihan akun perintah "
                + "baru. Nama, sesi, dan status tiap akun tidak berubah; "
                + "yang berubah hanya posisinya. Kartu Tambah selalu di akhir.\n\n"
                + "Persentase:\n"
                + "• Kartu akun hanya menampilkan persentase pemakaian "
                + "mingguan + bar tipis. Angka terisi sendiri bila Anda "
                + "membuka akun dan melihat Settings > General > Usage, "
                + "atau diedit manual di panel detail. Aplikasi tidak "
                + "meminta data usage ke server dan tidak membuka sesi "
                + "akun di latar belakang.\n\n"
                + "Ruang Perintah:\n"
                + "• Tulis perintah sekali, kirim berurutan ke banyak akun "
                + "(tempel + kirim oleh Anda), target bawaan chat baru.\n"
                + "• Laporan terpisah per akun; cek satu-satu dan tempel "
                + "laporannya agar status tercatat. Aplikasi tidak mengirim "
                + "atau membaca pesan otomatis.\n\n"
                + "Layar akun:\n"
                + "• Bar atas/bawah ramping; tombol \u26f6 untuk layar penuh, "
                + "pill \u2713\u22ee di tepi kanan untuk keluar.\n"
                + "• Bar bawah sembunyi otomatis saat keyboard tampil.\n\n"
                + "Unduhan:\n"
                + "• Berkas yang Anda unduh di dalam aplikasi tersimpan lokal di "
                + Downloads.FOLDER_LABEL + " (gambar/video juga muncul di Galeri).\n"
                + "• APK hasil unduhan tidak diinstall otomatis.\n\n"
                + "Batasan keamanan:\n"
                + "• Aplikasi tidak membaca/menyimpan password atau token. Cookie "
                + "sesi hanya diteruskan sebagai header unduhan yang Anda minta, "
                + "di memori saja, tidak disimpan/dicatat.\n"
                + "• Status login berdasarkan konfirmasi Anda setelah login.\n"
                + "• Tidak ada otomatisasi login/pembuatan akun.\n"
                + "• Internet untuk membuka muse.ai dan mengunduh berkas pilihan Anda.\n"
                + "• VPN hanya dideteksi; aplikasi ini tidak menyediakan VPN.\n"
                + "• Jangan isi password di kolom label/catatan.",
                14, cMuted, false);
        col.addView(about);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }
}
