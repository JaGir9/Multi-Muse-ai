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
}
