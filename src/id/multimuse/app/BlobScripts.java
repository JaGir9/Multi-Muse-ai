package id.multimuse.app;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Skrip JavaScript untuk unduhan blob v2.9.
 *
 * Masalah v2.8: blob dibaca SETELAH DownloadListener berbunyi. Situs
 * dapat me-revoke blob URL secara sinkron tepat setelah a.click()
 * (sebelum fetch sempat jalan), atau membuat blob di iframe sehingga
 * fetch dari frame utama ditolak. Keduanya membuat fetch/XHR menemukan
 * blob yang sudah mati.
 *
 * Perbaikan v2.9: {@link #hookScript()} dipasang SEBELUM halaman membuat
 * blob (AndroidX WebKit document-start script, hanya origin muse.ai
 * dan subdomain-nya, termasuk subframe; cadangan suntikan
 * onPageStarted/onPageFinished di frame utama). Hook membungkus
 * URL.createObjectURL / URL.revokeObjectURL untuk MENAHAN referensi
 * Blob di map URL->Blob: revoke oleh situs tidak membunuh Blob yang
 * kita pegang. Perilaku situs tidak diubah — fungsi asli tetap
 * dipanggil dan URL asli tetap dikembalikan. Tahanan dibatasi
 * {@link Logic#MAX_HELD_BLOBS} entri + TTL {@link Logic#HELD_BLOB_TTL_MS}
 * (model murninya {@link Logic.HeldBlobs}, diuji di JVM; skrip ini
 * mencerminkannya dan diuji di Node, lihat test/blob-hook-node-test.js).
 *
 * Keamanan: hook TIDAK mengirim isi berkas ke aplikasi hanya karena
 * blob dibuat/diklik. Ia hanya memberi tahu aplikasi bahwa sebuah klik
 * unduh blob terjadi (URL blob + atribut download, tanpa isi), agar
 * aplikasi tahu frame asal dan nama berkas asli. Isi berkas baru dibaca
 * setelah DownloadListener berbunyi (pengguna benar-benar mengklik
 * unduh) dan aplikasi memintanya dengan token acak untuk URL blob
 * persis yang diklik; potongan 256 KB dikirim bertoken itu saja.
 * Hook tidak membaca token/cookie/isi chat/halaman.
 */
public final class BlobScripts {

    private BlobScripts() {}

    /** Origin yang boleh menerima hook + kanal pesan (muse.ai saja). */
    public static Set<String> allowedOrigins() {
        return new LinkedHashSet<>(Logic.museOriginRules());
    }

    /** Nama objek JS kanal pesan frame->aplikasi (addWebMessageListener). */
    public static final String MESSAGE_OBJECT = "MultiMuseBlob";
    /** Nama JavascriptInterface lama (jalur frame utama, bertoken). */
    public static final String BRIDGE_OBJECT = "MultiMuseDownload";

    /**
     * Skrip hook persis yang disuntikkan (document-start / cadangan).
     * Idempoten: suntikan kedua di dokumen yang sama tidak membungkus
     * ulang fungsi apa pun.
     */
    public static String hookScript() {
        return HOOK_TEMPLATE
                .replace("__MAX_HELD__", String.valueOf(Logic.MAX_HELD_BLOBS))
                .replace("__TTL_MS__", String.valueOf(Logic.HELD_BLOB_TTL_MS))
                .replace("__CHUNK__", String.valueOf(Logic.BLOB_CHUNK_BYTES));
    }

    /**
     * Skrip baca jalur frame utama (evaluateJavascript) untuk blob yang
     * baru pengguna klik. Bila hook terpasang, memakai salinan tertahan
     * hook; bila tidak, fetch lalu XHR seperti v2.8. Token acak per
     * unduhan; bridge hanya menerima potongan bertoken itu.
     */
    public static String readScript(String token, String blobUrl) {
        return READ_TEMPLATE
                .replace("__TOKEN_JSON__", quoteJson(token))
                .replace("__URL_JSON__", quoteJson(blobUrl))
                .replace("__CHUNK__", String.valueOf(Logic.BLOB_CHUNK_BYTES));
    }

    /** Kutip string sebagai literal JS/JSON yang aman (tanpa Android). */
    static String quoteJson(String value) {
        String v = value == null ? "" : value;
        StringBuilder sb = new StringBuilder(v.length() + 2);
        sb.append('"');
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.append('"').toString();
    }

    private static final String HOOK_TEMPLATE = """
            (function(){
            'use strict';
            if(window.__mmBlobHook&&window.__mmBlobHook.read){return;}
            var MAX_HELD=__MAX_HELD__;
            var TTL_MS=__TTL_MS__;
            var CHUNK=__CHUNK__;
            var held=new Map();
            var frameId='f'+Math.random().toString(36).slice(2)
                    +Date.now().toString(36);
            var lastClick={url:'',name:'',at:0};
            var activeReads={};
            function prune(now){
              held.forEach(function(e,u){
                if(now-e.at>TTL_MS){held.delete(u);}
              });
            }
            function hold(url,blob){
              try{
                var now=Date.now();
                prune(now);
                held.delete(url);
                held.set(url,{blob:blob,
                  size:(blob&&blob.size)||0,
                  type:(blob&&blob.type)||'',at:now,revoked:false});
                while(held.size>MAX_HELD){
                  held.delete(held.keys().next().value);
                }
              }catch(e){}
            }
            function send(obj){
              try{
                obj.frame=frameId;
                if(window.MultiMuseBlob&&window.MultiMuseBlob.postMessage){
                  window.MultiMuseBlob.postMessage(JSON.stringify(obj));
                }
              }catch(e){}
            }
            function noteClick(a){
              try{
                if(!a){return;}
                var href='';
                try{href=a.href||'';}catch(e){}
                if(!href||href.indexOf('blob:')!==0){return;}
                var name='';
                try{
                  name=a.getAttribute?(a.getAttribute('download')||''):'';
                }catch(e){}
                var now=Date.now();
                if(lastClick.url===href&&now-lastClick.at<1500){
                  lastClick.name=name||lastClick.name;
                  lastClick.at=now;
                  return;
                }
                lastClick={url:href,name:name,at:now};
                send({type:'click',url:href,name:name});
              }catch(e){}
            }
            try{
              var origCreate=URL.createObjectURL;
              var origRevoke=URL.revokeObjectURL;
              if(typeof origCreate==='function'){
                URL.createObjectURL=function(obj){
                  var u=origCreate.apply(URL,arguments);
                  try{
                    if(obj&&typeof obj==='object'
                        &&typeof obj.size==='number'
                        &&typeof obj.slice==='function'){
                      hold(u,obj);
                    }
                  }catch(e){}
                  return u;
                };
              }
              if(typeof origRevoke==='function'){
                URL.revokeObjectURL=function(u){
                  try{
                    var e=held.get(u);
                    if(e){e.revoked=true;}
                  }catch(err){}
                  return origRevoke.apply(URL,arguments);
                };
              }
            }catch(e){}
            try{
              document.addEventListener('click',function(ev){
                try{
                  var t=ev&&ev.target;
                  var a=null;
                  if(t&&t.closest){a=t.closest('a[href]');}
                  else if(t&&t.tagName==='A'){a=t;}
                  if(a){noteClick(a);}
                }catch(e){}
              },true);
            }catch(e){}
            try{
              var proto=window.HTMLAnchorElement
                      &&HTMLAnchorElement.prototype;
              if(proto&&typeof proto.click==='function'){
                var origClick=proto.click;
                proto.click=function(){
                  noteClick(this);
                  return origClick.apply(this,arguments);
                };
              }
            }catch(e){}
            function sliceBuffer(part){
              if(part.arrayBuffer){return part.arrayBuffer();}
              return new Promise(function(res,rej){
                var fr=new FileReader();
                fr.onload=function(){res(fr.result);};
                fr.onerror=function(){
                  rej(fr.error||new Error('filereader'));
                };
                fr.readAsArrayBuffer(part);
              });
            }
            function emitBridge(kind,token,payload){
              try{
                var b=window.MultiMuseDownload;
                if(!b){return false;}
                if(kind==='meta'){
                  return !!b.meta(token,payload.size,payload.mime,
                          payload.name,payload.source);
                }
                if(kind==='chunk'){return !!b.chunk(token,payload.data);}
                if(kind==='complete'){b.complete(token);return true;}
                if(kind==='fail'){b.fail(token,payload.code);return true;}
              }catch(e){}
              return false;
            }
            function emitMsg(kind,token,payload){
              var o={type:kind,token:token};
              for(var k in payload){o[k]=payload[k];}
              send(o);
              return true;
            }
            function read(token,url,transport){
              var emit=(transport==='msg')?emitMsg:emitBridge;
              var source=(transport==='msg')?'held-frame':'held';
              activeReads[token]=true;
              function stopped(){return !activeReads[token];}
              function finish(){delete activeReads[token];}
              (async function(){
                var blob=null;
                var entry=null;
                try{
                  prune(Date.now());
                  entry=held.get(url)||null;
                }catch(e){}
                if(entry&&entry.blob){
                  blob=entry.blob;
                }else if(transport==='msg'){
                  emit('fail',token,{code:'NO_HELD_BLOB'});
                  finish();
                  return;
                }else{
                  try{
                    var r=await fetch(url);
                    if(!r.ok){throw new Error('http');}
                    blob=await r.blob();
                    source='fetch';
                  }catch(e1){
                    try{
                      blob=await new Promise(function(res,rej){
                        var x=new XMLHttpRequest();
                        x.open('GET',url);
                        x.responseType='blob';
                        x.onload=function(){
                          if(x.response){res(x.response);}
                          else{rej(new Error('xhr-empty'));}
                        };
                        x.onerror=function(){rej(new Error('xhr'));};
                        x.send();
                      });
                      source='xhr';
                    }catch(e2){
                      emit('fail',token,{code:'BLOB_GONE'});
                      finish();
                      return;
                    }
                  }
                }
                try{
                  var name=(lastClick.url===url)?lastClick.name:'';
                  if(!emit('meta',token,{size:blob.size,
                      mime:blob.type||'',name:name,source:source})){
                    finish();
                    return;
                  }
                  for(var o=0;o<blob.size;o+=CHUNK){
                    if(stopped()){finish();return;}
                    var buf=await sliceBuffer(blob.slice(o,o+CHUNK));
                    var bytes=new Uint8Array(buf);
                    var bin='';
                    for(var i=0;i<bytes.length;i+=32768){
                      bin+=String.fromCharCode.apply(null,
                              bytes.subarray(i,i+32768));
                    }
                    if(!emit('chunk',token,{data:btoa(bin)})){
                      finish();
                      return;
                    }
                  }
                  if(!stopped()){emit('complete',token,{});}
                }catch(e){
                  try{emit('fail',token,{code:'BLOB_GONE'});}catch(err){}
                }
                finish();
              })();
            }
            function onNative(ev){
              try{
                var data=ev&&ev.data;
                if(typeof data==='string'){data=JSON.parse(data);}
                if(!data){return;}
                if(data.type==='read'&&data.token&&data.url){
                  read(String(data.token),String(data.url),'msg');
                }else if(data.type==='stop'&&data.token){
                  delete activeReads[String(data.token)];
                }
              }catch(e){}
            }
            try{
              if(window.MultiMuseBlob){
                if(window.MultiMuseBlob.addEventListener){
                  window.MultiMuseBlob.addEventListener(
                          'message',onNative);
                }else{
                  window.MultiMuseBlob.onmessage=onNative;
                }
              }
            }catch(e){}
            try{
              Object.defineProperty(window,'__mmBlobHook',{
                value:{read:read,version:2},
                writable:false,configurable:false,enumerable:false});
            }catch(e){
              window.__mmBlobHook={read:read,version:2};
            }
            send({type:'ready'});
            try{
              document.addEventListener('DOMContentLoaded',function(){
                send({type:'ready'});
              });
            }catch(e){}
            })();
            """;

    private static final String READ_TEMPLATE = """
            (function(){
            'use strict';
            var token=__TOKEN_JSON__;
            var url=__URL_JSON__;
            var CHUNK=__CHUNK__;
            try{
              if(window.__mmBlobHook&&window.__mmBlobHook.read){
                window.__mmBlobHook.read(token,url,'bridge');
                return;
              }
            }catch(e){}
            function fail(code){
              try{window.MultiMuseDownload.fail(token,code);}catch(e){}
            }
            function sliceBuffer(part){
              if(part.arrayBuffer){return part.arrayBuffer();}
              return new Promise(function(res,rej){
                var fr=new FileReader();
                fr.onload=function(){res(fr.result);};
                fr.onerror=function(){
                  rej(fr.error||new Error('filereader'));
                };
                fr.readAsArrayBuffer(part);
              });
            }
            (async function(){
              var blob=null;
              var source='fetch';
              try{
                var r=await fetch(url);
                if(!r.ok){throw new Error('http');}
                blob=await r.blob();
              }catch(e1){
                try{
                  blob=await new Promise(function(res,rej){
                    var x=new XMLHttpRequest();
                    x.open('GET',url);
                    x.responseType='blob';
                    x.onload=function(){
                      if(x.response){res(x.response);}
                      else{rej(new Error('xhr-empty'));}
                    };
                    x.onerror=function(){rej(new Error('xhr'));};
                    x.send();
                  });
                  source='xhr';
                }catch(e2){
                  fail('BLOB_GONE');
                  return;
                }
              }
              try{
                if(!window.MultiMuseDownload.meta(token,blob.size,
                    blob.type||'','',source)){
                  return;
                }
                for(var o=0;o<blob.size;o+=CHUNK){
                  var buf=await sliceBuffer(blob.slice(o,o+CHUNK));
                  var bytes=new Uint8Array(buf);
                  var bin='';
                  for(var i=0;i<bytes.length;i+=32768){
                    bin+=String.fromCharCode.apply(null,
                            bytes.subarray(i,i+32768));
                  }
                  if(!window.MultiMuseDownload.chunk(token,btoa(bin))){
                    return;
                  }
                }
                window.MultiMuseDownload.complete(token);
              }catch(e){
                fail('BLOB_GONE');
              }
            })();
            })();
            """;
}
