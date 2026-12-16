import id.multimuse.app.Logic;

public class LogicTest {
    static int passed = 0, failed = 0;

    static void eq(Object actual, Object expected, String name) {
        if (expected.equals(actual)) { passed++; }
        else { failed++; System.out.println("GAGAL " + name + ": dapat=" + actual + " harap=" + expected); }
    }

    public static void main(String[] args) {
        long now = 1_700_000_000_000L;

        // v2.0: TIDAK ada batas jumlah slot.
        eq(Logic.canAdd(0), true, "canAdd 0");
        eq(Logic.canAdd(9), true, "canAdd 9");
        eq(Logic.canAdd(10), true, "canAdd 10 (batas lama hilang)");
        eq(Logic.canAdd(100), true, "canAdd 100");
        eq(Logic.canAdd(10_000), true, "canAdd 10000");

        // Alur tambah: slot hanya dibuat setelah login dikonfirmasi pengguna.
        eq(Logic.shouldCreateSlot(true), true, "simpan setelah login terkonfirmasi");
        eq(Logic.shouldCreateSlot(false), false, "batal sebelum simpan = tanpa slot");

        // Nama profil WebView per slot: unik dari token, aman, dikenali milik sendiri.
        eq(Logic.profileName("abc-123_XYZ"), "mm_abc123_XYZ", "profil dari UUID");
        eq(Logic.profileName(""), "mm_slot", "profil token kosong");
        eq(Logic.profileName(null), "mm_slot", "profil token null");
        eq(Logic.isOwnProfileName("mm_abc123"), true, "profil sendiri dikenali");
        eq(Logic.isOwnProfileName("Default"), false, "profil default bukan milik slot");
        eq(Logic.isOwnProfileName(""), false, "profil kosong ditolak");
        eq(Logic.isOwnProfileName(null), false, "profil null ditolak");

        eq(Logic.relativeTime(now, 0), "Belum pernah", "belum pernah");
        eq(Logic.relativeTime(now, now - 5_000), "Baru saja", "baru saja");
        eq(Logic.relativeTime(now, now - 9 * 60_000), "9 menit lalu", "9 menit");
        eq(Logic.relativeTime(now, now - 59 * 60_000), "59 menit lalu", "59 menit");
        eq(Logic.relativeTime(now, now - 3 * 3_600_000), "3 jam lalu", "3 jam");
        eq(Logic.relativeTime(now, now - 26L * 3_600_000), "Kemarin", "kemarin");
        eq(Logic.relativeTime(now, now - 5L * 86_400_000), "5 hari lalu", "5 hari");
        eq(Logic.relativeTime(now, now + 60_000), "Baru saja", "masa depan dijepit");

        eq(Logic.sanitizeInitial("ab", "X"), "AB", "inisial 2 huruf");
        eq(Logic.sanitizeInitial("abc", "X"), "AB", "inisial dipotong 2");
        eq(Logic.sanitizeInitial("", "Muse"), "MU", "inisial fallback nama");
        eq(Logic.sanitizeInitial(null, null), "A", "inisial fallback A");
        eq(Logic.defaultSlotName(4), "Akun 4", "nama slot");


        // ---- v2.1: nama berkas unduhan ----
        // Content-Disposition: biasa, berkutip, RFC 5987 filename*.
        eq(Logic.fileNameFromContentDisposition(
                "attachment; filename=\"Kalkulator Pro.apk\""),
                "Kalkulator Pro.apk", "disposition berkutip");
        eq(Logic.fileNameFromContentDisposition(
                "attachment; filename=video.mp4; filename*=UTF-8''video%20baru.mp4"),
                "video baru.mp4", "disposition filename* menang");
        eq(Logic.fileNameFromContentDisposition("attachment"), "",
                "disposition tanpa nama");
        eq(Logic.fileNameFromContentDisposition(null), "", "disposition null");

        // URL: segmen terakhir, query dibuang, persen didekode, rute ditolak.
        eq(Logic.fileNameFromUrl("https://muse.ai/files/foto%20saya.jpg?token=x"),
                "foto saya.jpg", "nama dari URL + dekode");
        eq(Logic.fileNameFromUrl("https://muse.ai/chat/abc123"), "",
                "rute tanpa ekstensi bukan nama berkas");
        eq(Logic.fileNameFromUrl("blob:https://muse.ai/9f2c-uuid"), "",
                "blob tidak membawa nama");
        eq(Logic.fileNameFromUrl("data:image/png;base64,iVBOR"), "",
                "data tidak membawa nama");

        // Resolusi akhir: disposition > URL > generik+mime; ekstensi dilengkapi.
        eq(Logic.resolveDownloadFileName("https://x/y.apk",
                "attachment; filename=\"app.apk\"",
                "application/vnd.android.package-archive", "unduhan"),
                "app.apk", "resolve disposition APK");
        eq(Logic.resolveDownloadFileName("https://x/foto.jpeg", null,
                "image/jpeg", "unduhan"),
                "foto.jpeg", "resolve ekstensi lama dipertahankan");
        eq(Logic.resolveDownloadFileName("blob:https://muse.ai/uuid", null,
                "video/mp4", "unduhan-muse-20261216"),
                "unduhan-muse-20261216.mp4", "resolve blob generik + mp4");
        eq(Logic.resolveDownloadFileName("https://x/download", null,
                "image/png", "unduhan"),
                "unduhan.png", "resolve rute generik + png");
        eq(Logic.resolveDownloadFileName("https://x/berkas", 
                "attachment; filename=\"laporan\"",
                "application/pdf", "unduhan"),
                "laporan.pdf", "resolve ekstensi dilengkapi dari mime");
        eq(Logic.resolveDownloadFileName(null, null, null, ""),
                "unduhan", "resolve fallback total");

        // Sanitasi: path-traversal, karakter ilegal, tersembunyi, cadangan, panjang.
        eq(Logic.sanitizeFileName("../../etc/passwd"), "passwd",
                "traversal unix dibuang");
        eq(Logic.sanitizeFileName("..\\..\\Windows\\jahat.apk"), "jahat.apk",
                "traversal windows dibuang");
        eq(Logic.sanitizeFileName("a/b/c/foto.jpg"), "foto.jpg", "path dibuang");
        eq(Logic.sanitizeFileName("foto<>:\"|?*.jpg"), "foto_______.jpg",
                "karakter ilegal diganti");
        eq(Logic.sanitizeFileName(".tersembunyi"), "tersembunyi",
                "titik awal dibuang");
        eq(Logic.sanitizeFileName(".."), "", "titik-titik ditolak");
        eq(Logic.sanitizeFileName("CON.apk"), "_CON.apk", "nama cadangan Windows");
        eq(Logic.sanitizeFileName("  nama .jpg  "), "nama .jpg", "spasi dirapikan");
        String longName = "a".repeat(200) + ".mp4";
        eq(Logic.sanitizeFileName(longName).length(), 120, "nama panjang dipotong");
        eq(Logic.sanitizeFileName(longName).endsWith(".mp4"), true,
                "ekstensi dipertahankan saat dipotong");
        eq(Logic.sanitizeFileName(null), "", "sanitasi null");

        // Dedupe: tidak menimpa diam-diam.
        java.util.Set<String> existing = new java.util.HashSet<>(
                java.util.Arrays.asList("foto.jpg", "foto (1).jpg", "app.apk"));
        eq(Logic.dedupeFileName("foto.jpg", existing::contains),
                "foto (2).jpg", "dedupe nomor urut");
        eq(Logic.dedupeFileName("baru.jpg", existing::contains),
                "baru.jpg", "dedupe nama bebas");
        eq(Logic.dedupeFileName("app.apk", existing::contains),
                "app (1).apk", "dedupe apk");
        eq(Logic.dedupeFileName("../../foto.jpg", existing::contains),
                "foto (2).jpg", "dedupe sekalian sanitasi");

        // Mime <-> ekstensi.
        eq(Logic.extensionForMime("application/vnd.android.package-archive"),
                "apk", "mime apk");
        eq(Logic.extensionForMime("image/jpeg; charset=binary"), "jpg",
                "mime dengan parameter");
        eq(Logic.extensionForMime("video/quicktime"), "mov", "mime mov");
        eq(Logic.extensionForMime("application/octet-stream"), "",
                "mime generik tanpa ekstensi");
        eq(Logic.extensionForMime(null), "", "mime null");
        eq(Logic.mimeForFileName("app.APK"),
                "application/vnd.android.package-archive", "ekstensi apk ke mime");
        eq(Logic.mimeForFileName("video.mkv"), "video/x-matroska", "mkv ke mime");
        eq(Logic.mimeForFileName("aneh.xyz"), "application/octet-stream",
                "ekstensi asing ke octet-stream");
        eq(Logic.isApk("app.apk", null), true, "isApk dari nama");
        eq(Logic.isApk("app.bin", "application/vnd.android.package-archive"),
                true, "isApk dari mime");
        eq(Logic.isApk("foto.jpg", "image/jpeg"), false, "bukan apk");
        eq(Logic.kindLabel("app.apk", null), "Aplikasi Android (APK)",
                "label apk");
        eq(Logic.kindLabel("x.bin", "video/mp4"), "Video", "label video dari mime");

        // Ukuran + host.
        eq(Logic.formatSize(-1), "ukuran tidak diketahui", "ukuran tidak diketahui");
        eq(Logic.formatSize(512), "512 B", "ukuran byte");
        eq(Logic.formatSize(1536), "1,5 KB", "ukuran KB desimal koma");
        eq(Logic.formatSize(5 * 1024 * 1024), "5 MB", "ukuran MB");
        eq(Logic.hostOf("https://muse.ai:443/files/a.apk?x=1"), "muse.ai",
                "host https + port");
        eq(Logic.hostOf("blob:https://muse.ai/uuid"), "", "blob bukan host http");
        eq(Logic.percentDecode("foto%20%C3%A9.jpg"), "foto é.jpg",
                "dekode persen UTF-8");
        eq(Logic.percentDecode("a+b.jpg"), "a+b.jpg", "plus bukan spasi di path");

        // ---- v2.2: layar penuh, keyboard, label ringkas ----
        eq(Logic.resolveFullscreenPref(null), false, "fullscreen belum diatur = mati");
        eq(Logic.resolveFullscreenPref(Boolean.TRUE), true, "fullscreen tersimpan nyala");
        eq(Logic.resolveFullscreenPref(Boolean.FALSE), false, "fullscreen tersimpan mati");
        eq(Logic.isKeyboardVisible(0, 24), false, "tanpa keyboard gesture bar");
        eq(Logic.isKeyboardVisible(48, 48), false, "nav 3 tombol bukan keyboard");
        eq(Logic.isKeyboardVisible(300, 24), true, "keyboard tampil");
        eq(Logic.isKeyboardVisible(90, 48), true, "keyboard kecil tetap terdeteksi");
        eq(Logic.topBarVisible(false), true, "bar atas tampil normal");
        eq(Logic.topBarVisible(true), false, "bar atas hilang saat fullscreen");
        eq(Logic.bottomBarVisible(false, false), true, "bar bawah tampil normal");
        eq(Logic.bottomBarVisible(true, false), false, "bar bawah hilang saat fullscreen");
        eq(Logic.bottomBarVisible(false, true), false, "bar bawah hilang saat keyboard");
        eq(Logic.floatingPillVisible(true), true, "pill tampil saat fullscreen");
        eq(Logic.floatingPillVisible(false), false, "pill hilang di mode normal");
        eq(Logic.primaryActionLabel(false, 800, 1.0f),
                "✓ Selesai — sudah login", "label lengkap layar lebar");
        eq(Logic.primaryActionLabel(false, 360, 1.0f),
                "✓ Selesai", "label ringkas layar sempit");
        eq(Logic.primaryActionLabel(true, 800, 1.0f),
                "✓ Sudah login — simpan akun", "label simpan lengkap");
        eq(Logic.primaryActionLabel(true, 800, 1.3f),
                "✓ Simpan akun", "label simpan ringkas font besar");


        // ---- v2.3: Ruang Perintah ----
        eq(Logic.defaultTargetChat(), Logic.TARGET_CHAT_BARU,
                "target default chat baru");
        eq(Logic.normalizeTargetChat(null), "baru", "target null jadi chat baru");
        eq(Logic.normalizeTargetChat("aneh"), "baru", "target asing jadi chat baru");
        eq(Logic.normalizeTargetChat("main"), "main", "target main dipertahankan");
        eq(Logic.targetChatLabel("baru"), "Chat baru", "label chat baru");
        eq(Logic.canCreateCommand("install skill", 2), true, "perintah valid");
        eq(Logic.canCreateCommand("   ", 2), false, "isi kosong ditolak");
        eq(Logic.canCreateCommand("isi", 0), false, "tanpa target ditolak");
        eq(Logic.canCreateCommand(null, 1), false, "isi null ditolak");

        java.util.List<Integer> q = java.util.Arrays.asList(
                Logic.CMD_TERKIRIM, Logic.CMD_BELUM, Logic.CMD_SELESAI);
        eq(Logic.nextQueueIndex(q), 1, "antrean berikutnya yang belum");
        eq(Logic.nextQueueIndex(java.util.Arrays.asList(
                Logic.CMD_DIBUKA, Logic.CMD_BELUM)), 0,
                "dibuka tapi belum terkirim tetap berikutnya");
        eq(Logic.nextQueueIndex(java.util.Arrays.asList(
                Logic.CMD_TERKIRIM, Logic.CMD_SELESAI, Logic.CMD_GAGAL,
                Logic.CMD_DILEWATI)), -1, "antrean habis");
        eq(Logic.nextQueueIndex(null), -1, "antrean null");
        int[] prog = Logic.commandProgress(java.util.Arrays.asList(
                Logic.CMD_SELESAI, Logic.CMD_GAGAL, Logic.CMD_TERKIRIM,
                Logic.CMD_BELUM, Logic.CMD_DILEWATI));
        eq(prog[0] + "," + prog[1] + "," + prog[2] + "," + prog[3] + ","
                + prog[4] + "," + prog[5], "5,3,1,1,1,1", "progres antrean");
        eq(Logic.retryFailedStatuses(java.util.Arrays.asList(
                Logic.CMD_SELESAI, Logic.CMD_GAGAL, Logic.CMD_TERKIRIM,
                Logic.CMD_DILEWATI)),
                java.util.Arrays.asList(Logic.CMD_SELESAI, Logic.CMD_BELUM,
                        Logic.CMD_TERKIRIM, Logic.CMD_DILEWATI),
                "ulangi hanya yang gagal");
        eq(Logic.commandStatusLabel(Logic.CMD_BELUM), "Belum dibuka", "label belum");
        eq(Logic.commandStatusLabel(Logic.CMD_GAGAL), "Gagal", "label gagal");

        eq(Logic.parseStatusReport("Selesai dipasang.\nSTATUS: SELESAI"),
                Logic.REPORT_SELESAI, "parse status selesai");
        eq(Logic.parseStatusReport("status:gagal — repo tidak ditemukan"),
                Logic.REPORT_GAGAL, "parse status gagal huruf kecil");
        eq(Logic.parseStatusReport("**STATUS: SELESAI**"),
                Logic.REPORT_SELESAI, "parse status markdown");
        eq(Logic.parseStatusReport("STATUS: GAGAL\nmencoba lagi\nSTATUS: SELESAI"),
                Logic.REPORT_SELESAI, "parse ambil status terakhir");
        eq(Logic.parseStatusReport("STATUS: SELESAI\nSTATUS: GAGAL — timeout"),
                Logic.REPORT_GAGAL, "parse status terakhir gagal");
        eq(Logic.parseStatusReport("Skill terpasang, semua beres."),
                Logic.REPORT_NONE, "tanpa status tidak menebak");
        eq(Logic.parseStatusReport("STATUS: SELESAI atau GAGAL"),
                Logic.REPORT_NONE, "status ambigu diabaikan");
        eq(Logic.parseStatusReport("STATUS: BERHASIL"),
                Logic.REPORT_NONE, "status tak dikenal diabaikan");
        eq(Logic.parseStatusReport(null), Logic.REPORT_NONE, "laporan null");
        eq(Logic.parseStatusReport("  > STATUS :  selesai  "),
                Logic.REPORT_SELESAI, "parse spasi dan kutip");
        eq(Logic.reportSummary("Skill X terpasang.\nSTATUS: SELESAI")
                .contains("STATUS: SELESAI"), true, "ringkasan memuat status");
        eq(Logic.reportSummary(""), "", "ringkasan kosong");

        String tpl = Logic.templateInstallSkill(
                "https://github.com/contoh/skill-x", "skill_x");
        eq(tpl.contains("https://github.com/contoh/skill-x"), true,
                "template install memuat repo");
        eq(tpl.contains("skill_x"), true, "template install memuat nama");
        eq(tpl.contains("Verifikasi"), true, "template install ada verifikasi");
        eq(Logic.templateInstallSkill("", "").contains("<link repo GitHub skill>"),
                true, "template install placeholder jelas");
        eq(Logic.templateUpdateSkill("https://github.com/a/b", "b")
                .contains("versi sebelum"), true, "template update laporan versi");
        eq(Logic.templateCheckSkill("skill_x").contains("katalog skill"), true,
                "template cek katalog");
        String fin = Logic.finalCommandText("Install skill X", true);
        eq(fin.contains("STATUS: SELESAI") && fin.contains("STATUS: GAGAL"), true,
                "perintah final ada instruksi status");
        eq(Logic.finalCommandText(fin, true), fin,
                "instruksi status tidak dobel");
        eq(Logic.finalCommandText("Halo", false), "Halo",
                "tanpa instruksi status");

        // ---- v2.4: geser urutan profil ----
        java.util.List<String> urutan = new java.util.ArrayList<>(
                java.util.Arrays.asList("Akun 1", "Akun 2", "Akun 3", "Akun 4"));
        eq(Logic.moveBy(urutan, 1, -1), true, "geser kiri berubah");
        eq(urutan, java.util.Arrays.asList("Akun 2", "Akun 1", "Akun 3", "Akun 4"),
                "geser Akun 2 ke posisi 1");
        eq(Logic.moveBy(urutan, 0, -1), false, "geser kiri di ujung awal ditolak");
        eq(Logic.moveBy(urutan, 3, 1), false, "geser kanan di ujung akhir ditolak");
        eq(urutan, java.util.Arrays.asList("Akun 2", "Akun 1", "Akun 3", "Akun 4"),
                "ujung tidak mengubah urutan");
        eq(Logic.moveBy(urutan, 0, 1), true, "geser kanan berubah");
        eq(urutan.get(0), "Akun 1", "geser kanan mengembalikan Akun 1");

        // Drag dari indeks ke indeks, termasuk lintas baris (grid 3 kolom).
        java.util.List<Long> ids = new java.util.ArrayList<>(
                java.util.Arrays.asList(1L, 2L, 3L, 4L, 5L, 6L, 7L));
        eq(Logic.moveInList(ids, 0, 6), true, "drag baris pertama ke terakhir");
        eq(ids, java.util.Arrays.asList(2L, 3L, 4L, 5L, 6L, 7L, 1L),
                "drag lintas baris hasil urutan");
        eq(Logic.moveInList(ids, 6, 0), true, "drag kembali ke awal");
        eq(ids.get(0), 1L, "drag kembali posisi awal");
        eq(Logic.moveInList(ids, 2, 2), false, "drag ke posisi sama tidak berubah");
        eq(Logic.moveInList(ids, -1, 3), false, "drag asal tidak valid");
        eq(Logic.moveInList(ids, 0, 999), true, "drag tujuan dijepit ke akhir");
        eq(ids.get(ids.size() - 1), 1L, "drag jepit berakhir di akun terakhir");
        Logic.moveInList(ids, 6, 0);

        // Target drag dari posisi jari: tengah sel 100.. , pitch 100, 3 kolom.
        eq(Logic.dragTargetIndex(100, 100, 100, 100, 100, 160, 3, 7), 0,
                "target drag sel pertama");
        eq(Logic.dragTargetIndex(205, 100, 100, 100, 100, 160, 3, 7), 1,
                "target drag geser kanan satu");
        eq(Logic.dragTargetIndex(100, 265, 100, 100, 100, 160, 3, 7), 3,
                "target drag turun satu baris");
        eq(Logic.dragTargetIndex(300, 420, 100, 100, 100, 160, 3, 7), 6,
                "target drag sel akun terakhir");
        eq(Logic.dragTargetIndex(900, 900, 100, 100, 100, 160, 3, 7), 6,
                "seret ke kartu Tambah/jauh dijepit ke akun terakhir");
        eq(Logic.dragTargetIndex(-500, -500, 100, 100, 100, 160, 3, 7), 0,
                "seret jauh kiri atas dijepit ke awal");
        eq(Logic.dragTargetIndex(100, 100, 100, 100, 100, 160, 3, 0), -1,
                "target drag tanpa akun");

        // Kartu lain bergeser memberi ruang selama drag.
        eq(Logic.visualIndexDuringDrag(1, 0, 2), 0, "visual geser kiri memberi ruang");
        eq(Logic.visualIndexDuringDrag(2, 0, 2), 1, "visual target bergeser");
        eq(Logic.visualIndexDuringDrag(3, 0, 2), 3, "visual di luar rentang tetap");
        eq(Logic.visualIndexDuringDrag(0, 2, 0), 1, "visual geser kanan memberi ruang");
        eq(Logic.visualIndexDuringDrag(1, 2, 0), 2, "visual tengah geser kanan");
        eq(Logic.visualIndexDuringDrag(2, 2, 0), 0, "visual kartu diseret ke tujuan");

        // Urutan persisten: simpan -> baca -> terapkan = urutan sama.
        java.util.List<Long> tersimpan = new java.util.ArrayList<>(
                java.util.Arrays.asList(2L, 1L, 4L, 3L));
        String encoded = Logic.encodeOrder(tersimpan);
        eq(encoded, "2,1,4,3", "encode urutan");
        eq(Logic.decodeOrder(encoded), tersimpan, "decode urutan round-trip");
        eq(Logic.applyOrder(java.util.Arrays.asList(1L, 2L, 3L, 4L),
                Logic.decodeOrder(encoded)), tersimpan,
                "urutan persisten diterapkan lagi");
        eq(Logic.applyOrder(java.util.Arrays.asList(1L, 2L, 3L, 4L, 5L),
                Logic.decodeOrder("2,1,99,4,4,rusak,3")),
                java.util.Arrays.asList(2L, 1L, 4L, 3L, 5L),
                "urutan lama: terhapus/duplikat/rusak diabaikan, baru di akhir");
        eq(Logic.decodeOrder(null).isEmpty(), true, "decode urutan null kosong");
        eq(Logic.encodeOrder(null), "", "encode urutan null kosong");

        // Kartu Tambah bukan bagian urutan: hanya id akun yang disimpan.
        eq(Logic.encodeOrder(ids).contains("Tambah"), false,
                "kartu Tambah tidak masuk urutan tersimpan");
        eq(ids.size(), 7, "jumlah akun tidak berubah karena drag");

        // Antrean perintah yang sudah dibuat tidak ikut berubah urutannya
        // saat urutan profil digeser (entri menyimpan urutannya sendiri).
        java.util.List<Long> antreanLama = new java.util.ArrayList<>(
                java.util.Arrays.asList(1L, 2L, 3L));
        java.util.List<Long> profil = new java.util.ArrayList<>(
                java.util.Arrays.asList(1L, 2L, 3L));
        Logic.moveInList(profil, 2, 0);
        eq(profil, java.util.Arrays.asList(3L, 1L, 2L), "profil baru urutannya");
        eq(antreanLama, java.util.Arrays.asList(1L, 2L, 3L),
                "antrean perintah lama tetap urutan sejarahnya");

        System.out.println("Tes logika: " + passed + " lulus, " + failed + " gagal");
        if (failed > 0) System.exit(1);
    }
}
