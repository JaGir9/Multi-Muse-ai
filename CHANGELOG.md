# Changelog

Semua perubahan penting Multi Muse dicatat di sini.

## v3.0 — 2026-12-22

- Kartu akun bersih hanya persentase: avatar + nama + persentase
  pemakaian mingguan (mis. `34%`) dengan bar tipis berwarna (hijau
  rendah, kuning menengah, merah mendekati penuh). Tulisan "Login"
  dan "Aktif sekarang" dihapus dari kartu — semua akun memang sudah
  login. Belum ada data tampil `—%` dengan bar kosong. Badge
  DIPANTAU tetap untuk akun yang dipantau.
- Persentase tersimpan per slot secara persisten: keluar aplikasi
  (bukan logout) tetap ada, update menimpa terbawa, urutan drag
  tidak menukar persen antar akun, hapus slot/reset data ikut
  membersihkannya. Waktu terakhir diperbarui + sumbernya
  (terdeteksi/manual) tampil di panel detail.
- Deteksi semi-otomatis yang jujur: saat akun dibuka dan angka
  usage sedang tampil di halaman yang pengguna buka sendiri
  (Settings > General > Usage atau peringatan limit), aplikasi
  membaca angka yang tampil itu (potongan teks di sekitar kata
  kunci weekly limit saja, parser konservatif) dan menyimpannya ke
  slot tersebut — tanpa ketik manual. Persen "additional tokens"
  dan persen acak di isi chat tidak diambil. Aplikasi TIDAK
  meminta data usage diam-diam ke server Muse, tidak memakai
  API/protokol privat, dan tidak membuka sesi akun di latar
  belakang; tanpa mampir ke halaman Usage, angka tidak terisi
  sendiri.
- Edit manual di panel detail (tombol Edit persen, 0–100,
  kosongkan untuk kembali ke `—%`). Tab Monitor kini daftar
  pemakaian per akun terurut dari terendah (`—%` di akhir) dengan
  bar + persentase.
- Header dirapikan: subtitle boleh dua baris dan chip VPN lebih
  ramping, tidak lagi terpotong/menimpa di font besar.
- Permission tidak bertambah, keystore debug sama, slot/sesi
  terbawa; unduhan blob v2.9 dan Ruang Perintah tidak berubah.

## v2.9 — 2026-12-22

- Perbaikan unduhan berkas dari halaman (blob, mis. Excel dari chat)
  yang di v2.8 masih gagal di HP fisik. Penyebab paling mungkin: situs
  me-revoke blob URL secara sinkron tepat setelah klik unduh — sebelum
  pembacaan v2.8 sempat jalan — atau blob dibuat di iframe sehingga
  fetch dari frame utama ditolak.
- Hook baru dipasang SEBELUM halaman membuat blob (AndroidX WebKit
  document-start script, hanya origin muse.ai dan subdomain-nya,
  termasuk subframe; cadangan suntikan di frame utama bila fitur tidak
  didukung). Hook membungkus `URL.createObjectURL`/`revokeObjectURL`
  untuk menahan referensi Blob (maks 24 entri, kedaluwarsa 30 menit)
  tanpa mengubah perilaku situs, jadi revoke oleh situs tidak lagi
  membunuh berkas yang akan diunduh.
- Nama berkas asli dari atribut `download` klik pengguna kini terbawa
  (bukan nama generik), tetap disanitasi. Urutan baca: salinan tertahan
  di frame asal klik (termasuk iframe), salinan tertahan frame utama,
  lalu fetch, lalu XHR; potongan 256 KB ke cache privat, dialog
  konfirmasi bersamaan, Unduh menyimpan ke `Download/Multi Muse`
  (folder otomatis, nama bentrok bernomor, notifikasi + Buka file,
  catatan Monitor), Batal membuang tangkapan. Isi berkas hanya dibaca
  setelah pengguna mengklik unduh, atas permintaan bertoken acak untuk
  URL blob persis yang diklik; batas baca 1 GB + watchdog.
- Diagnostik kegagalan kini menyebut tahap (menangkap berkas dari
  halaman / menyimpan ke folder) dan kode singkat (mis.
  `BLOB_GONE + NO_HELD_BLOB`, `SAVE_FAILED`) yang bisa di-screenshot,
  tanpa token/cookie/isi berkas. Permission tidak bertambah, keystore
  debug sama, slot/sesi terbawa, unduhan http/https/data tidak berubah.
- Catatan: v2.8 belum sempat diterbitkan ke GitHub; perbaikan v2.8
  (baca blob segera + folder otomatis) termasuk di dalam v2.9 ini.

## v2.8 — 2026-12-22

- Perbaikan unduhan berkas dari halaman (blob), mis. Excel dari chat:
  berkas kini dibaca SEGERA saat tombol unduh diklik (situs sering
  me-revoke blob URL sesaat setelah klik, sehingga cara lama yang
  menunggu dialog konfirmasi menemukan blob yang sudah mati).
  Tangkapan masuk cache privat selagi dialog konfirmasi tampil; berkas
  hanya disimpan ke `Download/Multi Muse` setelah pengguna menekan
  Unduh, dan Batal membuang tangkapan. Kegagalan menampilkan alasan
  spesifik dan arahan mengetuk unduh lagi di halaman.
- Folder `Download/Multi Muse` dibuat otomatis bila belum ada atau
  pernah dihapus (MediaStore di Android 10+, mkdirs di Android lama);
  pengguna tidak perlu membuat folder manual.

## v2.7 — 2026-12-16

- Ketuk badan kartu tidak lagi auto-scroll turun ke panel detail; posisi
  grid tetap diam dan panel detail ter-update mengikuti akun terpilih.

## v2.6 — 2026-12-16

- Ketuk lingkaran avatar langsung membuka akun; ketuk badan kartu memilih
  akun dan menampilkan panel detail/edit.
- Perbaikan header yang tumpang tindih (judul, subjudul, chip VPN,
  hitungan login, petunjuk singkat).

## v2.5 — 2026-12-16

- Sekali ketuk kartu langsung membuka akun, dengan tombol detail di kartu
  (digantikan pola avatar/kartu di v2.6).

## v2.4 — 2026-12-16

- Tekan-tahan-seret kartu untuk mengatur urutan profil, plus tombol
  ← Geser / Geser → di panel detail. Urutan tersimpan persisten.

## v2.3 — 2026-12-16

- Tab Perintah (Ruang Perintah manual): tulis perintah sekali, kirim
  berurutan ke banyak akun lewat clipboard, papan antrean status per akun,
  tempel laporan berformat `STATUS:` yang di-parse aplikasi, ulangi hanya
  yang gagal. Tanpa otomasi kirim/baca akun.

## v2.2 — 2026-12-16

- Bar layar akun ramping satu baris, mode Layar Penuh dengan pill
  melayang, bar bawah sembunyi saat keyboard tampil, window insets
  (status bar, navigation bar, cutout) dihormati.

## v2.1 — 2026-12-16

- Unduhan di dalam aplikasi tersimpan lokal ke folder
  `Download/Multi Muse` dengan konfirmasi, notifikasi progres, dan daftar
  Unduhan di tab Monitor.

## v2.0 — 2026-12-16

- Login di dalam aplikasi (WebView muse.ai) dengan profil sesi terisolasi
  per slot; slot hanya tersimpan setelah login terkonfirmasi.
- Batas jumlah slot dihapus.

## v1.0 — 2026-12-16

- Rilis awal: pengelola slot akun lokal dengan tab Akun, Monitor, VPN,
  dan Atur; tema Gelap/Terang/Sistem; layout responsif.
