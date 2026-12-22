package id.multimuse.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Unduhan lokal Multi Muse (v2.1).
 *
 * Berkas yang pengguna klik sendiri di halaman yang ia buka diunduh DI DALAM
 * aplikasi (streaming, bukan dimuat utuh ke RAM) dan disimpan ke folder
 * publik Download/Multi Muse. Android 10+: lewat MediaStore — gambar ke
 * koleksi Images, video ke Video, audio ke Audio (sehingga muncul di
 * Galeri), berkas lain ke Downloads; semuanya dengan RELATIVE_PATH
 * Download/Multi Muse dan tanpa permission storage. Android 9 ke bawah:
 * berkas biasa di Download/Multi Muse + pemindaian media, butuh
 * WRITE_EXTERNAL_STORAGE (diminta LoginActivity saat unduhan pertama).
 *
 * Pilihan implementasi: unduhan sendiri (HttpURLConnection) BUKAN
 * DownloadManager sistem, karena DownloadManager akan mempersistensikan
 * header (termasuk cookie sesi) ke database sistem. Di sini cookie profil
 * slot hanya hidup di memori sebagai header request yang pengguna minta,
 * hanya dikirim ke host asal (redirect beda host = cookie dibuang), tidak
 * pernah dicatat ke log, disimpan, atau ditampilkan. Konsekuensinya:
 * unduhan berjalan selama proses aplikasi hidup (notifikasi progres
 * membantu); bila aplikasi dimatikan paksa di tengah unduhan, unduhan
 * berhenti dan entri setengah jadi dibersihkan pada start berikutnya.
 *
 * Catatan unduhan lokal (nama/uri/ukuran/waktu/mime — bukan isi berkas)
 * disimpan di SharedPreferences untuk daftar "Unduhan" di tab Monitor,
 * karena query MediaStore untuk berkas non-media milik aplikasi lain
 * tidak andal. Berkasnya sendiri tetap di Download/Multi Muse dan tidak
 * ikut terhapus oleh reset data aplikasi.
 */
public final class Downloads {

    public static final String FOLDER_LABEL = "Download/Multi Muse";
    private static final String RELATIVE_PATH = "Download/Multi Muse";
    private static final String PREFS = "multi_muse";
    private static final String KEY_RECORDS = "downloads_v1";
    private static final String CHANNEL_ID = "unduhan";
    private static final int MAX_REDIRECTS = 5;
    private static final long MAX_BLOB_BYTES = Logic.MAX_BLOB_READ_BYTES; // 1 GB
    private static final long MAX_DATA_BYTES = 256L * 1024 * 1024;  // 256 MB

    private static final ExecutorService EXECUTOR =
            Executors.newFixedThreadPool(2);
    private static final AtomicInteger NEXT_NOTIF_ID = new AtomicInteger(5000);
    private static final AtomicInteger ACTIVE = new AtomicInteger(0);
    /** Nama yang sedang diunduh, agar dua unduhan bersamaan tidak bentrok. */
    private static final Set<String> RESERVED_NAMES = new HashSet<>();

    private Downloads() {}

    /** Satu permintaan unduhan. Cookie hanya di memori, tidak pernah disimpan. */
    public static final class Request {
        public String url;
        public String userAgent;
        public String mime;
        public long contentLength = -1;
        public String fileName;      // nama pilihan pengguna (sudah disanitasi)
        public String cookie;        // HANYA memori; dibuang setelah selesai/gagal final
        public String referer;       // halaman asal, hanya dikirim ke host yang sama
        // blob: diisi LoginActivity lewat JS bridge; bukan URL jaringan.
        public boolean isBlob;
        public boolean isData;
    }

    public interface Callback {
        void onDone(Record record);
        /** request masih memegang cookie di memori agar bisa "Coba lagi". */
        void onFail(Request request, String message);
    }

    public static final class Record {
        public String name = "";
        public String uri = "";
        public String mime = "";
        public long size;
        public long time;
    }

    // ---------- titik masuk ----------

    /** Mulai unduhan http/https atau data:. blob: lewat {@link BlobCapture}. */
    public static void start(Context context, Request request, Callback callback) {
        Context app = context.getApplicationContext();
        ACTIVE.incrementAndGet();
        int notifId = NEXT_NOTIF_ID.incrementAndGet();
        notifyProgress(app, notifId, request.fileName, -1, -1);
        toast(app, "Mengunduh " + request.fileName + "…");
        EXECUTOR.execute(() -> {
            Dest dest = null;
            try {
                if (request.isData) {
                    dest = openDest(app, request.fileName, request.mime);
                    final Dest dataDest = dest;
                    long written = writeDataUrl(request.url, dest.out,
                            (done, total) -> notifyProgress(
                                    app, notifId, dataDest.finalName, done, total));
                    finishSuccess(app, notifId, request, dest, written, callback);
                } else {
                    downloadHttp(app, notifId, request, callback);
                }
            } catch (DownloadException e) {
                if (dest != null) dest.abort(app);
                finishFail(app, notifId, request, e.getMessage(), callback);
            } catch (Exception e) {
                if (dest != null) dest.abort(app);
                finishFail(app, notifId, request,
                        "Unduhan gagal: " + friendly(e), callback);
            }
        });
    }

    private static void downloadHttp(Context app, int notifId,
                                     Request request, Callback callback)
            throws Exception {
        String currentUrl = request.url;
        String originalHost = Logic.hostOf(currentUrl);
        boolean originalHttps = currentUrl.toLowerCase().startsWith("https://");
        Dest dest = null;
        try {
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                HttpURLConnection conn =
                        (HttpURLConnection) new URL(currentUrl).openConnection();
                conn.setInstanceFollowRedirects(false); // redirect ditangani manual
                conn.setConnectTimeout(20_000);
                conn.setReadTimeout(60_000);
                conn.setRequestProperty("Accept", "*/*");
                conn.setRequestProperty("Accept-Encoding", "identity");
                if (request.userAgent != null && !request.userAgent.isEmpty()) {
                    conn.setRequestProperty("User-Agent", request.userAgent);
                }
                boolean sameHost = originalHost.equals(Logic.hostOf(currentUrl));
                if (sameHost) {
                    // Cookie sesi slot: hanya ke host asal, hanya lewat HTTPS,
                    // hanya di memori. Unduhan HTTP polos tidak membawa cookie.
                    if (currentUrl.toLowerCase().startsWith("https://")
                            && request.cookie != null && !request.cookie.isEmpty()) {
                        conn.setRequestProperty("Cookie", request.cookie);
                    }
                    if (request.referer != null
                            && originalHost.equals(Logic.hostOf(request.referer))) {
                        conn.setRequestProperty("Referer", request.referer);
                    }
                }
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303
                        || code == 307 || code == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (location == null || location.isEmpty()) {
                        throw new DownloadException(
                                "Server mengalihkan unduhan tanpa alamat tujuan.");
                    }
                    URL next = new URL(new URL(currentUrl), location);
                    String nextUrl = next.toString();
                    if (originalHttps
                            && nextUrl.toLowerCase().startsWith("http://")) {
                        throw new DownloadException("Unduhan dibatalkan demi "
                                + "keamanan: server mengalihkan koneksi aman "
                                + "(HTTPS) ke koneksi tidak terenkripsi (HTTP).");
                    }
                    if (!nextUrl.toLowerCase().startsWith("https://")
                            && !nextUrl.toLowerCase().startsWith("http://")) {
                        throw new DownloadException(
                                "Server mengalihkan unduhan ke alamat yang tidak didukung.");
                    }
                    currentUrl = nextUrl;
                    continue;
                }
                if (code < 200 || code >= 300) {
                    conn.disconnect();
                    if (code == 401 || code == 403) {
                        throw new DownloadException("Server menolak unduhan ("
                                + code + "). Sesi login slot ini mungkin sudah "
                                + "berakhir — login lagi lalu coba unduh ulang.");
                    }
                    if (code == 404) {
                        throw new DownloadException(
                                "Berkas tidak ditemukan di server (404).");
                    }
                    throw new DownloadException(
                            "Server menjawab dengan kode " + code + ".");
                }

                String actualMime = normalizeMime(conn.getContentType());
                // Halaman HTML yang menyamar jadi berkas binary hampir pasti
                // halaman login/error, bukan berkas yang diminta.
                String expectedMime = normalizeMime(request.mime);
                if ("text/html".equals(actualMime)
                        && !expectedMime.isEmpty()
                        && !"text/html".equals(expectedMime)) {
                    conn.disconnect();
                    throw new DownloadException("Server mengembalikan halaman "
                            + "web, bukan berkasnya. Sesi login slot ini mungkin "
                            + "sudah berakhir — login lagi lalu coba unduh ulang.");
                }

                String finalMime = !actualMime.isEmpty()
                        && !"application/octet-stream".equals(actualMime)
                        ? actualMime
                        : (!expectedMime.isEmpty() ? expectedMime
                                : Logic.mimeForFileName(request.fileName));
                String finalName = request.fileName;
                if (Logic.extensionOf(finalName).isEmpty()) {
                    String ext = Logic.extensionForMime(finalMime);
                    if (!ext.isEmpty()) finalName = finalName + "." + ext;
                }
                long total = conn.getContentLengthLong();
                if (total < 0) total = request.contentLength;

                dest = openDest(app, finalName, finalMime);
                final Dest httpDest = dest;
                long written;
                try (InputStream in = conn.getInputStream()) {
                    written = copyStream(in, dest.out, total,
                            (done, t) -> notifyProgress(
                                    app, notifId, httpDest.finalName, done, t));
                } finally {
                    conn.disconnect();
                }
                if (total > 0 && written != total) {
                    throw new DownloadException("Unduhan terputus: diterima "
                            + Logic.formatSize(written) + " dari "
                            + Logic.formatSize(total) + ". Coba lagi.");
                }
                request.mime = finalMime;
                finishSuccess(app, notifId, request, dest, written, callback);
                dest = null;
                return;
            }
            throw new DownloadException("Terlalu banyak pengalihan dari server.");
        } catch (DownloadException e) {
            if (dest != null) dest.abort(app);
            throw e;
        } catch (Exception e) {
            if (dest != null) dest.abort(app);
            throw e;
        }
    }

    // ---------- data: URL ----------

    private interface Progress {
        void onProgress(long done, long total);
    }

    private static long writeDataUrl(String dataUrl, OutputStream out,
                                     Progress progress) throws Exception {
        int comma = dataUrl.indexOf(',');
        if (comma < 0) throw new DownloadException("Data unduhan tidak valid.");
        String header = dataUrl.substring(0, comma).toLowerCase();
        String payload = dataUrl.substring(comma + 1);
        boolean base64 = header.endsWith(";base64");
        long estimated = base64 ? (long) payload.length() * 3 / 4 : payload.length();
        if (estimated > MAX_DATA_BYTES) {
            throw new DownloadException("Berkas data terlalu besar ("
                    + Logic.formatSize(estimated) + ", batas "
                    + Logic.formatSize(MAX_DATA_BYTES) + ").");
        }
        long written = 0;
        if (base64) {
            // Dekode per potongan selaras 4 karakter agar tidak memuat
            // seluruh berkas ke RAM sekaligus.
            String clean = payload.replaceAll("\\s", "");
            int chunk = 4 * 16384;
            for (int i = 0; i < clean.length(); i += chunk) {
                String part = clean.substring(i, Math.min(clean.length(), i + chunk));
                byte[] decoded = Base64.decode(part, Base64.DEFAULT);
                out.write(decoded);
                written += decoded.length;
                if (written > MAX_DATA_BYTES) {
                    throw new DownloadException("Berkas data terlalu besar.");
                }
                progress.onProgress(written, estimated);
            }
        } else {
            // Dekode persen per byte agar data biner tidak rusak.
            java.io.ByteArrayOutputStream buf =
                    new java.io.ByteArrayOutputStream();
            for (int i = 0; i < payload.length(); i++) {
                char c = payload.charAt(i);
                if (c == '%' && i + 2 < payload.length()) {
                    int hi = Character.digit(payload.charAt(i + 1), 16);
                    int lo = Character.digit(payload.charAt(i + 2), 16);
                    if (hi >= 0 && lo >= 0) {
                        buf.write(hi * 16 + lo);
                        i += 2;
                        continue;
                    }
                }
                byte[] encoded = String.valueOf(c)
                        .getBytes(StandardCharsets.UTF_8);
                buf.write(encoded, 0, encoded.length);
                if (buf.size() > 65536) {
                    buf.writeTo(out);
                    written += buf.size();
                    buf.reset();
                    if (written > MAX_DATA_BYTES) {
                        throw new DownloadException("Berkas data terlalu besar.");
                    }
                    progress.onProgress(written, estimated);
                }
            }
            buf.writeTo(out);
            written += buf.size();
            progress.onProgress(written, written);
        }
        out.flush();
        return written;
    }

    /** Perkiraan ukuran data: URL untuk dialog konfirmasi; -1 bila ragu. */
    public static long dataUrlSize(String dataUrl) {
        if (dataUrl == null) return -1;
        int comma = dataUrl.indexOf(',');
        if (comma < 0) return -1;
        String header = dataUrl.substring(0, comma).toLowerCase();
        long payload = dataUrl.length() - comma - 1;
        return header.endsWith(";base64") ? payload * 3 / 4 : payload;
    }

    public static String dataUrlMime(String dataUrl) {
        if (dataUrl == null) return "";
        int comma = dataUrl.indexOf(',');
        if (comma < 0) return "";
        String header = dataUrl.substring("data:".length(), comma);
        int semi = header.indexOf(';');
        String mime = (semi >= 0 ? header.substring(0, semi) : header).trim();
        return mime.isEmpty() ? "text/plain" : mime.toLowerCase();
    }

    // ---------- blob: lewat JS bridge (hanya blob yang pengguna klik) ----------

    /**
     * Penangkap blob (v2.8, diperkuat v2.9): pembacaan dimulai SEGERA
     * saat pengguna mengklik unduh, dari salinan Blob yang ditahan hook
     * document-start (lihat BlobScripts) atau cadangan fetch/XHR.
     * Potongan base64 256 KB bertoken ditulis ke berkas sementara
     * privat (cache aplikasi) selagi dialog konfirmasi tampil. Berkas
     * hanya dipindah ke Download/Multi Muse setelah pengguna menekan
     * Unduh; Batal menghapus berkas sementara. Batas baca 1 GB.
     * Kegagalan menyebut tahap + kode singkat (Logic.formatBlobError)
     * agar bisa di-screenshot; tanpa token/cookie/isi berkas.
     */
    public static final class BlobCapture {
        private final Context app;
        private final Request request;
        private final Logic.BlobFlow flow = new Logic.BlobFlow();
        private final int notifId;
        private File tempFile;
        private OutputStream tempOut;
        private long written;
        private long total = -1;
        private String failure;
        private int source = Logic.SRC_NONE;
        private Callback callback;
        private boolean activeCounted;
        private long lastProgressAt;

        public BlobCapture(Context context, Request request) {
            this.app = context.getApplicationContext();
            this.request = request;
            this.notifId = NEXT_NOTIF_ID.incrementAndGet();
        }

        public synchronized void begin() throws Exception {
            File dir = new File(app.getCacheDir(), "blob-capture");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new DownloadException(
                        Logic.formatBlobError(Logic.ERR_CACHE, null));
            }
            tempFile = File.createTempFile("capture-", ".tmp", dir);
            tempOut = new FileOutputStream(tempFile);
        }

        /** Metadata dari halaman: ukuran + mime blob yang sebenarnya. */
        public synchronized boolean meta(long size, String mime) {
            if (flow.state() != Logic.BlobFlow.CAPTURING) return false;
            if (size > MAX_BLOB_BYTES) {
                captureFailed(Logic.formatBlobError(Logic.ERR_TOO_LARGE, null)
                        + " Ukuran berkas " + Logic.formatSize(size) + ".");
                return false;
            }
            total = size;
            String m = normalizeMime(mime);
            if (!m.isEmpty() && !"application/octet-stream".equals(m)) {
                request.mime = m;
            }
            if (size > 0) request.contentLength = size;
            return true;
        }

        /** @return false bila melebihi batas / sudah selesai / dibatalkan. */
        public synchronized boolean writeChunk(String base64Chunk) {
            if (flow.state() != Logic.BlobFlow.CAPTURING || tempOut == null) {
                return false;
            }
            try {
                byte[] decoded = Base64.decode(base64Chunk, Base64.DEFAULT);
                written += decoded.length;
                if (written > MAX_BLOB_BYTES) {
                    captureFailed(Logic.formatBlobError(
                            Logic.ERR_TOO_LARGE, null));
                    return false;
                }
                tempOut.write(decoded);
                if (flow.isConfirmed()) {
                    long now = System.currentTimeMillis();
                    if (now - lastProgressAt > 700) {
                        lastProgressAt = now;
                        notifyProgress(app, notifId, request.fileName,
                                written, total);
                    }
                }
                return true;
            } catch (Exception e) {
                captureFailed(Logic.formatBlobError(
                        Logic.ERR_CHUNK_WRITE, null)
                        + " Detail: " + friendly(e));
                return false;
            }
        }

        /** Seluruh blob terbaca. Simpan bila pengguna sudah konfirmasi. */
        public synchronized void captureComplete() {
            if (flow.state() != Logic.BlobFlow.CAPTURING) return;
            if (total >= 0 && written != total) {
                captureFailed(Logic.formatBlobError(
                        Logic.ERR_CHUNK_WRITE, null)
                        + " Detail: terbaca " + Logic.formatSize(written)
                        + " dari " + Logic.formatSize(total) + ".");
                return;
            }
            closeTemp();
            if (flow.captureComplete() == Logic.BlobFlow.ACT_SAVE_NOW) {
                saveAsync();
            }
        }

        /** Pembacaan gagal; sebelum konfirmasi hanya dicatat untuk dialog. */
        public synchronized void captureFailed(String message) {
            if (flow.isTerminal()) return;
            failure = message;
            closeTemp();
            int act = flow.captureFailed();
            if (act == Logic.BlobFlow.ACT_FAIL) {
                deleteTemp();
                finishFailCounted(message);
            } else {
                deleteTemp();
            }
        }

        /**
         * Pengguna menekan Unduh. Mengembalikan false bila tangkapan sudah
         * gagal/dibatalkan (dialog menampilkan alasannya).
         */
        public synchronized boolean confirm(String finalName, Callback cb) {
            request.fileName = finalName;
            callback = cb;
            int act = flow.confirm();
            if (act == Logic.BlobFlow.ACT_REJECT) return false;
            ACTIVE.incrementAndGet();
            activeCounted = true;
            notifyProgress(app, notifId, request.fileName, written, total);
            toast(app, "Mengunduh " + request.fileName + "…");
            if (act == Logic.BlobFlow.ACT_SAVE_NOW) saveAsync();
            return true;
        }

        /** Batal sebelum konfirmasi: hentikan, hapus berkas sementara. */
        public synchronized void cancel() {
            if (flow.cancel() != Logic.BlobFlow.ACT_DISCARD) return;
            closeTemp();
            deleteTemp();
        }

        /** Layar akun ditutup di tengah pembacaan/simpan. */
        public synchronized void abortForPageClosed() {
            if (flow.isTerminal()) return;
            // Sudah tertangkap utuh dan sedang disimpan: halaman tidak
            // lagi dibutuhkan, biarkan penyimpanan selesai.
            if (flow.state() == Logic.BlobFlow.SAVING) return;
            if (!flow.isConfirmed()) {
                cancel();
                return;
            }
            failure = Logic.formatBlobError(Logic.ERR_PAGE_CLOSED, null);
            closeTemp();
            flow.captureFailed();
            if (flow.state() == Logic.BlobFlow.SAVING) flow.saveFailed();
            deleteTemp();
            finishFailCounted(failure);
        }

        public synchronized int state() { return flow.state(); }
        public synchronized long bytes() { return written; }
        public synchronized long total() { return total; }
        public synchronized String failure() { return failure; }
        /** Sumber baca yang mengunci tangkapan (untuk info dialog). */
        public synchronized void setSource(int source) {
            this.source = source;
        }
        public synchronized int source() { return source; }
        public synchronized boolean isDone() { return flow.isTerminal(); }
        public Request request() { return request; }

        private void saveAsync() {
            final File src = tempFile;
            EXECUTOR.execute(() -> {
                Dest dest = null;
                try {
                    synchronized (BlobCapture.this) {
                        dest = openDest(app, request.fileName, request.mime);
                    }
                    final Dest d = dest;
                    long copied;
                    try (InputStream in = new java.io.FileInputStream(src)) {
                        copied = copyStream(in, d.out, written,
                                (done, t) -> notifyProgress(
                                        app, notifId, d.finalName, done, t));
                    }
                    if (copied != written) {
                        throw new DownloadException(
                                "berkas sementara tidak terbaca utuh ("
                                + Logic.formatSize(copied) + " dari "
                                + Logic.formatSize(written) + ")");
                    }
                    synchronized (BlobCapture.this) {
                        flow.saveComplete();
                        deleteTemp();
                    }
                    finishSuccess(app, notifId, request, dest, copied, callback);
                    synchronized (BlobCapture.this) { activeCounted = false; }
                } catch (Exception e) {
                    if (dest != null) dest.abort(app);
                    String detail = e instanceof DownloadException
                            ? e.getMessage() : friendly(e);
                    String msg = Logic.formatBlobError(Logic.ERR_SAVE, null)
                            + " Detail: " + detail;
                    synchronized (BlobCapture.this) {
                        failure = msg;
                        flow.saveFailed();
                        deleteTemp();
                    }
                    finishFailCounted(msg);
                }
            });
        }

        private void finishFailCounted(String message) {
            // finishFail mengurangi ACTIVE; pastikan hanya sekali terhitung.
            boolean counted;
            synchronized (this) {
                counted = activeCounted;
                activeCounted = false;
            }
            if (counted) {
                finishFail(app, notifId, request, message, callback);
            } else if (callback != null) {
                // Belum pernah terhitung (seharusnya tidak terjadi setelah
                // konfirmasi); tetap laporkan ke pemanggil.
                Callback cb = callback;
                new Handler(Looper.getMainLooper())
                        .post(() -> cb.onFail(request, message));
            }
        }

        private void closeTemp() {
            try { if (tempOut != null) tempOut.close(); } catch (Exception ignored) {}
            tempOut = null;
        }

        private void deleteTemp() {
            if (tempFile != null) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
                tempFile = null;
            }
        }
    }

    public static long maxBlobBytes() {
        return MAX_BLOB_BYTES;
    }

    // ---------- tujuan berkas: MediaStore / folder publik lama ----------

    private static final class Dest {
        Uri uri;          // content uri (MediaStore atau provider berkas)
        File file;        // hanya Android <= 9
        OutputStream out;
        String finalName;
        String mime;

        void abort(Context app) {
            try { if (out != null) out.close(); } catch (Exception ignored) {}
            synchronized (RESERVED_NAMES) {
                RESERVED_NAMES.remove(finalName);
            }
            try {
                if (file != null) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                } else if (uri != null) {
                    app.getContentResolver().delete(uri, null, null);
                }
            } catch (Exception ignored) {}
        }
    }

    private static Dest openDest(Context app, String desiredName, String mime)
            throws Exception {
        String normalized = normalizeMime(mime);
        final String safeMime = normalized.isEmpty()
                ? Logic.mimeForFileName(desiredName) : normalized;
        Dest dest = new Dest();
        dest.mime = safeMime;
        synchronized (RESERVED_NAMES) {
            dest.finalName = Logic.dedupeFileName(desiredName,
                    name -> RESERVED_NAMES.contains(name)
                            || nameExists(app, name, safeMime));
            RESERVED_NAMES.add(dest.finalName);
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                Uri collection = collectionFor(safeMime);
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, dest.finalName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, safeMime);
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                dest.uri = app.getContentResolver().insert(collection, values);
                if (dest.uri == null
                        && !collection.equals(MediaStore.Downloads
                                .getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY))) {
                    // Koleksi media menolak jenis ini (mis. SVG): simpan
                    // sebagai unduhan biasa di folder yang sama.
                    dest.uri = app.getContentResolver().insert(
                            MediaStore.Downloads.getContentUri(
                                    MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
                }
                if (dest.uri == null) {
                    throw new DownloadException(
                            "Android menolak membuat berkas di " + FOLDER_LABEL + ".");
                }
                dest.out = app.getContentResolver().openOutputStream(dest.uri, "w");
                if (dest.out == null) {
                    throw new DownloadException(
                            "Tidak dapat membuka berkas tujuan untuk ditulis.");
                }
            } else {
                File dir = new File(
                        Environment.getExternalStoragePublicDirectory(
                                Environment.DIRECTORY_DOWNLOADS),
                        "Multi Muse");
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new DownloadException(
                            "Folder " + FOLDER_LABEL + " tidak dapat dibuat.");
                }
                dest.file = new File(dir, dest.finalName);
                dest.out = new FileOutputStream(dest.file);
                dest.uri = DownloadFileProvider.uriFor(dest.finalName);
            }
        } catch (Exception e) {
            synchronized (RESERVED_NAMES) {
                RESERVED_NAMES.remove(dest.finalName);
            }
            if (dest.uri != null && Build.VERSION.SDK_INT >= 29) {
                try {
                    app.getContentResolver().delete(dest.uri, null, null);
                } catch (Exception ignored) {}
            }
            throw e;
        }
        return dest;
    }

    private static Uri collectionFor(String mime) {
        if (mime.startsWith("image/")) {
            return MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        if (mime.startsWith("video/")) {
            return MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        if (mime.startsWith("audio/")) {
            return MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        return MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    }

    /** Apakah nama sudah dipakai di Download/Multi Muse atau catatan kita. */
    private static boolean nameExists(Context app, String name, String mime) {
        if (Build.VERSION.SDK_INT >= 29) {
            // Periksa semua koleksi yang mungkin memuat nama ini di folder kita.
            Uri[] collections = {
                    MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            };
            for (Uri collection : collections) {
                try (android.database.Cursor c = app.getContentResolver().query(
                        collection,
                        new String[]{MediaStore.MediaColumns._ID},
                        MediaStore.MediaColumns.RELATIVE_PATH + " IN (?,?) AND "
                                + MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                        new String[]{RELATIVE_PATH, RELATIVE_PATH + "/", name},
                        null)) {
                    if (c != null && c.moveToFirst()) return true;
                } catch (Exception ignored) {
                }
            }
        } else {
            File f = new File(new File(
                    Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS), "Multi Muse"), name);
            if (f.exists()) return true;
        }
        for (Record r : records(app)) {
            if (name.equals(r.name) && recordExists(app, r)) return true;
        }
        return false;
    }

    /** Bersihkan entri MediaStore setengah jadi milik aplikasi ini. */
    public static void cleanupPending(Context context) {
        if (Build.VERSION.SDK_INT < 29) return;
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            // Jangan sentuh entri pending milik unduhan yang sedang berjalan
            // di proses ini; yang dibersihkan hanya sisa proses sebelumnya.
            if (ACTIVE.get() > 0) return;
            Uri[] collections = {
                    MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            };
            for (Uri collection : collections) {
                try {
                    app.getContentResolver().delete(collection,
                            MediaStore.MediaColumns.IS_PENDING + "=1 AND "
                                    + MediaStore.MediaColumns.OWNER_PACKAGE_NAME + "=?",
                            new String[]{app.getPackageName()});
                } catch (Exception ignored) {
                }
            }
        });
    }

    // ---------- selesai / gagal ----------

    private static void finishSuccess(Context app, int notifId, Request request,
                                      Dest dest, long written, Callback callback) {
        ACTIVE.decrementAndGet();
        request.cookie = null; // buang dari memori sesegera mungkin
        Record record = new Record();
        record.name = dest.finalName;
        record.mime = dest.mime;
        record.size = written;
        record.time = System.currentTimeMillis();
        try {
            dest.out.close();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                app.getContentResolver().update(dest.uri, values, null, null);
                record.uri = dest.uri.toString();
                try (android.database.Cursor c = app.getContentResolver().query(
                        dest.uri,
                        new String[]{MediaStore.MediaColumns.DISPLAY_NAME},
                        null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        String actual = c.getString(0);
                        if (actual != null && !actual.isEmpty()) {
                            record.name = actual;
                        }
                    }
                } catch (Exception ignored) {
                }
            } else {
                record.uri = dest.uri.toString();
                // Agar gambar/video lama muncul di Galeri.
                MediaScannerConnection.scanFile(app,
                        new String[]{dest.file.getAbsolutePath()},
                        new String[]{dest.mime}, null);
            }
        } catch (Exception ignored) {
            record.uri = dest.uri != null ? dest.uri.toString() : "";
        }
        synchronized (RESERVED_NAMES) {
            RESERVED_NAMES.remove(dest.finalName);
        }
        addRecord(app, record);
        notifyDone(app, notifId, record);
        toast(app, "Tersimpan di " + FOLDER_LABEL + "/" + record.name);
        if (callback != null) {
            new Handler(Looper.getMainLooper()).post(() -> callback.onDone(record));
        }
    }

    private static void finishFail(Context app, int notifId, Request request,
                                   String message, Callback callback) {
        ACTIVE.decrementAndGet();
        String msg = message == null || message.isEmpty()
                ? "Unduhan gagal." : message;
        notifyFail(app, notifId, request.fileName, msg);
        toast(app, msg);
        if (callback != null) {
            new Handler(Looper.getMainLooper())
                    .post(() -> callback.onFail(request, msg));
        } else {
            request.cookie = null;
        }
    }

    private static long copyStream(InputStream in, OutputStream out, long total,
                                   Progress progress) throws Exception {
        byte[] buffer = new byte[64 * 1024];
        long written = 0;
        long lastAt = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
            written += n;
            long now = System.currentTimeMillis();
            if (now - lastAt > 700) {
                lastAt = now;
                progress.onProgress(written, total);
            }
        }
        out.flush();
        progress.onProgress(written, total);
        return written;
    }

    // ---------- catatan unduhan lokal ----------

    private static SharedPreferences prefs(Context app) {
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized List<Record> records(Context context) {
        Context app = context.getApplicationContext();
        List<Record> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(app).getString(KEY_RECORDS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Record r = new Record();
                r.name = o.optString("name", "");
                r.uri = o.optString("uri", "");
                r.mime = o.optString("mime", "");
                r.size = o.optLong("size", 0);
                r.time = o.optLong("time", 0);
                if (!r.name.isEmpty() && !r.uri.isEmpty()) list.add(r);
            }
        } catch (Exception ignored) {
        }
        list.sort((a, b) -> Long.compare(b.time, a.time));
        return list;
    }

    private static synchronized void addRecord(Context app, Record record) {
        List<Record> list = records(app);
        list.removeIf(r -> r.uri.equals(record.uri));
        list.add(0, record);
        if (list.size() > 200) list = list.subList(0, 200);
        saveRecords(app, list);
    }

    public static synchronized void removeRecord(Context context, Record record) {
        Context app = context.getApplicationContext();
        List<Record> list = records(app);
        list.removeIf(r -> r.uri.equals(record.uri));
        saveRecords(app, list);
    }

    private static void saveRecords(Context app, List<Record> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Record r : list) {
                JSONObject o = new JSONObject();
                o.put("name", r.name);
                o.put("uri", r.uri);
                o.put("mime", r.mime);
                o.put("size", r.size);
                o.put("time", r.time);
                arr.put(o);
            }
            prefs(app).edit().putString(KEY_RECORDS, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static boolean recordExists(Context context, Record record) {
        try {
            Uri uri = Uri.parse(record.uri);
            if (DownloadFileProvider.AUTHORITY.equals(uri.getAuthority())) {
                File f = DownloadFileProvider.fileFor(record.name);
                return f != null && f.exists();
            }
            try (android.os.ParcelFileDescriptor pfd = context
                    .getApplicationContext().getContentResolver()
                    .openFileDescriptor(uri, "r")) {
                return pfd != null;
            }
        } catch (Exception e) {
            return false;
        }
    }

    /** Buka berkas hasil unduhan; APK diserahkan ke installer Android. */
    public static boolean openRecord(Context context, Record record) {
        try {
            String mime = record.mime == null || record.mime.isEmpty()
                    ? Logic.mimeForFileName(record.name) : record.mime;
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(Uri.parse(record.uri), mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- notifikasi ----------

    private static NotificationManager notificationManager(Context app) {
        NotificationManager nm = (NotificationManager)
                app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26
                && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Unduhan", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Progres dan hasil unduhan Multi Muse");
            nm.createNotificationChannel(channel);
        }
        return nm;
    }

    private static boolean canNotify(Context app) {
        if (Build.VERSION.SDK_INT >= 33) {
            return app.checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private static Notification.Builder builder(Context app) {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Notification.Builder(app, CHANNEL_ID);
        }
        return new Notification.Builder(app);
    }

    private static void notifyProgress(Context app, int id, String name,
                                       long done, long total) {
        if (!canNotify(app)) return;
        NotificationManager nm = notificationManager(app);
        if (nm == null) return;
        String text;
        Notification.Builder b = builder(app)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Mengunduh " + name)
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        if (total > 0 && done >= 0) {
            int pct = (int) Math.min(100, done * 100 / total);
            b.setProgress(100, pct, false);
            text = pct + "% • " + Logic.formatSize(done)
                    + " dari " + Logic.formatSize(total)
                    + " • " + FOLDER_LABEL;
        } else if (done > 0) {
            b.setProgress(0, 0, true);
            text = Logic.formatSize(done) + " terunduh • " + FOLDER_LABEL;
        } else {
            b.setProgress(0, 0, true);
            text = "Menyiapkan unduhan ke " + FOLDER_LABEL + "…";
        }
        b.setContentText(text);
        try {
            nm.notify(id, b.build());
        } catch (Exception ignored) {
        }
    }

    private static void notifyDone(Context app, int id, Record record) {
        if (!canNotify(app)) return;
        NotificationManager nm = notificationManager(app);
        if (nm == null) return;
        Intent open = new Intent(Intent.ACTION_VIEW);
        String mime = record.mime == null || record.mime.isEmpty()
                ? Logic.mimeForFileName(record.name) : record.mime;
        open.setDataAndType(Uri.parse(record.uri), mime);
        open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(app, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = builder(app)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Unduhan selesai")
                .setContentText(record.name + " • " + Logic.formatSize(record.size)
                        + " • " + FOLDER_LABEL)
                .setStyle(new Notification.BigTextStyle().bigText(
                        record.name + "\n" + Logic.formatSize(record.size)
                                + " • tersimpan di " + FOLDER_LABEL
                                + "\nKetuk untuk membuka."))
                .setContentIntent(pi)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.stat_sys_download_done,
                        "Buka file", pi).build())
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(id, n);
        } catch (Exception ignored) {
        }
    }

    private static void notifyFail(Context app, int id, String name, String message) {
        if (!canNotify(app)) return;
        NotificationManager nm = notificationManager(app);
        if (nm == null) return;
        Notification n = builder(app)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Unduhan gagal: " + name)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(id, n);
        } catch (Exception ignored) {
        }
    }

    // ---------- util ----------

    private static String normalizeMime(String mime) {
        if (mime == null) return "";
        String m = mime.trim().toLowerCase();
        int semi = m.indexOf(';');
        if (semi >= 0) m = m.substring(0, semi).trim();
        return m;
    }

    private static String friendly(Exception e) {
        String msg = e.getMessage();
        if (e instanceof java.net.UnknownHostException) {
            return "tidak dapat menghubungi server. Periksa internet/VPN Anda.";
        }
        if (e instanceof java.net.SocketTimeoutException) {
            return "koneksi ke server kehabisan waktu. Periksa internet/VPN Anda.";
        }
        if (e instanceof javax.net.ssl.SSLException) {
            return "koneksi aman (HTTPS) bermasalah. Periksa jaringan/VPN Anda.";
        }
        if (e instanceof java.io.IOException && msg != null
                && msg.toLowerCase().contains("no space")) {
            return "ruang penyimpanan perangkat penuh.";
        }
        return msg == null || msg.isEmpty() ? e.getClass().getSimpleName() : msg;
    }

    private static void toast(Context app, String msg) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(app, msg, Toast.LENGTH_LONG).show());
    }

    private static final class DownloadException extends Exception {
        DownloadException(String message) {
            super(message);
        }
    }
}
