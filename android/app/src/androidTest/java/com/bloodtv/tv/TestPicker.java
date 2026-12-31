package com.bloodtv.tv;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** A file picker in which the user has already chosen `picked.m3u`. In Java for the same reason as {@link TestFiles}. */
public class TestPicker extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_OK, new Intent().setData(Uri.parse("content://com.bloodtv.tv.test.files/picked.m3u")));
        finish();
    }
}
