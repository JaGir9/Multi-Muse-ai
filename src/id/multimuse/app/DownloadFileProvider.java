package id.multimuse.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Provider berkas sederhana untuk Android 9 ke bawah (tanpa AndroidX):
 * memberi content:// uri untuk berkas di Download/Multi Muse agar bisa
 * dibuka aplikasi lain / installer APK dengan izin baca sementara.
 * Hanya melayani berkas tepat di dalam folder itu (anti path-traversal).
 * Di Android 10+ unduhan memakai MediaStore, provider ini tidak dipakai.
 */
public class DownloadFileProvider extends ContentProvider {

    public static final String AUTHORITY = "id.multimuse.app.files";

    public static Uri uriFor(String fileName) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(fileName)
                .build();
    }

    /** Berkas untuk nama sederhana di Download/Multi Muse; null bila tidak aman. */
    public static File fileFor(String fileName) {
        String clean = Logic.sanitizeFileName(fileName);
        if (clean.isEmpty() || !clean.equals(fileName)) return null;
        File dir = new File(
                Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS),
                "Multi Muse");
        File file = new File(dir, clean);
        try {
            String dirPath = dir.getCanonicalPath();
            String filePath = file.getCanonicalPath();
            if (!filePath.startsWith(dirPath + File.separator)) return null;
        } catch (Exception e) {
            return null;
        }
        return file;
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        File file = name == null ? null : fileFor(name);
        if (file == null || !file.exists()) {
            throw new FileNotFoundException("Berkas tidak ditemukan.");
        }
        return file;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        if (mode != null && mode.contains("w")) {
            throw new FileNotFoundException("Hanya baca.");
        }
        return ParcelFileDescriptor.open(resolve(uri),
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        return Logic.mimeForFileName(name == null ? "" : name);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        MatrixCursor cursor = new MatrixCursor(new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        try {
            File file = resolve(uri);
            cursor.addRow(new Object[]{file.getName(), file.length()});
        } catch (Exception ignored) {
        }
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        return 0;
    }
}
