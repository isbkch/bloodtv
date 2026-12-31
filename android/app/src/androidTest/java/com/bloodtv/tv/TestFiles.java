package com.bloodtv.tv;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Another app's files. `insert` writes one, `delete` unplugs the drive, and `slow…` takes a second to read. Java, because it runs in the test APK's own
 * process, and that APK doesn't carry Kotlin's library.
 */
public class TestFiles extends ContentProvider {
    private File file(Uri uri) {
        return new File(getContext().getCacheDir(), uri.getLastPathSegment());
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        try {
            Files.write(file(uri).toPath(), values.getAsString("text").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return uri;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return file(uri).delete() ? 1 : 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!uri.getLastPathSegment().startsWith("slow")) {
            return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
        }
        return openPipeHelper(uri, mode, null, null, (out, from, type, options, none) -> {
            try (OutputStream to = new ParcelFileDescriptor.AutoCloseOutputStream(out)) {
                Thread.sleep(1000);
                Files.copy(file(from).toPath(), to);
            } catch (IOException | InterruptedException e) {
                // The reader left.
            }
        });
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        MatrixCursor cursor = new MatrixCursor(new String[] {OpenableColumns.DISPLAY_NAME});
        cursor.addRow(new Object[] {uri.getLastPathSegment()});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "application/octet-stream";
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
