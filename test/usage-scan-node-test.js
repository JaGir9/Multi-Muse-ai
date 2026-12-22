// Tes fungsional skrip pemindai usage v3.0 persis yang disuntikkan
// aplikasi (ditulis BlobScriptDump ke usage.js).
//
// Pemakaian:
//   java -cp /tmp/mm-test BlobScriptDump /tmp/mm-js
//   node --check /tmp/mm-js/usage.js
//   node test/usage-scan-node-test.js /tmp/mm-js
'use strict';
const fs = require('fs');
const path = require('path');

const dir = process.argv[2] || '/tmp/mm-js';
const script = fs.readFileSync(path.join(dir, 'usage.js'), 'utf8');

let passed = 0;
let failed = 0;
function eq(actual, expected, name) {
  if (actual === expected) { passed++; }
  else {
    failed++;
    console.log('GAGAL ' + name + ': dapat=' + JSON.stringify(actual)
      + ' harap=' + JSON.stringify(expected));
  }
}
function scan(innerText) {
  global.document = { body: { innerText, textContent: innerText } };
  // Skrip adalah ekspresi IIFE yang mengembalikan string.
  return eval(script);
}

// Halaman Usage: potongan memuat weekly + additional tokens.
const usagePage = 'Settings\nGeneral\nUsage\nFree plan\nWeekly limit\n'
  + '34% used\nResets Dec 22\nAdditional tokens\n0% used\n1B tokens left';
const snippet = scan(usagePage);
eq(snippet.includes('Weekly limit'), true, 'potongan memuat weekly limit');
eq(snippet.includes('34% used'), true, 'potongan memuat persen weekly');
eq(snippet.length <= 2200, true, 'potongan dibatasi panjangnya');

// Chat biasa tanpa kata kunci usage: tidak ada yang dikirim.
eq(scan('Halo, diskon 50% dan baterai 80%'), '',
  'chat tanpa kata kunci kosong');
eq(scan(''), '', 'halaman kosong');
global.document = {};
eq(eval(script), '', 'tanpa body aman');

// Bahasa Indonesia.
const idSnippet = scan('Pengaturan Penggunaan Batas mingguan '
  + '47% terpakai Diatur ulang 22 Des');
eq(idSnippet.includes('47% terpakai'), true, 'potongan Indonesia');

// Isi chat panjang di luar potongan tidak ikut terkirim.
const longChat = 'x'.repeat(5000) + ' Weekly limit 12% used Resets Dec 22 '
  + 'y'.repeat(5000);
const longSnippet = scan(longChat);
eq(longSnippet.includes('12% used'), true, 'potongan dari halaman panjang');
eq(longSnippet.length < 1000, true, 'isi chat jauh tidak ikut terkirim');

console.log('Tes pemindai usage Node: ' + passed + ' lulus, '
  + failed + ' gagal');
if (failed > 0) process.exit(1);
