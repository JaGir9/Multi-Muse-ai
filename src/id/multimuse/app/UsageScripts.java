package id.multimuse.app;

/**
 * Skrip pemindai persentase usage v3.0.
 *
 * Saat pengguna membuka satu akun, aplikasi sesekali mengevaluasi
 * skrip kecil ini di frame utama muse.ai. Skrip HANYA melihat teks
 * yang sedang tampil (document.body.innerText) dan mengembalikan
 * potongan pendek di sekitar kata kunci "weekly limit" / "batas
 * mingguan" (maks 3 potongan, total dibatasi) — bukan seluruh isi
 * halaman/chat. Parser konservatif {@link Logic#parseWeeklyUsagePercent}
 * di sisi aplikasi yang memutuskan apakah potongan itu benar-benar
 * angka usage mingguan; ragu = tidak disimpan.
 *
 * Skrip ini tidak meminta apa pun ke server, tidak membaca token,
 * cookie, storage, atau isi percakapan di luar potongan kata kunci
 * usage di atas, dan hanya jalan selagi layar akun pengguna terbuka
 * di depan (tidak ada sesi latar belakang).
 */
public final class UsageScripts {

    private UsageScripts() {}

    /** Ekspresi JS yang mengembalikan potongan teks usage atau "". */
    public static String scanScript() {
        return SCAN_SCRIPT;
    }

    private static final String SCAN_SCRIPT = """
            (function(){
            'use strict';
            try{
              if(!document.body){return '';}
              // Gerbang murah: textContent dulu; innerText (yang
              // memaksa layout) hanya bila kata kunci memang ada.
              var gate=(document.body.textContent||'').toLowerCase();
              var keys0=['weekly limit','batas mingguan','weekly usage',
                         'penggunaan mingguan','jatah mingguan',
                         'limit mingguan'];
              var any=false;
              for(var g=0;g<keys0.length;g++){
                if(gate.indexOf(keys0[g])>=0){any=true;break;}
              }
              if(!any){return '';}
              var t=document.body.innerText||'';
              if(!t){return '';}
              var low=t.toLowerCase();
              var keys=['weekly limit','batas mingguan','weekly usage',
                        'penggunaan mingguan','jatah mingguan',
                        'limit mingguan'];
              var out=[];
              var seen=[];
              for(var k=0;k<keys.length&&out.length<3;k++){
                var from=0;
                while(out.length<3){
                  var i=low.indexOf(keys[k],from);
                  if(i<0){break;}
                  from=i+keys[k].length;
                  var dup=false;
                  for(var s=0;s<seen.length;s++){
                    if(Math.abs(seen[s]-i)<200){dup=true;break;}
                  }
                  if(dup){continue;}
                  seen.push(i);
                  var a=Math.max(0,i-240);
                  var b=Math.min(t.length,i+460);
                  out.push(t.slice(a,b));
                }
              }
              return out.join('\\n---\\n').slice(0,2200);
            }catch(e){return '';}
            })();
            """;
}
