import id.multimuse.app.BlobScripts;
import id.multimuse.app.UsageScripts;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Menulis skrip JS persis yang disuntikkan aplikasi (hook + baca) ke
 * berkas, agar bisa diperiksa sintaksnya (node --check) dan diuji
 * fungsional di Node (test/blob-hook-node-test.js).
 *
 * Pemakaian:
 *   javac -d /tmp/mm-test src/id/multimuse/app/Logic.java \
 *       src/id/multimuse/app/BlobScripts.java test/BlobScriptDump.java
 *   java -cp /tmp/mm-test BlobScriptDump /tmp/mm-js
 *   node --check /tmp/mm-js/hook.js
 *   node --check /tmp/mm-js/read.js
 *   node test/blob-hook-node-test.js /tmp/mm-js
 */
public class BlobScriptDump {
    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args.length > 0 ? args[0] : "/tmp/mm-js");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("hook.js"),
                BlobScripts.hookScript(), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("read.js"),
                BlobScripts.readScript("token-contoh-1234",
                        "blob:https://muse.ai/contoh-uuid"),
                StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("usage.js"),
                UsageScripts.scanScript(), StandardCharsets.UTF_8);
        System.out.println("Skrip ditulis ke " + dir);
    }
}
