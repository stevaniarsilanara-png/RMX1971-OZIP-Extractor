
package com.rmx1971.ozip;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_OZIP = 10;
    private static final int PICK_OUT = 11;
    private Uri inputUri, outputUri;
    private TextView status;
    private ProgressBar progress;
    private final ExecutorService worker =
        Executors.newSingleThreadExecutor();

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(24, 28, 24, 24);

        TextView title = new TextView(this);
        title.setText("RMX1971 OZIP Extractor");
        title.setTextSize(22);
        root.addView(title);

        Button choose = new Button(this);
        choose.setText("1. Pilih file OZIP");
        choose.setOnClickListener(v -> pick(PICK_OZIP));
        root.addView(choose);

        Button folder = new Button(this);
        folder.setText("2. Pilih folder keluaran");
        folder.setOnClickListener(v -> pick(PICK_OUT));
        root.addView(folder);

        Button start = new Button(this);
        start.setText("3. Mulai ekstrak");
        start.setOnClickListener(v -> startExtract());
        root.addView(start);

        progress = new ProgressBar(this, null,
            android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress);

        status = new TextView(this);
        status.setText("Pilih file OZIP terlebih dahulu.");
        root.addView(status);

        TextView warning = new TextView(this);
        warning.setText("Versi Alpha. Belum mendukung konversi DAT.BR ke IMG.");
        root.addView(warning);

        setContentView(root);
    }

    private void pick(int request) {
        Intent i = new Intent(
            request == PICK_OZIP ?
            Intent.ACTION_OPEN_DOCUMENT :
            Intent.ACTION_OPEN_DOCUMENT_TREE
        );
        if (request == PICK_OZIP) {
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
        }
        startActivityForResult(i, request);
    }

    @Override
    protected void onActivityResult(int r, int c, Intent d) {
        super.onActivityResult(r, c, d);
        if (c != RESULT_OK || d == null) return;

        if (r == PICK_OZIP) {
            inputUri = d.getData();
            status.setText("File OZIP dipilih.");
        } else if (r == PICK_OUT) {
            outputUri = d.getData();
            getContentResolver().takePersistableUriPermission(
                outputUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION |
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            );
            status.setText("Folder keluaran dipilih.");
        }
    }

    private void startExtract() {
        if (inputUri == null || outputUri == null) {
            status.setText("Pilih file OZIP dan folder keluaran.");
            return;
        }
        status.setText("Menyiapkan ekstraksi...");
        worker.execute(() -> {
            runOnUiThread(() ->
                status.setText("Mesin ekstraksi akan dijalankan."));
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }
}
