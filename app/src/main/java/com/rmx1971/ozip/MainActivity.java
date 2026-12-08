
package com.rmx1971.ozip;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int PICK_OZIP = 10;
    private static final int PICK_OUT = 11;

    private Uri inputUri, outputUri;
    private TextView status;
    private ProgressBar progress;
    private Button start;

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

        start = new Button(this);
        start.setText("3. Mulai Dekripsi OZIP");
        start.setOnClickListener(v -> startExtract());
        root.addView(start);

        progress = new ProgressBar(
            this, null,
            android.R.attr.progressBarStyleHorizontal
        );
        progress.setMax(100);
        root.addView(progress);

        status = new TextView(this);
        status.setText("Pilih file OZIP terlebih dahulu.");
        root.addView(status);

        TextView warning = new TextView(this);
        warning.setText(
            "Versi pengembangan: mendukung OZIP mandiri " +
            "OPPOENCRYPT! untuk pengujian."
        );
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

        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        i.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

        startActivityForResult(i, request);
    }

    @Override
    protected void onActivityResult(
        int request, int result, Intent data
    ) {
        super.onActivityResult(request, result, data);

        if (result != RESULT_OK || data == null) return;

        Uri uri = data.getData();
        if (uri == null) return;

        try {
            getContentResolver().takePersistableUriPermission(
                uri,
                data.getFlags() &
                (Intent.FLAG_GRANT_READ_URI_PERMISSION |
                 Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            );
        } catch (Exception ignored) {}

        if (request == PICK_OZIP) {
            inputUri = uri;
            status.setText("File OZIP sudah dipilih.");
        } else if (request == PICK_OUT) {
            outputUri = uri;
            status.setText("Folder keluaran sudah dipilih.");
        }
    }

    private void startExtract() {

        if (inputUri == null || outputUri == null) {
            status.setText(
                "Pilih file OZIP dan folder keluaran dahulu."
            );
            return;
        }

        start.setEnabled(false);
        progress.setIndeterminate(true);
        status.setText("Memulai dekripsi OZIP...");

        worker.execute(() -> {
            Uri resultUri = null;

            try {
                resultUri = DocumentsContract.createDocument(
                    getContentResolver(),
                    outputUri,
                    "application/zip",
                    "RMX1971_decrypted.zip"
                );

                if (resultUri == null) {
                    throw new Exception(
                        "Tidak bisa membuat file ZIP di folder tujuan."
                    );
                }

                String message = OzipEngine.decryptToZip(
                    getContentResolver(),
                    inputUri,
                    resultUri
                );

                runOnUiThread(() -> {
                    progress.setIndeterminate(false);
                    progress.setProgress(100);
                    status.setText(
                        message + "\nHasil: RMX1971_decrypted.zip"
                    );
                    start.setEnabled(true);
                });

            } catch (Exception e) {

                if (resultUri != null) {
                    try {
                        Uri parentDocumentUri =
    DocumentsContract.buildDocumentUriUsingTree(
        outputUri,
        DocumentsContract.getTreeDocumentId(outputUri)
    );

resultUri = DocumentsContract.createDocument(
    getContentResolver(),
    parentDocumentUri,
    "application/zip",
    "RMX1971_decrypted.zip"
);

                String error = e.getMessage();
                if (error == null) error = "Kesalahan tidak diketahui.";

                final String finalError = error;

                runOnUiThread(() -> {
                    progress.setIndeterminate(false);
                    status.setText("GAGAL: " + finalError);
                    start.setEnabled(true);
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }
}
