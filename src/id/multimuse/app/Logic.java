package id.multimuse.app;

/** Logika murni (tanpa Android) agar bisa diuji di JVM biasa. */
public final class Logic {

    private Logic() {}

    /**
     * Jumlah slot TIDAK dibatasi aplikasi (sejak v2.0).
     * Batas praktisnya hanya ruang penyimpanan perangkat, karena tiap slot
     * punya profil sesi WebView sendiri di disk.
     */
    public static boolean canAdd(int currentCount) {
        return currentCount >= 0;
    }

    /**
     * Nama profil WebView untuk satu slot. Harus unik dan tidak pernah
     * dipakai ulang oleh slot lain, supaya sesi tidak tertukar dan sisa
     * data profil lama tidak bocor ke akun baru.
     * token: string unik dari pemanggil (mis. UUID tanpa tanda hubung).
     */
    public static String profileName(String token) {
        String t = token == null ? "" : token.replaceAll("[^A-Za-z0-9_]", "");
        if (t.isEmpty()) t = "slot";
        return "mm_" + t;
    }

    public static boolean isOwnProfileName(String name) {
        return name != null && name.startsWith("mm_") && name.length() > 3;
    }

    /**
     * Alur tambah akun v2.0: slot hanya boleh dibuat SETELAH pengguna
     * login di dalam aplikasi dan mengonfirmasi penyimpanan.
     * confirmed=false (batal/back) -> jangan buat slot, bersihkan profil calon.
     */
    public static boolean shouldCreateSlot(boolean loginConfirmedByUser) {
        return loginConfirmedByUser;
    }

    /** Format waktu relatif Bahasa Indonesia. ts<=0 artinya belum pernah. */
    public static String relativeTime(long nowMs, long tsMs) {
        if (tsMs <= 0) return "Belum pernah";
        long diff = nowMs - tsMs;
        if (diff < 0) diff = 0;
        long sec = diff / 1000;
        if (sec < 45) return "Baru saja";
        long min = sec / 60;
        if (min < 1) return "1 menit lalu";
        if (min < 60) return min + " menit lalu";
        long hour = min / 60;
        if (hour < 24) return hour + " jam lalu";
        long day = hour / 24;
        if (day == 1) return "Kemarin";
        if (day < 30) return day + " hari lalu";
        long month = day / 30;
        if (month < 12) return month + " bulan lalu";
        long year = day / 365;
        return Math.max(1, year) + " tahun lalu";
    }

    /** Inisial avatar: maks 2 karakter, huruf besar; fallback dari nama. */
    public static String sanitizeInitial(String raw, String fallbackName) {
        String s = raw == null ? "" : raw.trim();
        if (s.isEmpty() && fallbackName != null) s = fallbackName.trim();
        if (s.isEmpty()) return "A";
        // Ambil maks 2 code point pertama.
        int end = s.offsetByCodePoints(0, Math.min(2, s.codePointCount(0, s.length())));
        return s.substring(0, end).toUpperCase();
    }

    public static String defaultSlotName(int slotNumber) {
        return "Akun " + slotNumber;
    }

    // ---------- unduhan lokal (v2.1): logika nama berkas, murni & teruji ----------

    /** Ekstensi baku untuk mime type yang lazim diunduh. "" bila tidak dikenal. */
    public static String extensionForMime(String mime) {
        if (mime == null) return "";
        String m = mime.trim().toLowerCase();
        int semi = m.indexOf(';');
        if (semi >= 0) m = m.substring(0, semi).trim();
        switch (m) {
            case "application/vnd.android.package-archive": return "apk";
            case "image/jpeg": return "jpg";
            case "image/png": return "png";
            case "image/gif": return "gif";
            case "image/webp": return "webp";
            case "image/svg+xml": return "svg";
            case "image/bmp": return "bmp";
            case "image/heic": return "heic";
            case "image/heif": return "heif";
            case "image/avif": return "avif";
            case "video/mp4": return "mp4";
            case "video/webm": return "webm";
            case "video/quicktime": return "mov";
            case "video/x-matroska": return "mkv";
            case "video/3gpp": return "3gp";
            case "audio/mpeg": return "mp3";
            case "audio/mp4": case "audio/x-m4a": return "m4a";
            case "audio/ogg": return "ogg";
            case "audio/wav": case "audio/x-wav": return "wav";
            case "audio/flac": return "flac";
            case "application/pdf": return "pdf";
            case "application/zip": case "application/x-zip-compressed": return "zip";
            case "application/x-rar-compressed": case "application/vnd.rar": return "rar";
            case "application/x-7z-compressed": return "7z";
            case "application/gzip": case "application/x-gzip": return "gz";
            case "application/x-tar": return "tar";
            case "text/plain": return "txt";
            case "text/html": return "html";
            case "text/csv": return "csv";
            case "application/json": return "json";
            case "application/msword": return "doc";
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document":
                return "docx";
            case "application/vnd.ms-excel": return "xls";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":
                return "xlsx";
            case "application/vnd.ms-powerpoint": return "ppt";
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation":
                return "pptx";
            case "application/epub+zip": return "epub";
            default:
                // image/x-foo -> x-foo yang aman, video/avi dsb.
                if ((m.startsWith("image/") || m.startsWith("video/")
                        || m.startsWith("audio/")) && m.indexOf('/') > 0) {
                    String sub = m.substring(m.indexOf('/') + 1)
                            .replaceAll("[^a-z0-9]", "");
                    if (sub.length() >= 2 && sub.length() <= 5) return sub;
                }
                return "";
        }
    }

    /** Mime type dari ekstensi nama berkas (untuk membuka berkas hasil unduhan). */
    public static String mimeForFileName(String name) {
        String ext = extensionOf(name);
        switch (ext) {
            case "apk": return "application/vnd.android.package-archive";
            case "jpg": case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "gif": return "image/gif";
            case "webp": return "image/webp";
            case "svg": return "image/svg+xml";
            case "bmp": return "image/bmp";
            case "heic": return "image/heic";
            case "heif": return "image/heif";
            case "avif": return "image/avif";
            case "mp4": case "m4v": return "video/mp4";
            case "webm": return "video/webm";
            case "mov": return "video/quicktime";
            case "mkv": return "video/x-matroska";
            case "3gp": return "video/3gpp";
            case "mp3": return "audio/mpeg";
            case "m4a": return "audio/mp4";
            case "ogg": case "oga": return "audio/ogg";
            case "wav": return "audio/wav";
            case "flac": return "audio/flac";
            case "pdf": return "application/pdf";
            case "zip": return "application/zip";
            case "rar": return "application/vnd.rar";
            case "7z": return "application/x-7z-compressed";
            case "gz": return "application/gzip";
            case "tar": return "application/x-tar";
            case "txt": case "log": case "md": return "text/plain";
            case "html": case "htm": return "text/html";
            case "csv": return "text/csv";
            case "json": return "application/json";
            case "doc": return "application/msword";
            case "docx": return "application/vnd.openxmlformats-officedocument"
                    + ".wordprocessingml.document";
            case "xls": return "application/vnd.ms-excel";
            case "xlsx": return "application/vnd.openxmlformats-officedocument"
                    + ".spreadsheetml.sheet";
            case "ppt": return "application/vnd.ms-powerpoint";
            case "pptx": return "application/vnd.openxmlformats-officedocument"
                    + ".presentationml.presentation";
            case "epub": return "application/epub+zip";
            default: return "application/octet-stream";
        }
    }

    /** Ekstensi huruf kecil tanpa titik; "" bila tidak ada / tidak masuk akal. */
    public static String extensionOf(String name) {
        if (name == null) return "";
        String n = name.trim();
        int dot = n.lastIndexOf('.');
        if (dot <= 0 || dot == n.length() - 1) return "";
        String ext = n.substring(dot + 1).toLowerCase();
        if (ext.length() > 10 || !ext.matches("[a-z0-9]+")) return "";
        return ext;
    }

    /** Label jenis berkas berbahasa Indonesia untuk dialog konfirmasi. */
    public static String kindLabel(String fileName, String mime) {
        String m = mime == null ? "" : mime.trim().toLowerCase();
        String ext = extensionOf(fileName);
        if ("apk".equals(ext)
                || m.equals("application/vnd.android.package-archive")) {
            return "Aplikasi Android (APK)";
        }
        if (m.startsWith("image/") || mimeForFileName(fileName).startsWith("image/")) {
            return "Gambar";
        }
        if (m.startsWith("video/") || mimeForFileName(fileName).startsWith("video/")) {
            return "Video";
        }
        if (m.startsWith("audio/") || mimeForFileName(fileName).startsWith("audio/")) {
            return "Audio";
        }
        if ("pdf".equals(ext) || m.equals("application/pdf")) return "Dokumen PDF";
        if (ext.equals("zip") || ext.equals("rar") || ext.equals("7z")
                || ext.equals("gz") || ext.equals("tar")) return "Arsip terkompresi";
        if (!ext.isEmpty()) return "Berkas ." + ext.toUpperCase();
        return "Berkas";
    }

    /**
     * Bersihkan nama berkas dari server/pengguna: buang komponen path
     * (anti path-traversal), karakter ilegal Windows/Android, titik/spasi
     * di awal-akhir, dan batasi panjang sambil mempertahankan ekstensi.
     * Mengembalikan "" bila tidak ada sisa yang aman.
     */
    public static String sanitizeFileName(String raw) {
        if (raw == null) return "";
        String n = raw.trim();
        // Buang semua komponen direktori, gaya Unix maupun Windows.
        n = n.replace('\\', '/');
        int slash = n.lastIndexOf('/');
        if (slash >= 0) n = n.substring(slash + 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (c < 0x20 || c == 0x7F || "<>:\"|?*".indexOf(c) >= 0) {
                sb.append('_');
            } else {
                sb.append(c);
            }
        }
        n = sb.toString().trim();
        // Titik di awal = berkas tersembunyi / sisa ".." — buang.
        while (n.startsWith(".") || n.startsWith(" ")) n = n.substring(1).trim();
        while (n.endsWith(".") || n.endsWith(" ")) {
            n = n.substring(0, n.length() - 1).trim();
        }
        if (n.isEmpty() || n.equals("..")) return "";
        // Nama cadangan Windows tidak boleh dipakai apa adanya.
        String base = n;
        int dot = n.lastIndexOf('.');
        if (dot > 0) base = n.substring(0, dot);
        String upper = base.toUpperCase();
        if (upper.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) n = "_" + n;
        // Batasi 120 karakter, ekstensi dipertahankan.
        if (n.length() > 120) {
            String ext = extensionOf(n);
            if (!ext.isEmpty()) {
                n = n.substring(0, 120 - ext.length() - 1).trim() + "." + ext;
            } else {
                n = n.substring(0, 120).trim();
            }
        }
        return n;
    }

    /** Dekode persen-encoding UTF-8 pada path URL (+ TIDAK berarti spasi). */
    public static String percentDecode(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                int hi = Character.digit(s.charAt(i + 1), 16);
                int lo = Character.digit(s.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    bytes.write(hi * 16 + lo);
                    i += 2;
                    continue;
                }
            }
            if (bytes.size() > 0) {
                out.append(new String(bytes.toByteArray(),
                        java.nio.charset.StandardCharsets.UTF_8));
                bytes.reset();
            }
            out.append(c);
        }
        if (bytes.size() > 0) {
            out.append(new String(bytes.toByteArray(),
                    java.nio.charset.StandardCharsets.UTF_8));
        }
        return out.toString();
    }

    /** Ambil filename / filename* (RFC 5987) dari header Content-Disposition. */
    public static String fileNameFromContentDisposition(String disposition) {
        if (disposition == null) return "";
        String star = null;
        String plain = null;
        for (String part : disposition.split(";")) {
            String p = part.trim();
            String lower = p.toLowerCase();
            if (lower.startsWith("filename*=")) {
                String v = p.substring("filename*=".length()).trim();
                // Bentuk: charset'lang'nilai-terkode-persen
                int q1 = v.indexOf('\'');
                int q2 = q1 >= 0 ? v.indexOf('\'', q1 + 1) : -1;
                if (q2 >= 0) v = v.substring(q2 + 1);
                star = percentDecode(stripQuotes(v));
            } else if (lower.startsWith("filename=")) {
                plain = stripQuotes(p.substring("filename=".length()).trim());
            }
        }
        String chosen = star != null && !star.isEmpty() ? star : plain;
        return chosen == null ? "" : chosen;
    }

    private static String stripQuotes(String v) {
        if (v == null) return "";
        String s = v.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length() - 1);
        }
        return s;
    }

    /** Nama berkas dari segmen terakhir path URL; "" bila tidak meyakinkan. */
    public static String fileNameFromUrl(String url) {
        if (url == null) return "";
        String u = url.trim();
        int hash = u.indexOf('#');
        if (hash >= 0) u = u.substring(0, hash);
        int query = u.indexOf('?');
        if (query >= 0) u = u.substring(0, query);
        // Skema data:/blob: tidak membawa nama berkas yang bisa dipercaya.
        String lower = u.toLowerCase();
        if (lower.startsWith("data:") || lower.startsWith("blob:")) return "";
        int slash = u.lastIndexOf('/');
        String last = slash >= 0 ? u.substring(slash + 1) : u;
        last = percentDecode(last).trim();
        // Segmen tanpa titik biasanya nama rute, bukan nama berkas.
        if (last.isEmpty() || extensionOf(last).isEmpty()) return "";
        return last;
    }

    /**
     * Tentukan nama berkas akhir unduhan: Content-Disposition dulu, lalu
     * URL, lalu nama generik + ekstensi dari mime. Ekstensi yang hilang
     * dilengkapi dari mime; ekstensi yang sudah ada tidak diganti
     * (mis. .jpeg tetap .jpeg, .apk tetap .apk).
     */
    public static String resolveDownloadFileName(String url, String disposition,
                                                 String mime, String fallbackBase) {
        String name = sanitizeFileName(fileNameFromContentDisposition(disposition));
        if (name.isEmpty()) name = sanitizeFileName(fileNameFromUrl(url));
        String ext = extensionForMime(mime);
        if (name.isEmpty()) {
            String base = sanitizeFileName(fallbackBase);
            if (base.isEmpty()) base = "unduhan";
            // Buang ekstensi pada base generik agar tidak dobel.
            String baseExt = extensionOf(base);
            if (!baseExt.isEmpty() && !ext.isEmpty()) {
                base = base.substring(0, base.length() - baseExt.length() - 1);
            }
            name = ext.isEmpty() ? base : base + "." + ext;
            return name;
        }
        if (extensionOf(name).isEmpty() && !ext.isEmpty()) {
            name = name + "." + ext;
        }
        return name;
    }

    /**
     * Hindari menimpa berkas lama diam-diam: "a.jpg" -> "a (1).jpg" -> ...
     * exists: pemeriksa keberadaan nama (folder/MediaStore/catatan).
     */
    public static String dedupeFileName(String name,
                                        java.util.function.Predicate<String> exists) {
        String clean = sanitizeFileName(name);
        if (clean.isEmpty()) clean = "unduhan";
        if (exists == null || !exists.test(clean)) return clean;
        String ext = extensionOf(clean);
        String base = ext.isEmpty() ? clean
                : clean.substring(0, clean.length() - ext.length() - 1);
        for (int i = 1; i < 10000; i++) {
            String candidate = base + " (" + i + ")"
                    + (ext.isEmpty() ? "" : "." + ext);
            if (!exists.test(candidate)) return candidate;
        }
        return base + " (" + System.currentTimeMillis() + ")"
                + (ext.isEmpty() ? "" : "." + ext);
    }

    /** Ukuran berkas ringkas Bahasa Indonesia. <=0 = tidak diketahui. */
    public static String formatSize(long bytes) {
        if (bytes < 0) return "ukuran tidak diketahui";
        if (bytes < 1024) return bytes + " B";
        String[] units = {"KB", "MB", "GB", "TB"};
        double v = bytes;
        int u = -1;
        while (v >= 1024 && u < units.length - 1) {
            v /= 1024;
            u++;
        }
        String num = v >= 100
                ? String.valueOf(Math.round(v))
                : String.format(java.util.Locale.US, "%.1f", v)
                        .replace('.', ',').replace(",0", "");
        return num + " " + units[u];
    }

    /** Host dari URL http/https (huruf kecil); "" bila bukan http/https. */
    public static String hostOf(String url) {
        if (url == null) return "";
        String u = url.trim();
        String lower = u.toLowerCase();
        int start;
        if (lower.startsWith("https://")) start = 8;
        else if (lower.startsWith("http://")) start = 7;
        else return "";
        String rest = u.substring(start);
        int end = rest.length();
        for (char sep : new char[]{'/', '?', '#'}) {
            int idx = rest.indexOf(sep);
            if (idx >= 0 && idx < end) end = idx;
        }
        String authority = rest.substring(0, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        int colon = authority.indexOf(':');
        if (colon >= 0) authority = authority.substring(0, colon);
        return authority.toLowerCase();
    }

    // ---------- v2.2: chrome layar akun ramping + layar penuh ----------

    /** Preferensi layar penuh tersimpan; belum pernah diatur = mati. */
    public static boolean resolveFullscreenPref(Boolean stored) {
        return stored != null && stored;
    }

    /**
     * Keyboard dianggap tampil bila inset IME jauh lebih besar dari
     * navigation bar. Ambang 80dp menghindari salah deteksi dari gesture
     * bar / nav bar 3 tombol (umumnya <=48dp).
     */
    public static boolean isKeyboardVisible(int imeBottomDp, int navBottomDp) {
        return imeBottomDp > Math.max(80, navBottomDp + 40);
    }

    /** Bar atas aplikasi hanya tampil di luar mode layar penuh. */
    public static boolean topBarVisible(boolean fullscreen) {
        return !fullscreen;
    }

    /**
     * Bar bawah aplikasi disembunyikan di mode layar penuh DAN saat
     * keyboard tampil, agar message box Muse tidak tertutup/terjepit.
     */
    public static boolean bottomBarVisible(boolean fullscreen, boolean keyboardVisible) {
        return !fullscreen && !keyboardVisible;
    }

    /** Pill melayang hanya perlu di mode layar penuh (jalan keluar). */
    public static boolean floatingPillVisible(boolean fullscreen) {
        return fullscreen;
    }

    /**
     * Label tombol utama bar bawah: lengkap di layar lebar, ringkas di
     * layar sempit / font besar agar tidak mendorong tombol lain keluar.
     * contentDescription tetap memakai label lengkap.
     */
    public static String primaryActionLabel(boolean isNew, int widthDp, float fontScale) {
        boolean compact = widthDp < 400 || fontScale > 1.15f;
        if (isNew) return compact ? "✓ Simpan akun" : "✓ Sudah login — simpan akun";
        return compact ? "✓ Selesai" : "✓ Selesai — sudah login";
    }

    public static boolean isApk(String fileName, String mime) {
        return "apk".equals(extensionOf(fileName))
                || (mime != null && mime.trim().toLowerCase()
                        .startsWith("application/vnd.android.package-archive"));
    }

    // ---------- v2.3: Ruang Perintah (manual, berurutan) ----------
    // Aplikasi TIDAK mengirim/membaca pesan otomatis. Logika di sini hanya
    // antrean, template, dan parse laporan yang ditempel pengguna sendiri.

    public static final int CMD_BELUM = 0;
    public static final int CMD_DIBUKA = 1;
    public static final int CMD_TERKIRIM = 2;
    public static final int CMD_SELESAI = 3;
    public static final int CMD_GAGAL = 4;
    public static final int CMD_DILEWATI = 5;

    public static final String TARGET_CHAT_BARU = "baru";
    public static final String TARGET_MAIN_CHAT = "main";
    public static final String TARGET_CHAT_TERBUKA = "terbuka";

    /** Target chat bawaan Ruang Perintah: chat baru agar bersih. */
    public static String defaultTargetChat() {
        return TARGET_CHAT_BARU;
    }

    public static String targetChatLabel(String target) {
        if (TARGET_MAIN_CHAT.equals(target)) return "Main chat";
        if (TARGET_CHAT_TERBUKA.equals(target)) return "Chat yang sedang terbuka";
        return "Chat baru";
    }

    public static String normalizeTargetChat(String target) {
        if (TARGET_MAIN_CHAT.equals(target) || TARGET_CHAT_TERBUKA.equals(target)) {
            return target;
        }
        return TARGET_CHAT_BARU;
    }

    public static String commandStatusLabel(int status) {
        switch (status) {
            case CMD_DIBUKA: return "Dibuka";
            case CMD_TERKIRIM: return "Terkirim";
            case CMD_SELESAI: return "Selesai";
            case CMD_GAGAL: return "Gagal";
            case CMD_DILEWATI: return "Dilewati";
            default: return "Belum dibuka";
        }
    }

    /** Perintah hanya bisa dibuat bila isi tidak kosong dan ada target slot. */
    public static boolean canCreateCommand(String body, int targetCount) {
        return body != null && !body.trim().isEmpty() && targetCount > 0;
    }

    /**
     * Indeks antrean berikutnya yang belum terkirim (Belum dibuka / Dibuka).
     * -1 bila semua sudah terkirim/selesai/gagal/dilewati.
     */
    public static int nextQueueIndex(java.util.List<Integer> statuses) {
        if (statuses == null) return -1;
        for (int i = 0; i < statuses.size(); i++) {
            int s = statuses.get(i) == null ? CMD_BELUM : statuses.get(i);
            if (s == CMD_BELUM || s == CMD_DIBUKA) return i;
        }
        return -1;
    }

    /** Hitung progres: [total, terkirim, selesai, gagal, dilewati, belum]. */
    public static int[] commandProgress(java.util.List<Integer> statuses) {
        int[] out = new int[6];
        if (statuses == null) return out;
        out[0] = statuses.size();
        for (Integer boxed : statuses) {
            int s = boxed == null ? CMD_BELUM : boxed;
            if (s == CMD_TERKIRIM) out[1]++;
            else if (s == CMD_SELESAI) { out[1]++; out[2]++; }
            else if (s == CMD_GAGAL) { out[1]++; out[3]++; }
            else if (s == CMD_DILEWATI) out[4]++;
            else out[5]++;
        }
        return out;
    }

    /**
     * Ulangi yang gagal: hanya status Gagal kembali ke Belum dibuka;
     * status lain (termasuk Selesai) tidak diganggu.
     */
    public static java.util.List<Integer> retryFailedStatuses(
            java.util.List<Integer> statuses) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        if (statuses == null) return out;
        for (Integer boxed : statuses) {
            int s = boxed == null ? CMD_BELUM : boxed;
            out.add(s == CMD_GAGAL ? CMD_BELUM : s);
        }
        return out;
    }

    public static final int REPORT_NONE = 0;
    public static final int REPORT_SELESAI = 1;
    public static final int REPORT_GAGAL = 2;

    /**
     * Parse baris STATUS dari laporan yang ditempel pengguna sendiri.
     * Toleran huruf besar/kecil, spasi, dan hiasan markdown di awal baris.
     * Mengambil baris STATUS valid TERAKHIR. Baris yang memuat SELESAI dan
     * GAGAL sekaligus dianggap ambigu dan diabaikan (tidak menebak).
     */
    public static int parseStatusReport(String report) {
        int result = REPORT_NONE;
        if (report == null) return result;
        for (String rawLine : report.split("\\R")) {
            String line = rawLine.trim()
                    .replaceAll("^[>*#\\-\\s]+", "")
                    .replace("**", "").replace("`", "").trim();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                    "(?i)^STATUS\\s*:\\s*(.*)$").matcher(line);
            if (!m.matches()) continue;
            String rest = m.group(1).trim().toUpperCase();
            boolean selesai = rest.matches("^SELESAI\\b.*");
            boolean gagal = rest.matches("^GAGAL\\b.*");
            // Ambigu bila kata lain muncul lagi setelahnya.
            if (selesai && rest.contains("GAGAL")) continue;
            if (gagal && rest.contains("SELESAI")) continue;
            if (selesai) result = REPORT_SELESAI;
            else if (gagal) result = REPORT_GAGAL;
        }
        return result;
    }

    /**
     * Ringkasan laporan untuk papan: baris STATUS terakhir (bila ada) +
     * baris isi pertama yang bermakna, dipotong rapi maks ~240 karakter.
     */
    public static String reportSummary(String report) {
        if (report == null) return "";
        String statusLine = "";
        String firstLine = "";
        for (String rawLine : report.split("\\R")) {
            String line = rawLine.trim().replace("**", "").replace("`", "").trim();
            if (line.isEmpty()) continue;
            if (line.matches("(?i)^STATUS\\s*:.*")) statusLine = line;
            else if (firstLine.isEmpty()) firstLine = line;
        }
        String out = statusLine.isEmpty() ? firstLine
                : (firstLine.isEmpty() || firstLine.equals(statusLine)
                        ? statusLine : statusLine + " — " + firstLine);
        if (out.length() > 240) out = out.substring(0, 237).trim() + "…";
        return out;
    }

    public static final String STATUS_INSTRUCTION =
            "Di akhir laporanmu, tulis baris persis salah satu dari:\n"
            + "STATUS: SELESAI\n"
            + "atau\n"
            + "STATUS: GAGAL — <alasan singkat>\n"
            + "lalu ringkasan singkat hasil dan bukti verifikasinya.";

    /** Perintah final yang disalin: isi + instruksi STATUS bila diminta. */
    public static String finalCommandText(String body, boolean includeStatus) {
        String b = body == null ? "" : body.trim();
        if (!includeStatus || b.isEmpty()) return b;
        if (b.toUpperCase().contains("STATUS: SELESAI")) return b;
        return b + "\n\n" + STATUS_INSTRUCTION;
    }

    private static String orPlaceholder(String value, String placeholder) {
        return value == null || value.trim().isEmpty() ? placeholder : value.trim();
    }

    public static String templateInstallSkill(String repoUrl, String skillName) {
        String repo = orPlaceholder(repoUrl, "<link repo GitHub skill>");
        String skill = orPlaceholder(skillName, "<nama skill>");
        return "Install skill \"" + skill + "\" dari repo GitHub berikut "
                + "ke workspace Muse akun ini:\n" + repo + "\n\n"
                + "Langkah:\n"
                + "1. Baca README dan SKILL.md di repo itu, periksa lisensinya.\n"
                + "2. Install skill-nya ke folder custom skills akun ini "
                + "sesuai petunjuk repo.\n"
                + "3. Verifikasi skill muncul di katalog skill dan bisa dipakai.\n"
                + "4. Laporkan nama skill, versi/commit, lokasi terpasang, "
                + "dan hasil verifikasinya. Bila gagal, sebutkan error persisnya.";
    }

    public static String templateUpdateSkill(String repoUrl, String skillName) {
        String repo = orPlaceholder(repoUrl, "<link repo GitHub skill>");
        String skill = orPlaceholder(skillName, "<nama skill>");
        return "Update skill \"" + skill + "\" yang sudah terpasang di akun ini "
                + "dari repo GitHub berikut:\n" + repo + "\n\n"
                + "Langkah:\n"
                + "1. Catat versi/commit skill yang sekarang terpasang.\n"
                + "2. Ambil versi terbaru dari repo, baca changelog/README bila ada.\n"
                + "3. Update tanpa menghapus pengaturan/catatan lokal saya.\n"
                + "4. Verifikasi skill tetap muncul di katalog dan bisa dipakai.\n"
                + "5. Laporkan versi sebelum → sesudah dan hasil verifikasinya. "
                + "Bila gagal, sebutkan error persisnya.";
    }

    public static String templateCheckSkill(String skillName) {
        String skill = orPlaceholder(skillName, "<nama skill>");
        return "Cek skill \"" + skill + "\" di akun ini:\n"
                + "1. Apakah skill itu terpasang dan muncul di katalog skill?\n"
                + "2. Di mana lokasi foldernya dan versi/commit-nya bila ada?\n"
                + "3. Apakah ada error atau bagian yang rusak/kurang?\n"
                + "Laporkan hasilnya singkat dan jujur.";
    }

    // ---------- v2.4: geser urutan profil akun ----------
    // Urutan akun = urutan list akun yang tersimpan. Menggeser hanya
    // mengubah posisi di list; identitas akun (id, profil sesi, nama,
    // status) tidak berubah. Kartu Tambah bukan bagian urutan.

    /**
     * Pindahkan elemen dari indeks asal ke indeks tujuan (drag & drop).
     * Tujuan dijepit ke rentang list. Mengembalikan true bila urutan
     * benar-benar berubah; asal/tujuan tidak valid = tidak berubah.
     */
    public static <T> boolean moveInList(java.util.List<T> list, int from, int to) {
        if (list == null || list.isEmpty()) return false;
        if (from < 0 || from >= list.size()) return false;
        int target = Math.max(0, Math.min(to, list.size() - 1));
        if (target == from) return false;
        T item = list.remove(from);
        list.add(target, item);
        return true;
    }

    /**
     * Geser satu posisi (tombol Geser kiri/kanan): delta -1 / +1.
     * Di ujung list tidak berubah dan mengembalikan false.
     */
    public static <T> boolean moveBy(java.util.List<T> list, int index, int delta) {
        if (list == null || index < 0 || index >= list.size() || delta == 0) {
            return false;
        }
        int target = index + delta;
        if (target < 0 || target >= list.size()) return false;
        return moveInList(list, index, target);
    }

    /**
     * Indeks tujuan drag dari posisi tengah kartu yang diseret.
     * firstCenter: tengah sel pertama; pitch: jarak antar tengah sel.
     * Hasil dijepit 0..count-1, jadi menyeret ke kartu Tambah (setelah
     * akun terakhir) menaruh di posisi akun terakhir, bukan melewatinya.
     */
    public static int dragTargetIndex(float centerX, float centerY,
                                      float firstCenterX, float firstCenterY,
                                      float pitchX, float pitchY,
                                      int cols, int count) {
        if (count <= 0 || cols <= 0) return -1;
        float px = pitchX > 0 ? pitchX : 1f;
        float py = pitchY > 0 ? pitchY : 1f;
        int col = Math.round((centerX - firstCenterX) / px);
        int row = Math.round((centerY - firstCenterY) / py);
        col = Math.max(0, Math.min(col, cols - 1));
        row = Math.max(0, row);
        int index = row * cols + col;
        return Math.max(0, Math.min(index, count - 1));
    }

    /**
     * Indeks visual kartu lain saat drag: kartu di antara asal dan tujuan
     * bergeser satu posisi memberi ruang. Kartu yang diseret sendiri
     * mengikuti jari, bukan fungsi ini.
     */
    public static int visualIndexDuringDrag(int homeIndex, int dragFrom, int dragTo) {
        if (homeIndex == dragFrom) return dragTo;
        if (dragFrom < dragTo && homeIndex > dragFrom && homeIndex <= dragTo) {
            return homeIndex - 1;
        }
        if (dragTo < dragFrom && homeIndex >= dragTo && homeIndex < dragFrom) {
            return homeIndex + 1;
        }
        return homeIndex;
    }

    /** Urutan id akun sebagai teks "id,id,..." untuk disimpan persisten. */
    public static String encodeOrder(java.util.List<Long> ids) {
        if (ids == null || ids.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) {
            if (id == null) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(id.longValue());
        }
        return sb.toString();
    }

    /** Baca kembali urutan id; potongan rusak/duplikat diabaikan. */
    public static java.util.List<Long> decodeOrder(String raw) {
        java.util.List<Long> out = new java.util.ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String part : raw.split(",")) {
            try {
                long id = Long.parseLong(part.trim());
                if (!out.contains(id)) out.add(id);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /**
     * Terapkan urutan tersimpan ke daftar id akun saat ini: id yang ada
     * di urutan mengikuti urutan itu, id baru yang belum tercatat
     * ditambahkan di akhir, id yang sudah terhapus diabaikan.
     */
    public static java.util.List<Long> applyOrder(java.util.List<Long> currentIds,
                                                  java.util.List<Long> savedOrder) {
        java.util.List<Long> out = new java.util.ArrayList<>();
        if (currentIds == null) return out;
        if (savedOrder != null) {
            for (Long id : savedOrder) {
                if (id != null && currentIds.contains(id) && !out.contains(id)) {
                    out.add(id);
                }
            }
        }
        for (Long id : currentIds) {
            if (id != null && !out.contains(id)) out.add(id);
        }
        return out;
    }

    /**
     * Mesin status unduhan blob (v2.8): pembacaan blob dimulai SEGERA saat
     * pengguna mengklik unduh (situs sering me-revoke blob URL sesaat
     * setelah klik), sementara dialog konfirmasi tampil bersamaan.
     * Berkas hanya disimpan ke Download setelah pengguna menekan Unduh;
     * Batal membuang hasil tangkapan. Murni agar bisa dites di JVM.
     */
    public static final class BlobFlow {
        public static final int CAPTURING = 0;
        public static final int CAPTURED = 1;
        public static final int FAILED = 2;
        public static final int SAVING = 3;
        public static final int SAVED = 4;
        public static final int CANCELLED = 5;

        /** Aksi yang harus dilakukan pemanggil setelah transisi. */
        public static final int ACT_NONE = 0;
        public static final int ACT_SAVE_NOW = 1;
        public static final int ACT_WAIT = 2;
        public static final int ACT_REJECT = 3;
        public static final int ACT_DISCARD = 4;
        public static final int ACT_FAIL = 5;

        private int state = CAPTURING;
        private boolean confirmed;

        public int state() { return state; }
        public boolean isConfirmed() { return confirmed; }
        public boolean isTerminal() {
            return state == FAILED || state == SAVED || state == CANCELLED;
        }

        /** Pengguna menekan Unduh pada dialog konfirmasi. */
        public int confirm() {
            if (state == CAPTURED) { confirmed = true; state = SAVING; return ACT_SAVE_NOW; }
            if (state == CAPTURING) { confirmed = true; return ACT_WAIT; }
            return ACT_REJECT;
        }

        /** Seluruh blob selesai dibaca ke berkas sementara. */
        public int captureComplete() {
            if (state != CAPTURING) return ACT_NONE;
            if (confirmed) { state = SAVING; return ACT_SAVE_NOW; }
            state = CAPTURED;
            return ACT_NONE;
        }

        /** Pembacaan blob gagal (sudah di-revoke, terlalu besar, dll). */
        public int captureFailed() {
            if (isTerminal() || state == SAVING) return ACT_NONE;
            state = FAILED;
            return confirmed ? ACT_FAIL : ACT_NONE;
        }

        /** Pengguna menekan Batal / menutup dialog sebelum konfirmasi. */
        public int cancel() {
            if (confirmed || isTerminal()) return ACT_NONE;
            state = CANCELLED;
            return ACT_DISCARD;
        }

        public int saveComplete() {
            if (state != SAVING) return ACT_NONE;
            state = SAVED;
            return ACT_NONE;
        }

        public int saveFailed() {
            if (state != SAVING) return ACT_NONE;
            state = FAILED;
            return ACT_FAIL;
        }
    }

    // ---------- v2.9: hook penahan blob + diagnostik tahap ----------
    // v2.8 masih gagal di HP fisik: situs dapat me-revoke blob URL secara
    // sinkron tepat setelah a.click(), SEBELUM DownloadListener /
    // evaluateJavascript sempat membaca, atau blob dibuat di iframe
    // sehingga fetch dari frame utama ditolak. v2.9 memasang hook SEBELUM
    // halaman membuat blob (document-start script): hook membungkus
    // URL.createObjectURL/revokeObjectURL dan MENAHAN referensi Blob di
    // map URL->Blob, jadi revoke oleh situs tidak membunuh Blob yang
    // sedang kita pegang. Perilaku situs tidak diubah (fungsi asli tetap
    // dipanggil, URL asli tetap dikembalikan). Isi berkas TIDAK dikirim ke
    // aplikasi sebelum pengguna mengklik unduh dan aplikasi memintanya
    // dengan token acak untuk URL blob persis yang diklik.
    // Bagian di bawah ini murni (tanpa Android) dan dicerminkan persis
    // oleh skrip hook di BlobScripts.java; keduanya diuji.

    /** Maks blob yang ditahan hook per dokumen/frame. */
    public static final int MAX_HELD_BLOBS = 24;
    /** Blob tertahan kedaluwarsa setelah 30 menit (tidak ditahan selamanya). */
    public static final long HELD_BLOB_TTL_MS = 30L * 60 * 1000;
    /** Ukuran potongan baca blob ke cache privat: 256 KB. */
    public static final int BLOB_CHUNK_BYTES = 262144;
    /** Batas total ukuran berkas blob yang akan dibaca: 1 GB. */
    public static final long MAX_BLOB_READ_BYTES = 1024L * 1024 * 1024;
    /** Jendela kecocokan pemberitahuan klik hook dengan DownloadListener. */
    public static final long CLICK_NOTICE_WINDOW_MS = 15_000;

    /**
     * Antrean blob tertahan (model murni dari map di hook JS):
     * - createObjectURL menahan referensi Blob (ukuran dicatat, data
     *   tidak disalin);
     * - revokeObjectURL oleh situs TIDAK menghapus tahanannya, hanya
     *   menandai revoked — inilah inti perbaikan v2.9;
     * - eviksi: entri kedaluwarsa (TTL) dibuang lebih dulu, lalu yang
     *   paling lama sampai jumlah <= MAX_HELD_BLOBS;
     * - blob yang sama dibuat ulang dengan URL baru = entri terpisah.
     */
    public static final class HeldBlobs {
        public static final class Entry {
            public final String url;
            public final long size;
            public final long createdAtMs;
            public boolean revoked;

            Entry(String url, long size, long createdAtMs) {
                this.url = url;
                this.size = size;
                this.createdAtMs = createdAtMs;
            }
        }

        private final java.util.LinkedHashMap<String, Entry> map =
                new java.util.LinkedHashMap<>();

        /** Tahan blob baru; mengembalikan URL yang tereviksi (bila ada). */
        public java.util.List<String> hold(String url, long size, long nowMs) {
            java.util.List<String> evicted = prune(nowMs);
            if (url == null || url.isEmpty()) return evicted;
            map.remove(url); // URL sama dibuat ulang: posisi jadi paling baru
            map.put(url, new Entry(url, Math.max(0, size), nowMs));
            while (map.size() > MAX_HELD_BLOBS) {
                String oldest = map.keySet().iterator().next();
                map.remove(oldest);
                evicted.add(oldest);
            }
            return evicted;
        }

        /** Situs me-revoke: tandai saja, tahanannya tetap hidup. */
        public boolean revoke(String url) {
            Entry e = url == null ? null : map.get(url);
            if (e == null) return false;
            e.revoked = true;
            return true;
        }

        /** Ambil blob tertahan; null bila tidak ada / sudah kedaluwarsa. */
        public Entry get(String url, long nowMs) {
            prune(nowMs);
            return url == null ? null : map.get(url);
        }

        public boolean contains(String url, long nowMs) {
            return get(url, nowMs) != null;
        }

        /** Buang yang kedaluwarsa; mengembalikan URL yang dibuang. */
        public java.util.List<String> prune(long nowMs) {
            java.util.List<String> evicted = new java.util.ArrayList<>();
            java.util.Iterator<java.util.Map.Entry<String, Entry>> it =
                    map.entrySet().iterator();
            while (it.hasNext()) {
                Entry e = it.next().getValue();
                if (nowMs - e.createdAtMs > HELD_BLOB_TTL_MS) {
                    it.remove();
                    evicted.add(e.url);
                }
            }
            return evicted;
        }

        public int size() { return map.size(); }

        public long totalHeldBytes() {
            long total = 0;
            for (Entry e : map.values()) total += e.size;
            return total;
        }
    }

    // Sumber baca blob, urutan prioritas v2.9.
    public static final int SRC_NONE = 0;
    /** Blob tertahan hook di frame asal klik (termasuk iframe). */
    public static final int SRC_HELD_FRAME = 1;
    /** Blob tertahan hook di frame utama. */
    public static final int SRC_HELD_MAIN = 2;
    /** fetch(blobUrl) dari frame utama (cara v2.8). */
    public static final int SRC_FETCH = 3;
    /** XMLHttpRequest blob dari frame utama (cadangan terakhir). */
    public static final int SRC_XHR = 4;

    public static String blobSourceLabel(int source) {
        switch (source) {
            case SRC_HELD_FRAME: return "salinan tertahan di halaman (frame asal)";
            case SRC_HELD_MAIN: return "salinan tertahan di halaman";
            case SRC_FETCH: return "fetch dari halaman";
            case SRC_XHR: return "XHR dari halaman";
            default: return "belum diketahui";
        }
    }

    public static int blobSourceFromTag(String tag) {
        if ("held-frame".equals(tag)) return SRC_HELD_FRAME;
        if ("held".equals(tag)) return SRC_HELD_MAIN;
        if ("fetch".equals(tag)) return SRC_FETCH;
        if ("xhr".equals(tag)) return SRC_XHR;
        return SRC_NONE;
    }

    // Keadaan tiap jalur baca (frame asal via pesan, frame utama via bridge).
    public static final int PATH_NOT_STARTED = 0;
    public static final int PATH_RUNNING = 1;
    public static final int PATH_LOCKED = 2;   // meta diterima, jalur ini yang membaca
    public static final int PATH_FAILED = 3;

    /**
     * Jalur mana yang dimulai duluan saat DownloadListener berbunyi:
     * bila hook sudah memberi tahu frame asal kliknya, baca dari frame itu
     * (satu-satunya yang pasti memegang blob iframe); bila tidak, baca
     * dari frame utama segera (hook tertahan -> fetch -> XHR di dalam
     * skrip) sambil menunggu pemberitahuan klik yang mungkin terlambat.
     */
    public static int firstBlobPath(boolean hasClickFrame) {
        return hasClickFrame ? SRC_HELD_FRAME : SRC_HELD_MAIN;
    }

    /**
     * Meta pertama yang masuk mengunci jalur baca; meta/potongan dari
     * jalur lain setelah itu ditolak agar isi berkas tidak tercampur.
     */
    public static boolean acceptBlobMeta(int lockedPath, int incomingPath) {
        return lockedPath == SRC_NONE || lockedPath == incomingPath;
    }

    /**
     * Tangkapan baru dinyatakan gagal bila SEMUA jalur yang mungkin sudah
     * gagal: jalur frame dan jalur frame-utama. Jalur yang belum dimulai
     * masih bisa dimulai (pemberitahuan klik terlambat / cadangan setelah
     * jalur pertama gagal), jadi belum boleh menyerah.
     */
    public static boolean shouldFailCapture(int framePathState,
                                            int mainPathState) {
        return framePathState == PATH_FAILED
                && mainPathState == PATH_FAILED;
    }

    /** Setelah satu jalur gagal, jalur cadangan yang belum jalan dimulai. */
    public static boolean shouldStartFallback(int failedPathState,
                                              int otherPathState) {
        return failedPathState == PATH_FAILED
                && otherPathState == PATH_NOT_STARTED;
    }

    // Tahap kegagalan untuk diagnostik yang bisa di-screenshot pengguna.
    public static final int STAGE_CAPTURE = 1; // menangkap berkas dari halaman
    public static final int STAGE_SAVE = 2;    // menyimpan ke Download/Multi Muse

    public static String stageLabel(int stage) {
        return stage == STAGE_SAVE
                ? "menyimpan ke folder " + "Download/Multi Muse"
                : "menangkap berkas dari halaman";
    }

    // Kode error singkat (tanpa token/cookie/isi berkas).
    public static final String ERR_NO_HELD_BLOB = "NO_HELD_BLOB";
    public static final String ERR_BLOB_GONE = "BLOB_GONE";
    public static final String ERR_TOO_LARGE = "TOO_LARGE";
    public static final String ERR_CHUNK_WRITE = "CHUNK_WRITE";
    public static final String ERR_WATCHDOG = "WATCHDOG_TIMEOUT";
    public static final String ERR_PAGE_CLOSED = "PAGE_CLOSED";
    public static final String ERR_SAVE = "SAVE_FAILED";
    public static final String ERR_CACHE = "CACHE_FAILED";
    public static final String ERR_UNKNOWN = "UNKNOWN";

    public static int stageForErrorCode(String code) {
        if (ERR_SAVE.equals(code)) return STAGE_SAVE;
        return STAGE_CAPTURE;
    }

    /** Penjelasan singkat per kode, Bahasa Indonesia polos. */
    public static String errorCodeExplanation(String code) {
        if (code == null) code = ERR_UNKNOWN;
        switch (code) {
            case ERR_NO_HELD_BLOB:
                return "salinan berkas tidak tertahan di halaman (hook belum "
                        + "terpasang saat berkas dibuat, berkas dibuat di "
                        + "frame origin lain, atau tahanannya sudah "
                        + "kedaluwarsa/tereviksi).";
            case ERR_BLOB_GONE:
                return "berkas dari halaman sudah dilepas (di-revoke) "
                        + "sebelum sempat dibaca.";
            case ERR_TOO_LARGE:
                return "berkas melebihi batas baca "
                        + formatSize(MAX_BLOB_READ_BYTES) + ".";
            case ERR_CHUNK_WRITE:
                return "gagal menulis potongan berkas ke cache privat "
                        + "aplikasi (penyimpanan mungkin penuh).";
            case ERR_WATCHDOG:
                return "halaman berhenti mengirim berkas.";
            case ERR_PAGE_CLOSED:
                return "layar akun ditutup sebelum berkas selesai dibaca.";
            case ERR_SAVE:
                return "berkas sudah tertangkap, tetapi gagal ditulis ke "
                        + "folder tujuan (izin/penyimpanan).";
            case ERR_CACHE:
                return "cache privat aplikasi tidak dapat disiapkan.";
            default:
                return "penyebab tidak dikenal.";
        }
    }

    /**
     * Pesan gagal akhir: menyebut tahap + kode singkat yang bisa
     * di-screenshot, tanpa token/cookie/isi berkas. secondaryCode boleh
     * null/kosong/sama dengan primaryCode.
     */
    public static String formatBlobError(String primaryCode,
                                         String secondaryCode) {
        String primary = primaryCode == null || primaryCode.isEmpty()
                ? ERR_UNKNOWN : primaryCode;
        StringBuilder sb = new StringBuilder();
        sb.append("Gagal pada tahap ")
                .append(stageLabel(stageForErrorCode(primary)))
                .append(" [kode: ").append(primary);
        if (secondaryCode != null && !secondaryCode.isEmpty()
                && !secondaryCode.equals(primary)) {
            sb.append(" + ").append(secondaryCode);
        }
        sb.append("]: ").append(errorCodeExplanation(primary));
        if (stageForErrorCode(primary) == STAGE_CAPTURE) {
            sb.append(" Ketuk tombol unduh berkas itu lagi di halaman "
                    + "untuk membuat salinan baru.");
        } else {
            sb.append(" Coba unduh lagi; bila tetap gagal, periksa ruang "
                    + "penyimpanan HP.");
        }
        return sb.toString();
    }

    /**
     * Origin yang boleh menerima hook + kanal pesan blob: muse.ai dan
     * subdomain-nya saja. Origin lain (penyedia login, situs lain) tidak
     * dipasangi hook dan tidak bisa memakai kanal pesan; unduhan blob dari
     * sana tetap dicoba lewat fetch/XHR frame utama seperti v2.8.
     */
    public static java.util.List<String> museOriginRules() {
        return java.util.Arrays.asList(
                "https://muse.ai", "https://*.muse.ai");
    }

    public static boolean isMuseHost(String host) {
        if (host == null) return false;
        String h = host.trim().toLowerCase();
        return h.equals("muse.ai") || h.endsWith(".muse.ai");
    }

    /** URL https di muse.ai / subdomain-nya? (untuk suntikan cadangan) */
    public static boolean isMuseOriginUrl(String url) {
        if (url == null) return false;
        String lower = url.trim().toLowerCase();
        if (!lower.startsWith("https://")) return false;
        return isMuseHost(hostOf(url));
    }

    /**
     * Pemberitahuan klik dari hook cocok dengan unduhan yang baru berbunyi
     * bila URL blob-nya persis sama dan umurnya masih dalam jendela.
     */
    public static boolean clickNoticeMatches(String noticeUrl, long noticeAtMs,
                                             String downloadUrl, long nowMs) {
        if (noticeUrl == null || downloadUrl == null) return false;
        if (!noticeUrl.equals(downloadUrl)) return false;
        long age = nowMs - noticeAtMs;
        return age >= -5_000 && age <= CLICK_NOTICE_WINDOW_MS;
    }

    /**
     * Nama berkas blob: atribut download dari klik anchor (nama asli dari
     * situs, mis. "Laporan.xlsx") menang atas Content-Disposition, lalu
     * nama generik. Sanitasi tetap berlaku; ekstensi dilengkapi dari mime
     * bila nama asli tidak punya ekstensi.
     */
    public static String resolveBlobFileName(String clickDownloadName,
                                             String disposition,
                                             String mime,
                                             String fallbackBase) {
        String name = sanitizeFileName(clickDownloadName);
        if (name.isEmpty()) {
            return resolveDownloadFileName("blob:internal", disposition,
                    mime, fallbackBase);
        }
        String ext = extensionForMime(mime);
        if (extensionOf(name).isEmpty() && !ext.isEmpty()) {
            name = name + "." + ext;
        }
        return name;
    }

    // ---------- v3.0: persentase pemakaian mingguan per slot ----------
    //
    // Kartu akun hanya menampilkan persentase (mis. "34%") + bar tipis.
    // Angkanya berasal dari dua sumber jujur saja:
    //  1. terdeteksi: teks usage yang SEDANG TAMPIL di halaman yang
    //     pengguna buka sendiri (Settings > General > Usage atau
    //     peringatan limit), dibaca parser konservatif di bawah;
    //  2. manual: pengguna mengedit sendiri di panel detail.
    // Aplikasi TIDAK meminta data usage diam-diam ke server Muse,
    // tidak memakai API/protokol privat, dan tidak membuka sesi akun
    // di latar belakang. Nilai -1 = belum ada data (tampil "—%").

    public static final int USAGE_UNKNOWN = -1;
    public static final String USAGE_SOURCE_DETECTED = "detected";
    public static final String USAGE_SOURCE_MANUAL = "manual";

    /** Jepit persentase tersimpan: -1 (belum ada) atau 0..100. */
    public static int sanitizeUsagePercent(int percent) {
        if (percent < 0) return USAGE_UNKNOWN;
        return Math.min(100, percent);
    }

    /** Label kartu: "34%" atau "—%" bila belum ada data. */
    public static String formatUsagePercent(int percent) {
        int p = sanitizeUsagePercent(percent);
        return p == USAGE_UNKNOWN ? "\u2014%" : p + "%";
    }

    /**
     * Tingkat warna bar: 0 belum ada data, 1 rendah (<60, hijau),
     * 2 menengah (60..84, kuning), 3 tinggi (>=85, merah).
     */
    public static int usageLevel(int percent) {
        int p = sanitizeUsagePercent(percent);
        if (p == USAGE_UNKNOWN) return 0;
        if (p < 60) return 1;
        if (p < 85) return 2;
        return 3;
    }

    /**
     * Urutan Monitor: pemakaian terendah dulu, yang belum ada data
     * paling akhir. Mengembalikan negatif bila a sebelum b.
     */
    public static int compareUsageForMonitor(int percentA, int percentB) {
        int a = sanitizeUsagePercent(percentA);
        int b = sanitizeUsagePercent(percentB);
        if (a == USAGE_UNKNOWN && b == USAGE_UNKNOWN) return 0;
        if (a == USAGE_UNKNOWN) return 1;
        if (b == USAGE_UNKNOWN) return -1;
        return Integer.compare(a, b);
    }

    /** Label sumber untuk panel detail/Monitor. */
    public static String usageSourceLabel(String source) {
        if (USAGE_SOURCE_DETECTED.equals(source)) return "terdeteksi";
        if (USAGE_SOURCE_MANUAL.equals(source)) return "manual";
        return "";
    }

    /**
     * Parse isian manual pengguna: kosong = kosongkan data (-1),
     * "34" / "34%" / "34,5" = 0..100 (dibulatkan), selain itu -2
     * (tidak valid, jangan simpan).
     */
    public static int parseManualUsageInput(String raw) {
        if (raw == null) return -2;
        String s = raw.trim();
        if (s.isEmpty()) return USAGE_UNKNOWN;
        if (s.endsWith("%")) s = s.substring(0, s.length() - 1).trim();
        if (s.isEmpty()) return -2;
        try {
            double v = Double.parseDouble(s.replace(',', '.'));
            if (v < 0 || v > 100 || Double.isNaN(v)) return -2;
            return (int) Math.round(v);
        } catch (NumberFormatException e) {
            return -2;
        }
    }

    private static final String[] USAGE_KEYWORDS = {
            "weekly limit", "batas mingguan",
            "weekly usage", "penggunaan mingguan",
            "jatah mingguan", "limit mingguan"
    };

    private static final java.util.regex.Pattern USAGE_PERCENT_USED =
            java.util.regex.Pattern.compile(
                    "(\\d{1,3}(?:[.,]\\d+)?)\\s*%\\s*"
                            + "(used|terpakai|digunakan|of your|dari jatah|dari batas)");
    private static final java.util.regex.Pattern USAGE_PERCENT_ANY =
            java.util.regex.Pattern.compile("(\\d{1,3}(?:[.,]\\d+)?)\\s*%");

    /**
     * Baca persentase pemakaian jatah mingguan dari teks yang sedang
     * tampil di halaman (potongan di sekitar kata kunci usage yang
     * dikirim skrip pemindai, atau teks halaman apa adanya).
     *
     * Konservatif: hanya menerima persen yang jelas berkonteks
     * weekly limit / batas mingguan DAN didukung penanda halaman
     * usage (resets/reset, usage, settings, free plan, power,
     * maximum) di dekatnya, atau pola "% used" yang sangat dekat
     * dengan kata kuncinya. Persen "additional tokens" tidak pernah
     * diambil: kandidat yang muncul setelah frasa itu (tanpa kata
     * kunci mingguan lagi di antaranya) dilewati. Persen acak di isi
     * chat (diskon, baterai, progres) tanpa konteks itu ditolak.
     * Ragu = -1, jangan simpan.
     */
    public static int parseWeeklyUsagePercent(String visibleText) {
        if (visibleText == null) return USAGE_UNKNOWN;
        String text = visibleText.replaceAll("\\s+", " ").trim();
        if (text.isEmpty() || text.length() > 20_000) return USAGE_UNKNOWN;
        String lower = text.toLowerCase(java.util.Locale.ROOT);

        int best = USAGE_UNKNOWN;
        int bestDistance = Integer.MAX_VALUE;
        for (String keyword : USAGE_KEYWORDS) {
            int from = 0;
            while (true) {
                int idx = lower.indexOf(keyword, from);
                if (idx < 0) break;
                from = idx + keyword.length();
                int segStart = Math.max(0, idx - 160);
                int segEnd = Math.min(lower.length(), idx + 360);
                String segment = lower.substring(segStart, segEnd);
                int keywordAt = idx - segStart;
                boolean hasUsageMarker = segment.contains("reset")
                        || segment.contains("usage")
                        || segment.contains("settings")
                        || segment.contains("pengaturan")
                        || segment.contains("free plan")
                        || segment.contains("power")
                        || segment.contains("maximum")
                        || segment.contains("diatur ulang");
                // Peringatan limit tercapai tanpa angka persen.
                if (hasUsageMarker
                        && (segment.contains("limit reached")
                                || segment.contains("reached your weekly")
                                || segment.contains("mencapai batas mingguan")
                                || segment.contains("batas mingguan tercapai"))) {
                    return 100;
                }
                int candidate = usageCandidateIn(segment, keywordAt,
                        hasUsageMarker);
                if (candidate != USAGE_UNKNOWN) {
                    int distance = Math.abs(candidateDistance(segment,
                            keywordAt));
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    /** Jarak kandidat persen terpilih dari kata kunci (untuk memilih). */
    private static int candidateDistance(String segment, int keywordAt) {
        java.util.regex.Matcher m = USAGE_PERCENT_USED.matcher(segment);
        int best = Integer.MAX_VALUE;
        while (m.find()) {
            if (isAdditionalTokensPercent(segment, m.start())) continue;
            int d = m.start() - keywordAt;
            if (Math.abs(d) < Math.abs(best)) best = d;
        }
        return best == Integer.MAX_VALUE ? 9999 : best;
    }

    /**
     * Kandidat persen mingguan di satu segmen sekitar kata kunci,
     * atau -1. Kandidat "% used/terpakai" dipilih yang terdekat kata
     * kunci; persen polos hanya diterima bila ada penanda usage dan
     * posisinya sesudah kata kunci dalam jarak wajar.
     */
    private static int usageCandidateIn(String segment, int keywordAt,
                                        boolean hasUsageMarker) {
        int best = USAGE_UNKNOWN;
        int bestDistance = Integer.MAX_VALUE;
        java.util.regex.Matcher used = USAGE_PERCENT_USED.matcher(segment);
        while (used.find()) {
            if (isAdditionalTokensPercent(segment, used.start())) continue;
            int distance = used.start() - keywordAt;
            // "% used" harus dekat kata kunci, atau segmennya memang
            // halaman usage (ada penanda resets/settings/dll).
            if (!hasUsageMarker && Math.abs(distance) > 60) continue;
            if (distance < -160 || distance > 320) continue;
            int value = usageValue(used.group(1));
            if (value == USAGE_UNKNOWN) continue;
            if (Math.abs(distance) < bestDistance) {
                bestDistance = Math.abs(distance);
                best = value;
            }
        }
        if (best != USAGE_UNKNOWN) return best;
        if (!hasUsageMarker) return USAGE_UNKNOWN;
        java.util.regex.Matcher any = USAGE_PERCENT_ANY.matcher(segment);
        while (any.find()) {
            if (isAdditionalTokensPercent(segment, any.start())) continue;
            int distance = any.start() - keywordAt;
            if (distance < 0 || distance > 160) continue;
            int value = usageValue(any.group(1));
            if (value == USAGE_UNKNOWN) continue;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = value;
            }
        }
        return best;
    }

    /**
     * Persen ini milik bar "additional tokens"? Ya bila frasa itu
     * muncul sebelum persennya dan tidak ada kata kunci mingguan
     * lagi di antara frasa itu dan persennya.
     */
    private static boolean isAdditionalTokensPercent(String segment,
                                                     int percentAt) {
        int addAt = segment.lastIndexOf("additional tokens", percentAt);
        if (addAt < 0) addAt = segment.lastIndexOf("token tambahan", percentAt);
        if (addAt < 0) return false;
        String between = segment.substring(addAt, percentAt);
        for (String keyword : USAGE_KEYWORDS) {
            if (between.contains(keyword)) return false;
        }
        return true;
    }

    /** "34" / "34,5" -> 34/35; di luar 0..100 ditolak (-1). */
    private static int usageValue(String number) {
        try {
            double v = Double.parseDouble(number.replace(',', '.'));
            if (v < 0 || v > 100 || Double.isNaN(v)) return USAGE_UNKNOWN;
            return (int) Math.round(v);
        } catch (NumberFormatException e) {
            return USAGE_UNKNOWN;
        }
    }
}
