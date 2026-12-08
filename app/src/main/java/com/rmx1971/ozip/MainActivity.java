package com.rmx1971.ozip;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {

    private static final int PICK_ROM = 100;
    private static final int PICK_FOLDER = 101;

    private Uri romUri;
    private Uri folderUri;

    private TextView status;
    private TextView romText;
    private TextView folderText;
    private Button startButton;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        createInterface();
    }

    private void createInterface() {

        ScrollView scroll = new ScrollView(this);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 40, 32, 40);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);

        scroll.addView(layout);

        TextView title = new TextView(this);
        title.setText("RMX1971 OZIP Extractor");
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 10, 0, 25);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(
                "Ekstraktor ROM Realme 5 Pro\n" +
                "Model RMX1971EX"
        );
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 0, 0, 30);
        layout.addView(subtitle);

        Button selectRom = new Button(this);
        selectRom.setText("1. PILIH FILE ROM OZIP");
        layout.addView(selectRom);

        romText = new TextView(this);
        romText.setText("ROM: Belum dipilih");
        romText.setPadding(0, 12, 0, 24);
        layout.addView(romText);

        selectRom.setOnClickListener(v -> chooseRom());

        Button selectFolder = new Button(this);
        selectFolder.setText("2. PILIH FOLDER HASIL");
        layout.addView(selectFolder);

        folderText = new TextView(this);
        folderText.setText("Folder: Belum dipilih");
        folderText.setPadding(0, 12, 0, 24);
        layout.addView(folderText);

        selectFolder.setOnClickListener(v -> chooseFolder());

        startButton = new Button(this);
        startButton.setText("3. MULAI EKSTRAKSI");
        layout.addView(startButton);

        startButton.setOnClickListener(v -> startExtraction());

        progress = new ProgressBar(this);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);

        LinearLayout.LayoutParams progressParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        progressParams.setMargins(0, 25, 0, 15);
        layout.addView(progress, progressParams);

        status = new TextView(this);
        status.setText("Status: Siap");
        status.setTextSize(15);
        status.setPadding(0, 20, 0, 10);
        layout.addView(status);

        TextView note = new TextView(this);
        note.setText(
                "\nFile keluaran yang didukung:\n" +
                "• boot.img\n" +
                "• dtbo.img\n" +
                "• vbmeta.img\n" +
                "• system.img\n" +
                "• vendor.img\n\n" +
                "Pastikan ruang penyimpanan mencukupi."
        );
        note.setTextSize(14);
        layout.addView(note);

        setContentView(scroll);
    }

    private void chooseRom() {

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        startActivityForResult(intent, PICK_ROM);
    }

    private void chooseFolder() {

        Intent intent = new Intent(
                Intent.ACTION_OPEN_DOCUMENT_TREE
        );

        startActivityForResult(intent, PICK_FOLDER);
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null) {
            return;
        }

        Uri selectedUri = data.getData();

        if (selectedUri == null) {
            return;
        }

        if (requestCode == PICK_ROM) {

            romUri = selectedUri;

            try {
                getContentResolver().takePersistableUriPermission(
                        romUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                );
            } catch (Exception ignored) {
            }

            romText.setText(
                    "ROM dipilih:\n" + romUri.getLastPathSegment()
            );

            status.setText("Status: ROM siap diproses");

        } else if (requestCode == PICK_FOLDER) {

            folderUri = selectedUri;

            try {
                getContentResolver().takePersistableUriPermission(
                        folderUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION |
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                );
            } catch (Exception ignored) {
            }

            folderText.setText(
                    "Folder dipilih:\n" + folderUri
            );

            status.setText("Status: Folder keluaran siap");
        }
    }

    private void startExtraction() {

        if (romUri == null) {
            status.setText("Pilih file ROM OZIP terlebih dahulu.");
            return;
        }

        if (folderUri == null) {
            status.setText("Pilih folder hasil terlebih dahulu.");
            return;
        }

        startButton.setEnabled(false);
        progress.setVisibility(View.VISIBLE);
        status.setText(
                "Status: Memulai ekstraksi ROM...\n" +
                "Jangan tutup aplikasi."
        );

        new Thread(() -> {

            try {

                OzipEngine.extractRom(
                        MainActivity.this,
                        romUri,
                        folderUri
                );

                runOnUiThread(() -> {
                    status.setText(
                            "SELESAI!\n\n" +
                            "Proses ekstraksi berhasil.\n" +
                            "Periksa folder hasil."
                    );

                    progress.setVisibility(View.GONE);
                    startButton.setEnabled(true);
                });

            } catch (Exception e) {

                String error = e.getMessage();

                runOnUiThread(() -> {
                    status.setText(
                            "EKSTRAKSI GAGAL:\n" +
                            (error == null ? "Kesalahan tidak diketahui" : error)
                    );

                    progress.setVisibility(View.GONE);
                    startButton.setEnabled(true);
                });
            }

        }).start();
    }
}
