// Uji fungsional skrip hook blob v2.9 di Node (mock browser).
// Skrip yang diuji adalah string persis dari BlobScripts.java, ditulis
// oleh test/BlobScriptDump.java. Pemakaian:
//   java -cp /tmp/mm-test BlobScriptDump /tmp/mm-js
//   node --check /tmp/mm-js/hook.js && node --check /tmp/mm-js/read.js
//   node test/blob-hook-node-test.js /tmp/mm-js
'use strict';
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const dir = process.argv[2] || '/tmp/mm-js';
const hookCode = fs.readFileSync(path.join(dir, 'hook.js'), 'utf8');
const readCode = fs.readFileSync(path.join(dir, 'read.js'), 'utf8');

let passed = 0, failed = 0;
function eq(actual, expected, name) {
  if (actual === expected) { passed++; }
  else {
    failed++;
    console.log('GAGAL ' + name + ': dapat=' + actual + ' harap=' + expected);
  }
}
function ok(cond, name) { eq(!!cond, true, name); }
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function waitFor(cond, name) {
  for (let i = 0; i < 200; i++) {
    if (cond()) return true;
    await sleep(10);
  }
  console.log('TIMEOUT menunggu: ' + name);
  return false;
}

// Satu "dokumen/frame" mock: URL.createObjectURL/revoke meniru situs
// (revoke benar-benar membunuh URL untuk fetch/XHR), kanal pesan dan
// bridge mencatat semua yang dikirim skrip ke "aplikasi".
function makeFrame() {
  const live = new Map(); // url -> Blob yang masih hidup menurut situs
  let counter = 0;
  const sent = [];        // pesan MultiMuseBlob (JSON terparse)
  const bridge = { meta: [], chunks: [], complete: 0, fails: [] };
  let nativeHandler = null;
  const docHandlers = {};

  class HTMLAnchorElement {
    constructor() { this.href = ''; this._download = ''; this.clicked = false; }
    getAttribute(name) { return name === 'download' ? this._download : null; }
    click() { this.clicked = true; }
  }

  const sandbox = {
    console, setTimeout, clearTimeout, Blob, btoa, atob,
    URL: {
      createObjectURL(blob) {
        const url = 'blob:https://muse.ai/uuid-' + (++counter);
        live.set(url, blob);
        return url;
      },
      revokeObjectURL(url) { live.delete(url); },
    },
    document: {
      addEventListener(type, fn) {
        (docHandlers[type] = docHandlers[type] || []).push(fn);
      },
    },
    HTMLAnchorElement,
    MultiMuseBlob: {
      postMessage(json) { sent.push(JSON.parse(json)); },
      addEventListener(type, fn) { if (type === 'message') nativeHandler = fn; },
    },
    MultiMuseDownload: {
      meta(token, size, mime, name, source) {
        bridge.meta.push({ token, size, mime, name, source });
        return true;
      },
      chunk(token, data) { bridge.chunks.push(data); return true; },
      complete() { bridge.complete++; },
      fail(token, code) { bridge.fails.push(code); },
    },
    fetch: async (url) => {
      if (!live.has(url)) throw new TypeError('Failed to fetch');
      return { ok: true, blob: async () => live.get(url) };
    },
    XMLHttpRequest: class {
      open(method, url) { this.url = url; }
      send() {
        setTimeout(() => {
          if (live.has(this.url)) {
            this.response = live.get(this.url);
            if (this.onload) this.onload();
          } else if (this.onerror) this.onerror();
        }, 0);
      }
    },
  };
  sandbox.window = sandbox;
  vm.createContext(sandbox);
  return {
    sandbox, sent, bridge, live,
    run(code) { vm.runInContext(code, sandbox); },
    nativeSend(obj) {
      if (nativeHandler) nativeHandler({ data: JSON.stringify(obj) });
    },
    makeAnchor(url, name) {
      const a = new HTMLAnchorElement();
      a.href = url;
      a._download = name;
      return a;
    },
    clickDocument(anchor) {
      for (const fn of docHandlers.click || []) {
        fn({ target: { closest: () => anchor } });
      }
    },
  };
}

function decodeChunks(chunks) {
  return Buffer.concat(chunks.map((c) => Buffer.from(c, 'base64')));
}

(async () => {
  const xlsxMime =
    'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

  // 1. Inti v2.9: situs revoke sinkron setelah klik; hook tetap memegang
  //    Blob; isi hanya dikirim setelah aplikasi meminta bertoken;
  //    nama asli atribut download terbawa. Jalur kanal pesan (frame).
  {
    const f = makeFrame();
    f.run(hookCode);
    const bytes = Buffer.from('isi-excel-contoh-1234567890');
    const blob = new Blob([bytes], { type: xlsxMime });
    const url = f.sandbox.URL.createObjectURL(blob);
    const a = f.makeAnchor(url, 'Laporan Tukang.xlsx');
    a.click();                                   // klik programatik situs
    f.sandbox.URL.revokeObjectURL(url);          // revoke sinkron situs
    eq(f.live.has(url), false, 'revoke situs membunuh URL untuk fetch');
    const click = f.sent.find((m) => m.type === 'click');
    ok(click, 'hook memberi tahu klik unduh');
    eq(click && click.url, url, 'pemberitahuan klik URL persis');
    eq(click && click.name, 'Laporan Tukang.xlsx',
      'nama asli atribut download terbawa');
    eq(f.sent.some((m) => m.type === 'meta' || m.type === 'chunk'), false,
      'isi berkas TIDAK dikirim sebelum aplikasi meminta');
    f.nativeSend({ type: 'read', token: 'tok-1', url });
    await waitFor(() => f.sent.some((m) => m.type === 'complete'),
      'baca frame selesai');
    const meta = f.sent.find((m) => m.type === 'meta');
    ok(meta, 'meta terkirim dari frame asal');
    eq(meta && meta.size, bytes.length, 'meta ukuran benar');
    eq(meta && meta.mime, xlsxMime, 'meta mime xlsx');
    eq(meta && meta.name, 'Laporan Tukang.xlsx', 'meta nama asli');
    eq(meta && meta.source, 'held-frame', 'sumber salinan tertahan frame');
    eq(meta && meta.token, 'tok-1', 'meta bertoken permintaan aplikasi');
    const chunks = f.sent.filter((m) => m.type === 'chunk')
      .map((m) => m.data);
    eq(decodeChunks(chunks).equals(bytes), true,
      'isi berkas utuh walau sudah di-revoke situs');
  }

  // 2. Jalur frame utama (read.js + bridge): salinan tertahan hook.
  {
    const f = makeFrame();
    f.run(hookCode);
    const bytes = Buffer.from('data-frame-utama');
    const url = f.sandbox.URL.createObjectURL(
      new Blob([bytes], { type: xlsxMime }));
    f.makeAnchor(url, 'Data.xlsx').click();
    f.sandbox.URL.revokeObjectURL(url);
    f.run(readCode.replace('blob:https://muse.ai/contoh-uuid', url));
    await waitFor(() => f.bridge.complete === 1, 'baca bridge selesai');
    eq(f.bridge.meta.length, 1, 'bridge meta sekali');
    eq(f.bridge.meta[0] && f.bridge.meta[0].source, 'held',
      'bridge sumber tertahan hook');
    eq(f.bridge.meta[0] && f.bridge.meta[0].name, 'Data.xlsx',
      'bridge nama asli');
    eq(decodeChunks(f.bridge.chunks).equals(bytes), true,
      'bridge isi utuh setelah revoke');
    eq(f.bridge.fails.length, 0, 'bridge tanpa gagal');
  }

  // 3. Tanpa hook + sudah di-revoke: fetch/XHR gagal jujur BLOB_GONE
  //    (perilaku v2.8 yang gagal di HP). Tanpa revoke: fetch berhasil.
  {
    const f = makeFrame();
    const url = f.sandbox.URL.createObjectURL(new Blob(['x']));
    f.sandbox.URL.revokeObjectURL(url);
    f.run(readCode.replace('blob:https://muse.ai/contoh-uuid', url));
    await waitFor(() => f.bridge.fails.length === 1, 'gagal tanpa hook');
    eq(f.bridge.fails[0], 'BLOB_GONE', 'tanpa hook + revoke = BLOB_GONE');

    const g = makeFrame();
    const bytes = Buffer.from('masih-hidup');
    const url2 = g.sandbox.URL.createObjectURL(new Blob([bytes]));
    g.run(readCode.replace('blob:https://muse.ai/contoh-uuid', url2));
    await waitFor(() => g.bridge.complete === 1, 'fetch berhasil');
    eq(g.bridge.meta[0] && g.bridge.meta[0].source, 'fetch',
      'cadangan fetch dipakai bila blob masih hidup');
    eq(decodeChunks(g.bridge.chunks).equals(bytes), true,
      'isi fetch utuh');
  }

  // 4. Eviksi: lebih dari batas tahanan, yang tertua keluar (NO_HELD_BLOB),
  //    yang terbaru tetap bisa dibaca.
  {
    const f = makeFrame();
    f.run(hookCode);
    const urls = [];
    for (let i = 0; i < 30; i++) {
      urls.push(f.sandbox.URL.createObjectURL(new Blob(['b' + i])));
    }
    f.nativeSend({ type: 'read', token: 'tok-lama', url: urls[0] });
    await waitFor(
      () => f.sent.some((m) => m.type === 'fail' && m.token === 'tok-lama'),
      'blob tereviksi gagal');
    const fail = f.sent.find((m) => m.type === 'fail');
    eq(fail && fail.code, 'NO_HELD_BLOB', 'blob tereviksi NO_HELD_BLOB');
    f.nativeSend({ type: 'read', token: 'tok-baru', url: urls[29] });
    await waitFor(
      () => f.sent.some((m) => m.type === 'complete' && m.token === 'tok-baru'),
      'blob terbaru terbaca');
    ok(true, 'blob terbaru tetap tertahan');
  }

  // 5. Idempoten: suntik hook dua kali tidak membungkus ulang
  //    (satu pemberitahuan klik, bukan dua).
  {
    const f = makeFrame();
    f.run(hookCode);
    f.run(hookCode);
    const url = f.sandbox.URL.createObjectURL(new Blob(['y']));
    f.makeAnchor(url, 'Y.xlsx').click();
    eq(f.sent.filter((m) => m.type === 'click').length, 1,
      'hook dobel tidak menggandakan pemberitahuan klik');
    // Klik nyata di dokumen (capture listener) juga tertangkap.
    const url2 = f.sandbox.URL.createObjectURL(new Blob(['z']));
    f.clickDocument(f.makeAnchor(url2, 'Z.xlsx'));
    const clicks = f.sent.filter((m) => m.type === 'click');
    eq(clicks.length, 2, 'klik dokumen tertangkap capture listener');
    eq(clicks[1] && clicks[1].name, 'Z.xlsx', 'nama klik dokumen terbawa');
  }

  // 6. Potongan 256 KB: berkas 600 KB terkirim utuh per potongan.
  {
    const f = makeFrame();
    f.run(hookCode);
    const bytes = Buffer.alloc(600 * 1024);
    for (let i = 0; i < bytes.length; i++) bytes[i] = i % 251;
    const url = f.sandbox.URL.createObjectURL(new Blob([bytes]));
    f.sandbox.URL.revokeObjectURL(url);
    f.nativeSend({ type: 'read', token: 'tok-besar', url });
    await waitFor(() => f.sent.some((m) => m.type === 'complete'),
      'berkas besar selesai');
    const chunks = f.sent.filter((m) => m.type === 'chunk')
      .map((m) => m.data);
    eq(chunks.length, 3, '600 KB = 3 potongan');
    ok(chunks.every((c) => Buffer.from(c, 'base64').length <= 262144),
      'tiap potongan <= 256 KB');
    eq(decodeChunks(chunks).equals(bytes), true, 'berkas besar utuh');
  }

  // 7. Perintah stop dari aplikasi menghentikan pengiriman potongan.
  {
    const f = makeFrame();
    f.run(hookCode);
    const bytes = Buffer.alloc(2 * 1024 * 1024, 7);
    const url = f.sandbox.URL.createObjectURL(new Blob([bytes]));
    f.nativeSend({ type: 'read', token: 'tok-stop', url });
    f.nativeSend({ type: 'stop', token: 'tok-stop' });
    await sleep(300);
    eq(f.sent.some((m) => m.type === 'complete'), false,
      'stop mencegah complete');
    ok(f.sent.filter((m) => m.type === 'chunk').length < 8,
      'stop menghentikan potongan di tengah jalan');
  }

  console.log('Tes hook Node: ' + passed + ' lulus, ' + failed + ' gagal');
  if (failed > 0) process.exit(1);
})().catch((e) => { console.error(e); process.exit(1); });
