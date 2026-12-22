# Multi Muse

**Semua akun Muse dalam satu tempat.** Multi Muse adalah aplikasi Android
untuk mengelola banyak akun Muse dari satu perangkat: login dilakukan di
dalam aplikasi ke situs resmi [muse.ai](https://muse.ai), setiap akun
(slot) punya **sesi yang terpisah**, dan **jumlah slot tanpa batas** buatan.

> **Disclaimer:** Multi Muse adalah proyek independen dan **bukan aplikasi
> resmi Meta/Muse**, tidak berafiliasi dengan Meta. Aplikasi ini hanya
> membuka situs resmi muse.ai di dalam WebView dengan profil sesi terpisah
> per akun.

**Versi:** 3.0 (versionCode 12) · **Package:** `id.multimuse.app` ·
**Android:** 7.0+ (minSdk 24, targetSdk 35) · **Lisensi:** MIT

## Download APK

APK siap install tersedia di halaman
[**Releases**](https://github.com/JaGir9/Multi-Muse-ai/releases):
unduh `Multi-Muse-v3.0.apk`, buka berkasnya, lalu install (izinkan
"install aplikasi tidak dikenal" bila Android memintanya). Update versi
berikutnya tinggal install APK rilis terbaru menimpa yang lama — slot dan
sesi login tetap terbawa, tanpa uninstall.

APK rilis ditandatangani dengan keystore debug pengembang untuk instalasi
manual (sideload), bukan rilis Play Store.

## Fitur

- **Login di dalam aplikasi, slot tersimpan setelah login.** Ketuk kartu
  **Tambah** → layar login in-app (WebView ke muse.ai) dengan profil sesi
  terisolasi untuk calon akun → login/daftar manual di halaman resmi →
  ketuk **"Sudah login — simpan akun"** → isi nama/avatar/label → slot
  tersimpan. Batal sebelum menyimpan = tidak ada slot dibuat dan sesi calon
  dibersihkan.
- **Sesi terisolasi per akun.** Memakai AndroidX WebKit multi-profile:
  cookie dan data situs tiap slot benar-benar terpisah dan persisten,
  jadi berpindah akun tidak saling menimpa sesi. Bila WebView perangkat
  tidak mendukung multi-profile, aplikasi memperingatkan dengan jujur
  sebelum login dimulai.
- **Tanpa batas jumlah slot.** Batas praktisnya hanya ruang penyimpanan
  perangkat.
- **Ketuk lingkaran avatar = langsung membuka akun.** Ketuk badan kartu
  memilih akun dan menampilkan panel detail/edit (ganti nama, hapus,
  avatar, label/catatan, edit persen, jadikan aktif/dipantau,
  batalkan tanda login) tanpa menggeser posisi halaman.
- **Kartu bersih hanya persentase.** Di bawah nama akun hanya tampil
  persentase pemakaian mingguan (mis. `34%`) dengan bar tipis
  berwarna (hijau rendah, kuning menengah, merah mendekati penuh);
  belum ada data tampil `—%`. Angka tersimpan per slot dan tetap ada
  setelah keluar aplikasi. Ia terisi sendiri bila Anda membuka akun
  lalu melihat **Settings > General > Usage** (atau peringatan
  limit): aplikasi membaca angka yang sedang tampil di halaman yang
  Anda buka itu — potongan teks di sekitar kata kunci weekly limit
  saja, dengan parser konservatif yang menolak persen "additional
  tokens" dan persen acak di isi chat. Tanpa mampir ke halaman
  Usage angka tidak terisi sendiri; aplikasi tidak meminta data
  usage ke server dan tidak membuka sesi akun di latar belakang.
  Edit manual tersedia di panel detail (tombol **Edit persen**).
- **Geser urutan profil.** Tekan-tahan kartu lalu seret ke posisi lain —
  kartu lain bergeser memberi ruang secara live, halaman ikut ter-scroll
  di tepi, lepas untuk menaruh. Alternatif presisi: tombol **← Geser** /
  **Geser →** di panel detail. Kartu Tambah selalu di akhir. Urutan
  tersimpan persisten dan hanya mengubah posisi, bukan identitas/sesi akun.
- **Ruang Perintah (tab Perintah).** Tulis perintah sekali (ada template
  install/update/cek skill dari GitHub), pilih akun tujuan dan target chat
  (chat baru = bawaan), lalu kirim berurutan: perintah tersalin ke
  clipboard, akun berikutnya terbuka dengan banner pengingat, Anda menempel
  dan mengirim sendiri. Papan antrean mencatat status tiap akun; laporan
  yang Anda tempel kembali di-parse dari baris `STATUS: SELESAI` /
  `STATUS: GAGAL — <alasan>`, dan yang gagal bisa diulangi tanpa
  mengganggu yang selesai. **Aplikasi tidak mengirim atau membaca pesan
  otomatis** — semua kirim dan cek dilakukan manual oleh pengguna.
- **Unduhan tersimpan lokal.** Berkas yang Anda klik untuk diunduh di dalam
  aplikasi (gambar, video, PDF, ZIP, APK, dll.) diunduh di dalam aplikasi
  dengan sesi slot yang aktif dan disimpan ke folder publik
  **`Download/Multi Muse`** (gambar/video juga muncul di Galeri). Folder
  itu **dibuat otomatis** bila belum ada atau pernah dihapus — pengguna
  tidak perlu membuat folder manual. Ada dialog konfirmasi
  nama/jenis/ukuran, notifikasi progres dengan aksi **Buka file**, dan
  daftar **Unduhan** di tab Monitor. Nama berkas disanitasi dan tidak
  pernah menimpa berkas lama diam-diam; APK hasil unduhan tidak
  diinstall otomatis. Berkas yang dibuat halaman sendiri (blob, mis.
  Excel dari chat) ditangani hook yang dipasang sebelum halaman membuat
  berkasnya (document-start, hanya origin muse.ai dan subdomain-nya,
  termasuk subframe): hook menahan salinan Blob sehingga revoke sinkron
  oleh situs sesaat setelah klik tidak membunuhnya, dan mencatat nama
  asli dari atribut `download` klik pengguna. Saat tombol unduh diklik,
  berkas dibaca segera (salinan tertahan di frame asal klik, cadangan
  salinan tertahan frame utama lalu fetch/XHR) per potongan 256 KB ke
  cache privat selagi dialog konfirmasi tampil, lalu disimpan setelah
  pengguna menekan **Unduh**; **Batal** membuang tangkapannya. Bila
  gagal, pesan menyebut tahap (menangkap dari halaman / menyimpan ke
  folder) dan kode singkat yang bisa di-screenshot.
- **Layar akun lega.** Bar atas dan bawah satu baris ramping, mode
  **Layar Penuh** (bar aplikasi dan sistem hilang, pill melayang untuk
  keluar, pilihan diingat), bar bawah sembunyi otomatis saat keyboard
  tampil, dan window insets (status bar, navigation bar, cutout)
  dihormati di portrait maupun landscape.
- **Tab Monitor** — ringkasan lokal (total slot, jumlah bertanda login,
  akun aktif, aktivitas terakhir), daftar pemakaian per akun terurut
  dari persentase terendah (`—%` di akhir), dan daftar Unduhan.
- **Tab VPN** — mendeteksi apakah VPN perangkat sedang aktif dan membuka
  pengaturan VPN Android. Aplikasi **tidak menyediakan VPN** dan tidak
  mengubah IP.
- **Tab Atur** — tema Gelap/Terang/Sistem, mode layar akun, reset data,
  tentang dan batasan keamanan.
- Layout responsif (portrait, landscape, tablet), target sentuh ≥48dp,
  `contentDescription` untuk aksesibilitas.

## Privasi & keamanan

- Aplikasi **tidak membaca, mengisi, atau menyimpan password atau token**.
  Anda mengetik kredensial sendiri hanya di halaman resmi muse.ai.
- Semua data (daftar slot, label, persentase pemakaian, riwayat Ruang
  Perintah, catatan unduhan) tersimpan **lokal di perangkat**; sesi
  login disimpan WebView di profil tiap slot. Tidak ada server,
  analitik, atau pelacakan dari aplikasi ini.
- Pemindai persentase hanya berjalan selagi layar akun terbuka di
  depan, hanya di frame utama muse.ai, dan hanya mengembalikan
  potongan teks pendek di sekitar kata kunci "weekly limit" /
  "batas mingguan" dari teks yang sedang tampil. Ia tidak meminta
  data usage ke server Muse, tidak memakai API/protokol privat,
  dan tidak membaca token, cookie, storage, atau isi percakapan di
  luar potongan itu.
- Cookie sesi hanya dipakai di memori sebagai header untuk unduhan HTTPS
  yang Anda minta sendiri dari host asal; tidak disimpan, tidak dicatat ke
  log, dan dibuang setelah unduhan selesai. Unduhan HTTP polos
  diperingatkan dan tidak membawa cookie.
- Status "Login" berdasarkan konfirmasi Anda setelah login di dalam
  aplikasi, bukan pembacaan sesi asli oleh aplikasi.
- Hook unduhan blob hanya dipasang di origin muse.ai dan subdomain-nya.
  Ia menahan referensi Blob yang dibuat halaman (maks 24, kedaluwarsa
  30 menit) dan memberi tahu aplikasi frame asal + nama berkas saat Anda
  mengklik unduh; isi berkas hanya dibaca setelah klik itu, atas
  permintaan aplikasi bertoken acak untuk URL blob persis yang diklik.
  Hook tidak membaca token, cookie, atau isi chat.
- User-agent WebView **tidak dipalsukan**. Tidak ada otomatisasi
  login/pendaftaran, auto-relay antar-akun, proxy per akun, rotate token,
  atau bypass limit/kuota.
- Sebagian penyedia login (mis. Google) kadang menolak masuk dari WebView
  aplikasi; tombol **Browser** di layar akun adalah jalan keluar (sesi
  browser terpisah dari sesi di aplikasi).
- Hapus slot / reset data membersihkan profil sesi slot terkait.

## Permission

| Permission | Kegunaan |
| --- | --- |
| `INTERNET` | WebView membuka muse.ai dan mengunduh berkas pilihan Anda |
| `ACCESS_NETWORK_STATE` | Deteksi VPN perangkat |
| `POST_NOTIFICATIONS` | Notifikasi progres/selesai unduhan (Android 13+) |
| `WRITE_EXTERNAL_STORAGE` (maxSdk 28) | Hanya Android 9 ke bawah, untuk menyimpan unduhan ke `Download/Multi Muse` |

## Build dari source

Build manual tanpa Gradle (`aapt2 → javac → d8 → zipalign → apksigner`).
Prasyarat: **JDK 17+** dan **Android SDK** dengan `platforms;android-35`
serta `build-tools;35.0.0` (set `JAVA_HOME` dan `ANDROID_HOME` bila perlu),
plus `curl`/`wget` untuk unduhan dependensi pertama kali.

```bash
git clone https://github.com/JaGir9/Multi-Muse-ai.git
cd Multi-Muse-ai
./build.sh                 # hasil: ./Multi-Muse.apk
./build.sh /path/ke.apk    # atau tentukan path output
```

Satu-satunya dependensi adalah **AndroidX WebKit 1.12.1** (multi-profile
WebView, document-start script, dan kanal pesan per frame). Berkas binernya tidak disimpan di repo: `build.sh` mengunduh AAR
resmi dari Google Maven, memverifikasi SHA-256-nya, lalu mengekstrak
`classes.jar` ke `libs/` (lisensi Apache 2.0 di
`libs/androidx-webkit-LICENSE.txt`).

Tanda tangan memakai `debug.keystore` lokal di root proyek; bila belum ada,
skrip membuatnya. Build berikutnya memakai keystore yang sama sehingga APK
bisa mengupdate instalasi lama tanpa uninstall. **Jangan membagikan atau
meng-commit keystore Anda** (sudah masuk `.gitignore`).

### Tes logika

```bash
javac -d /tmp/mm-test src/id/multimuse/app/Logic.java \
    src/id/multimuse/app/BlobScripts.java \
    src/id/multimuse/app/UsageScripts.java \
    test/LogicTest.java test/BlobScriptDump.java
java -cp /tmp/mm-test LogicTest
java -cp /tmp/mm-test BlobScriptDump /tmp/mm-js
node --check /tmp/mm-js/hook.js
node --check /tmp/mm-js/read.js
node --check /tmp/mm-js/usage.js
node test/blob-hook-node-test.js /tmp/mm-js
node test/usage-scan-node-test.js /tmp/mm-js
```

302 tes logika murni: slot tanpa batas dan hanya dibuat setelah login
terkonfirmasi, nama profil per slot, format waktu relatif, unduhan (nama
berkas, sanitasi anti path-traversal, dedupe, mime), layar penuh/keyboard,
Ruang Perintah (antrean, progres, ulangi-hanya-yang-gagal, parse `STATUS:`,
template skill), geser urutan profil, dan hook blob v2.9 (antrean blob
tertahan + eviksi/TTL, pemilihan sumber baca, tahap/kode error, origin
hook, nama asli dari klik), dan persentase v3.0 (parser usage
konservatif termasuk jebakan additional tokens dan persen acak chat,
isian manual, format kartu, warna bar, urutan Monitor). Ditambah 30
tes fungsional Node atas skrip hook blob dan 9 tes pemindai usage
persis yang disuntikkan. Tes-tes ini tidak membuktikan unduhan blob
atau deteksi persentase di HP fisik; itu tetap perlu dites manual di
perangkat.

## Struktur proyek

```text
AndroidManifest.xml          Manifest aplikasi
build.sh                     Skrip build manual (unduh dependensi + verifikasi)
src/id/multimuse/app/
  MainActivity.java          UI utama: tab Akun/Perintah/Monitor/VPN/Atur
  LoginActivity.java         Layar akun WebView, unduhan, layar penuh
  BlobScripts.java           Skrip hook penahan blob + baca bertoken
  UsageScripts.java          Skrip pemindai teks Usage yang tampil
  Downloads.java             Mesin unduhan lokal (streaming, MediaStore)
  DownloadFileProvider.java  Provider berkas unduhan (Android lama)
  Logic.java                 Logika murni (diuji unit test)
res/                         Ikon launcher
libs/                        Lisensi AndroidX WebKit (jar diunduh saat build)
test/LogicTest.java          Tes logika (JVM)
test/BlobScriptDump.java     Tulis skrip JS persis untuk diperiksa
test/blob-hook-node-test.js  Tes fungsional hook di Node
test/usage-scan-node-test.js Tes fungsional pemindai usage di Node
CHANGELOG.md                 Riwayat versi
LICENSE                      MIT
```

## Lisensi

[MIT](LICENSE) © 2026 JaGir9. AndroidX WebKit dilisensikan terpisah di
bawah Apache License 2.0.
