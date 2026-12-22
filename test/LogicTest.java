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


        // v2.8: blob dibaca segera, dialog konfirmasi bersamaan.
        Logic.BlobFlow bf1 = new Logic.BlobFlow();
        eq(bf1.captureComplete(), Logic.BlobFlow.ACT_NONE,
                "blob tertangkap sebelum konfirmasi: belum disimpan");
        eq(bf1.state(), Logic.BlobFlow.CAPTURED, "status tertangkap");
        eq(bf1.confirm(), Logic.BlobFlow.ACT_SAVE_NOW,
                "konfirmasi setelah tertangkap: simpan sekarang");
        eq(bf1.saveComplete(), Logic.BlobFlow.ACT_NONE, "simpan selesai");
        eq(bf1.state(), Logic.BlobFlow.SAVED, "status tersimpan");

        Logic.BlobFlow bf2 = new Logic.BlobFlow();
        eq(bf2.confirm(), Logic.BlobFlow.ACT_WAIT,
                "konfirmasi saat masih membaca: tunggu");
        eq(bf2.captureComplete(), Logic.BlobFlow.ACT_SAVE_NOW,
                "bacaan selesai setelah konfirmasi: langsung simpan");

        Logic.BlobFlow bf3 = new Logic.BlobFlow();
        eq(bf3.cancel(), Logic.BlobFlow.ACT_DISCARD,
                "batal sebelum konfirmasi: buang tangkapan");
        eq(bf3.captureComplete(), Logic.BlobFlow.ACT_NONE,
                "potongan setelah batal diabaikan");
        eq(bf3.confirm(), Logic.BlobFlow.ACT_REJECT,
                "konfirmasi setelah batal ditolak");

        Logic.BlobFlow bf4 = new Logic.BlobFlow();
        eq(bf4.captureFailed(), Logic.BlobFlow.ACT_NONE,
                "gagal sebelum konfirmasi: tampil di dialog saja");
        eq(bf4.confirm(), Logic.BlobFlow.ACT_REJECT,
                "konfirmasi blob gagal ditolak");

        Logic.BlobFlow bf5 = new Logic.BlobFlow();
        eq(bf5.confirm(), Logic.BlobFlow.ACT_WAIT, "konfirmasi dulu");
        eq(bf5.captureFailed(), Logic.BlobFlow.ACT_FAIL,
                "gagal setelah konfirmasi: notifikasi gagal");
        eq(bf5.cancel(), Logic.BlobFlow.ACT_NONE,
                "batal setelah konfirmasi tidak membatalkan simpan");


        // ---- v2.9: hook penahan blob ----
        // Inti perbaikan: revoke oleh situs TIDAK membunuh tahanan.
        Logic.HeldBlobs held = new Logic.HeldBlobs();
        held.hold("blob:https://muse.ai/aaa", 12345, now);
        eq(held.contains("blob:https://muse.ai/aaa", now), true,
                "blob tertahan setelah dibuat");
        eq(held.revoke("blob:https://muse.ai/aaa"), true,
                "revoke situs tercatat");
        eq(held.contains("blob:https://muse.ai/aaa", now + 1000), true,
                "blob tetap tertahan SETELAH revoke sinkron situs");
        eq(held.get("blob:https://muse.ai/aaa", now + 1000).revoked, true,
                "tanda revoked tersimpan");
        eq(held.get("blob:https://muse.ai/aaa", now + 1000).size, 12345L,
                "ukuran blob tertahan tercatat");
        eq(held.revoke("blob:https://muse.ai/tidak-ada"), false,
                "revoke URL asing diabaikan");
        eq(held.contains("blob:https://muse.ai/tidak-ada", now), false,
                "URL asing tidak tertahan");

        // TTL: tahanan kedaluwarsa, tidak ditahan selamanya.
        eq(held.contains("blob:https://muse.ai/aaa",
                now + Logic.HELD_BLOB_TTL_MS - 1), true,
                "masih tertahan sebelum TTL habis");
        eq(held.contains("blob:https://muse.ai/aaa",
                now + Logic.HELD_BLOB_TTL_MS + 1), false,
                "kedaluwarsa setelah TTL");
        eq(held.size(), 0, "entri kedaluwarsa dibuang");

        // Eviksi jumlah: maks MAX_HELD_BLOBS, paling lama keluar duluan.
        Logic.HeldBlobs many = new Logic.HeldBlobs();
        for (int i = 0; i < Logic.MAX_HELD_BLOBS + 5; i++) {
            many.hold("blob:https://muse.ai/" + i, 100, now + i);
        }
        eq(many.size(), Logic.MAX_HELD_BLOBS, "jumlah tahanan dibatasi");
        eq(many.contains("blob:https://muse.ai/0", now + 100), false,
                "blob paling lama tereviksi");
        eq(many.contains("blob:https://muse.ai/4", now + 100), false,
                "lima tertua tereviksi");
        eq(many.contains("blob:https://muse.ai/5", now + 100), true,
                "blob keenam masih tertahan");
        eq(many.contains("blob:https://muse.ai/"
                + (Logic.MAX_HELD_BLOBS + 4), now + 100), true,
                "blob terbaru tertahan");
        // URL yang sama ditahan ulang menjadi paling baru (tidak tereviksi).
        many.hold("blob:https://muse.ai/5", 200, now + 200);
        many.hold("blob:https://muse.ai/baru", 100, now + 201);
        eq(many.contains("blob:https://muse.ai/5", now + 202), true,
                "ditahan ulang = paling baru, selamat dari eviksi");
        eq(many.contains("blob:https://muse.ai/6", now + 202), false,
                "yang kini tertua tereviksi");
        eq(many.totalHeldBytes() > 0, true, "total byte tertahan terhitung");

        // Pemilihan sumber baca: frame asal klik duluan, lalu frame utama.
        eq(Logic.firstBlobPath(true), Logic.SRC_HELD_FRAME,
                "ada frame asal klik: baca dari frame itu");
        eq(Logic.firstBlobPath(false), Logic.SRC_HELD_MAIN,
                "tanpa frame asal: baca frame utama segera");
        eq(Logic.blobSourceFromTag("held-frame"), Logic.SRC_HELD_FRAME,
                "tag held-frame");
        eq(Logic.blobSourceFromTag("held"), Logic.SRC_HELD_MAIN, "tag held");
        eq(Logic.blobSourceFromTag("fetch"), Logic.SRC_FETCH, "tag fetch");
        eq(Logic.blobSourceFromTag("xhr"), Logic.SRC_XHR, "tag xhr");
        eq(Logic.blobSourceFromTag("aneh"), Logic.SRC_NONE, "tag asing");
        eq(Logic.blobSourceLabel(Logic.SRC_HELD_FRAME)
                .contains("tertahan"), true, "label sumber tertahan frame");

        // Meta pertama mengunci jalur; jalur lain ditolak.
        eq(Logic.acceptBlobMeta(Logic.SRC_NONE, Logic.SRC_HELD_FRAME), true,
                "meta pertama diterima");
        eq(Logic.acceptBlobMeta(Logic.SRC_HELD_FRAME, Logic.SRC_HELD_FRAME),
                true, "meta jalur terkunci diterima");
        eq(Logic.acceptBlobMeta(Logic.SRC_HELD_FRAME, Logic.SRC_HELD_MAIN),
                false, "meta jalur lain ditolak setelah terkunci");
        eq(Logic.acceptBlobMeta(Logic.SRC_HELD_MAIN, Logic.SRC_HELD_FRAME),
                false, "kunci frame utama menolak frame asal terlambat");

        // Gagal hanya bila kedua jalur gagal; cadangan dimulai setelah gagal.
        eq(Logic.shouldFailCapture(Logic.PATH_FAILED, Logic.PATH_FAILED),
                true, "kedua jalur gagal = tangkapan gagal");
        eq(Logic.shouldFailCapture(Logic.PATH_FAILED, Logic.PATH_RUNNING),
                false, "jalur lain masih jalan: belum menyerah");
        eq(Logic.shouldFailCapture(Logic.PATH_NOT_STARTED, Logic.PATH_FAILED),
                false, "jalur belum dimulai masih bisa dicoba");
        eq(Logic.shouldFailCapture(Logic.PATH_LOCKED, Logic.PATH_FAILED),
                false, "jalur terkunci tidak dinyatakan gagal");
        eq(Logic.shouldStartFallback(Logic.PATH_FAILED,
                Logic.PATH_NOT_STARTED), true,
                "jalur gagal memulai cadangan");
        eq(Logic.shouldStartFallback(Logic.PATH_FAILED, Logic.PATH_RUNNING),
                false, "cadangan sudah jalan tidak dimulai ulang");
        eq(Logic.shouldStartFallback(Logic.PATH_RUNNING,
                Logic.PATH_NOT_STARTED), false,
                "jalur masih jalan belum perlu cadangan");

        // Tahap + kode error diagnostik (bisa di-screenshot).
        eq(Logic.stageForErrorCode(Logic.ERR_NO_HELD_BLOB),
                Logic.STAGE_CAPTURE, "NO_HELD_BLOB tahap menangkap");
        eq(Logic.stageForErrorCode(Logic.ERR_BLOB_GONE),
                Logic.STAGE_CAPTURE, "BLOB_GONE tahap menangkap");
        eq(Logic.stageForErrorCode(Logic.ERR_SAVE), Logic.STAGE_SAVE,
                "SAVE_FAILED tahap menyimpan");
        String errCapture = Logic.formatBlobError(Logic.ERR_BLOB_GONE,
                Logic.ERR_NO_HELD_BLOB);
        eq(errCapture.contains("tahap menangkap berkas dari halaman"), true,
                "pesan gagal menyebut tahap menangkap");
        eq(errCapture.contains("[kode: BLOB_GONE + NO_HELD_BLOB]"), true,
                "pesan gagal menyebut kedua kode");
        eq(errCapture.contains("Ketuk tombol unduh"), true,
                "pesan gagal menangkap memberi arahan ketuk lagi");
        String errSave = Logic.formatBlobError(Logic.ERR_SAVE, null);
        eq(errSave.contains("tahap menyimpan ke folder Download/Multi Muse"),
                true, "pesan gagal menyebut tahap menyimpan");
        eq(errSave.contains("[kode: SAVE_FAILED]"), true,
                "pesan gagal menyimpan berkode");
        eq(Logic.formatBlobError(null, null).contains("[kode: UNKNOWN]"),
                true, "kode kosong jadi UNKNOWN");
        eq(Logic.formatBlobError(Logic.ERR_TOO_LARGE, Logic.ERR_TOO_LARGE)
                .contains("TOO_LARGE +"), false,
                "kode sama tidak didobel");

        // Origin hook: hanya muse.ai + subdomain, hanya https.
        eq(Logic.museOriginRules(),
                java.util.Arrays.asList("https://muse.ai",
                        "https://*.muse.ai"),
                "aturan origin hook tepat muse.ai");
        eq(Logic.isMuseHost("muse.ai"), true, "host muse.ai");
        eq(Logic.isMuseHost("app.muse.ai"), true, "subdomain muse.ai");
        eq(Logic.isMuseHost("MUSE.AI"), true, "host huruf besar");
        eq(Logic.isMuseHost("muse.ai.jahat.com"), false,
                "muse.ai sebagai subdomain asing ditolak");
        eq(Logic.isMuseHost("jahatmuse.ai"), false,
                "akhiran mirip muse.ai ditolak");
        eq(Logic.isMuseHost("accounts.google.com"), false,
                "penyedia login tidak dipasangi hook");
        eq(Logic.isMuseHost(null), false, "host null ditolak");
        eq(Logic.isMuseOriginUrl("https://muse.ai/chat/abc"), true,
                "URL muse.ai https");
        eq(Logic.isMuseOriginUrl("https://sub.muse.ai/x"), true,
                "URL subdomain muse.ai https");
        eq(Logic.isMuseOriginUrl("http://muse.ai/chat"), false,
                "http polos tidak dipasangi hook");
        eq(Logic.isMuseOriginUrl("https://jahat.com/?next=muse.ai"), false,
                "URL asing bermuatan muse.ai ditolak");

        // Pemberitahuan klik: URL persis + masih segar.
        eq(Logic.clickNoticeMatches("blob:https://muse.ai/x", now,
                "blob:https://muse.ai/x", now + 500), true,
                "klik cocok URL dan segar");
        eq(Logic.clickNoticeMatches("blob:https://muse.ai/x", now,
                "blob:https://muse.ai/y", now + 500), false,
                "klik URL beda tidak cocok");
        eq(Logic.clickNoticeMatches("blob:https://muse.ai/x", now,
                "blob:https://muse.ai/x",
                now + Logic.CLICK_NOTICE_WINDOW_MS + 1), false,
                "klik basi tidak cocok");
        eq(Logic.clickNoticeMatches(null, now, "blob:x", now), false,
                "klik null tidak cocok");

        // Nama asli atribut download menang, sanitasi tetap berlaku.
        eq(Logic.resolveBlobFileName("Laporan Tukang.xlsx", null,
                "application/vnd.openxmlformats-officedocument"
                        + ".spreadsheetml.sheet", "unduhan-muse-20261222"),
                "Laporan Tukang.xlsx", "nama asli xlsx dari klik");
        eq(Logic.resolveBlobFileName("../../jahat.xlsx", null,
                "application/octet-stream", "unduhan"),
                "jahat.xlsx", "nama klik disanitasi anti traversal");
        eq(Logic.resolveBlobFileName("laporan", null, "application/pdf",
                "unduhan"), "laporan.pdf",
                "nama klik tanpa ekstensi dilengkapi mime");
        eq(Logic.resolveBlobFileName("", "attachment; filename=\"a.xlsx\"",
                "application/octet-stream", "unduhan"), "a.xlsx",
                "tanpa nama klik pakai disposition");
        eq(Logic.resolveBlobFileName(null, null,
                "application/vnd.openxmlformats-officedocument"
                        + ".spreadsheetml.sheet", "unduhan-muse-20261222"),
                "unduhan-muse-20261222.xlsx",
                "tanpa nama apa pun generik + ekstensi mime");
        eq(Logic.BLOB_CHUNK_BYTES, 262144, "potongan blob 256 KB");
        eq(Logic.MAX_BLOB_READ_BYTES, 1024L * 1024 * 1024,
                "batas baca blob 1 GB");

        // ---- v3.0: persentase pemakaian mingguan ----
        // Format kartu + warna bar + urutan Monitor.
        eq(Logic.formatUsagePercent(34), "34%", "kartu persen saja");
        eq(Logic.formatUsagePercent(0), "0%", "kartu nol persen");
        eq(Logic.formatUsagePercent(100), "100%", "kartu penuh");
        eq(Logic.formatUsagePercent(-1), "\u2014%", "kartu belum ada data");
        eq(Logic.sanitizeUsagePercent(-5), -1, "persen negatif = belum ada");
        eq(Logic.sanitizeUsagePercent(140), 100, "persen dijepit 100");
        eq(Logic.usageLevel(-1), 0, "level belum ada data");
        eq(Logic.usageLevel(0), 1, "level rendah 0");
        eq(Logic.usageLevel(59), 1, "level rendah 59");
        eq(Logic.usageLevel(60), 2, "level menengah 60");
        eq(Logic.usageLevel(84), 2, "level menengah 84");
        eq(Logic.usageLevel(85), 3, "level tinggi 85");
        eq(Logic.usageLevel(100), 3, "level tinggi 100");
        eq(Logic.compareUsageForMonitor(10, 34) < 0, true,
                "monitor terendah dulu");
        eq(Logic.compareUsageForMonitor(34, 10) > 0, true,
                "monitor tertinggi belakangan");
        eq(Logic.compareUsageForMonitor(-1, 0) > 0, true,
                "monitor belum ada data paling akhir");
        eq(Logic.compareUsageForMonitor(0, -1) < 0, true,
                "monitor ada data sebelum kosong");
        eq(Logic.compareUsageForMonitor(-1, -1), 0, "monitor sama-sama kosong");
        eq(Logic.usageSourceLabel("detected"), "terdeteksi", "sumber terdeteksi");
        eq(Logic.usageSourceLabel("manual"), "manual", "sumber manual");
        eq(Logic.usageSourceLabel(""), "", "sumber kosong");

        // Isian manual panel detail.
        eq(Logic.parseManualUsageInput("34"), 34, "manual angka");
        eq(Logic.parseManualUsageInput("34%"), 34, "manual persen");
        eq(Logic.parseManualUsageInput(" 34,5 "), 35, "manual desimal koma");
        eq(Logic.parseManualUsageInput("0"), 0, "manual nol");
        eq(Logic.parseManualUsageInput(""), -1, "manual kosong = hapus data");
        eq(Logic.parseManualUsageInput("101"), -2, "manual di atas 100 ditolak");
        eq(Logic.parseManualUsageInput("-3"), -2, "manual negatif ditolak");
        eq(Logic.parseManualUsageInput("abc"), -2, "manual huruf ditolak");
        eq(Logic.parseManualUsageInput(null), -2, "manual null ditolak");

        // Parser usage: halaman Usage nyata (weekly + additional tokens).
        eq(Logic.parseWeeklyUsagePercent(
                "Settings General Usage Free plan Weekly limit 34% used "
                        + "Resets Dec 22 Additional tokens 0% used "
                        + "1B tokens left Never expires"),
                34, "usage weekly menang atas additional tokens");
        eq(Logic.parseWeeklyUsagePercent(
                "Usage Power Weekly limit resets on Dec 22 12% used "
                        + "Additional tokens 55% used"),
                12, "usage persen sesudah resets");
        eq(Logic.parseWeeklyUsagePercent(
                "Weekly limit 100% used Resets tomorrow"),
                100, "usage penuh");
        eq(Logic.parseWeeklyUsagePercent(
                "Weekly limit 0% used Resets Dec 22"),
                0, "usage nol");
        eq(Logic.parseWeeklyUsagePercent(
                "34% used Weekly limit Resets Dec 22"),
                34, "usage persen sebelum label");
        eq(Logic.parseWeeklyUsagePercent(
                "Pengaturan Penggunaan Batas mingguan 47% terpakai "
                        + "Diatur ulang 22 Des Token tambahan 3% terpakai"),
                47, "usage bahasa Indonesia");
        eq(Logic.parseWeeklyUsagePercent(
                "You've used 82% of your weekly limit. "
                        + "It resets on Dec 22."),
                82, "peringatan limit persen di depan");
        eq(Logic.parseWeeklyUsagePercent(
                "Weekly limit reached. Your weekly limit resets Dec 22."),
                100, "limit tercapai tanpa angka");
        eq(Logic.parseWeeklyUsagePercent(
                "Weekly limit 34,5% used Resets Dec 22"),
                35, "usage desimal dibulatkan");

        // Jebakan: additional tokens saja / persen acak chat / tanpa konteks.
        eq(Logic.parseWeeklyUsagePercent(
                "Additional tokens 0% used 1B tokens left Never expires"),
                -1, "additional tokens saja ditolak");
        eq(Logic.parseWeeklyUsagePercent(
                "Weekly limit Resets Dec 22 Additional tokens 55% used"),
                -1, "weekly tanpa angka, additional tidak diambil");
        eq(Logic.parseWeeklyUsagePercent(
                "Diskon 50% hari ini, baterai 80%, progres unduhan 99%"),
                -1, "persen acak chat ditolak");
        eq(Logic.parseWeeklyUsagePercent(
                "Kemarin token mingguan saya naik 20% dari biasanya"),
                -1, "ngobrol mingguan tanpa konteks usage ditolak");
        eq(Logic.parseWeeklyUsagePercent(""), -1, "usage teks kosong");
        eq(Logic.parseWeeklyUsagePercent(null), -1, "usage teks null");
        eq(Logic.parseWeeklyUsagePercent(
                "Weekly limit 140% used Resets Dec 22"),
                -1, "usage di atas 100 ditolak");

        System.out.println("Tes logika: " + passed + " lulus, " + failed + " gagal");
        if (failed > 0) System.exit(1);
    }
}
