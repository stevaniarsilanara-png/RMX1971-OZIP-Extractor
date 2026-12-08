package com.rmx1971.ozip;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.brotli.dec.BrotliInputStream;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class OzipEngine {

    private static final int BLOCK_SIZE = 4096;
    private static final int BUFFER_SIZE = 1024 * 1024;

    public static void extractRom(
            Context context,
            Uri inputUri,
            Uri outputTree
    ) throws Exception {

        File workDir = new File(context.getCacheDir(), "rmx1971_work");
        deleteRecursive(workDir);

        if (!workDir.mkdirs()) {
            throw new Exception("Tidak bisa membuat folder kerja.");
        }

        Map<String, File> images = new HashMap<>();

        try {
            extractZip(context.getContentResolver(), inputUri, workDir, images);

            File systemBr = new File(workDir, "system.new.dat.br");
            File vendorBr = new File(workDir, "vendor.new.dat.br");
            File systemList = new File(workDir, "system.transfer.list");
            File vendorList = new File(workDir, "vendor.transfer.list");

            if (!systemBr.exists() || !systemList.exists()) {
                throw new Exception("File system ROM tidak lengkap.");
            }

            if (!vendorBr.exists() || !vendorList.exists()) {
                throw new Exception("File vendor ROM tidak lengkap.");
            }

            File systemImg = new File(workDir, "system.img");
            File vendorImg = new File(workDir, "vendor.img");

            convertDatBr(systemBr, systemList, systemImg);
            convertDatBr(vendorBr, vendorList, vendorImg);

            images.put("system.img", systemImg);
            images.put("vendor.img", vendorImg);

            copyImagesToFolder(
                    context.getContentResolver(),
                    outputTree,
                    images
            );

        } finally {
            deleteRecursive(workDir);
        }
    }

    private static void extractZip(
            ContentResolver resolver,
            Uri inputUri,
            File workDir,
            Map<String, File> images
    ) throws Exception {

        InputStream raw = resolver.openInputStream(inputUri);

        if (raw == null) {
            throw new Exception("Tidak bisa membuka file ROM.");
        }

        try (ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;

            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    zip.closeEntry();
                    continue;
                }

                String name = entry.getName();
                String base = name.substring(name.lastIndexOf('/') + 1);

                boolean wanted =
                        base.equals("system.new.dat.br") ||
                        base.equals("vendor.new.dat.br") ||
                        base.equals("system.transfer.list") ||
                        base.equals("vendor.transfer.list") ||
                        base.endsWith(".img");

                if (!wanted) {
                    zip.closeEntry();
                    continue;
                }

                File destination = new File(workDir, base);

                try (FileOutputStream out =
                             new FileOutputStream(destination)) {

                    byte[] buffer = new byte[BUFFER_SIZE];
                    int count;

                    while ((count = zip.read(buffer)) != -1) {
                        out.write(buffer, 0, count);
                    }
                }

                if (base.endsWith(".img")) {
                    String outputName = base;

                    if (name.startsWith("firmware-update/")) {
                        if (!base.equals("dtbo.img")
                                && !base.equals("vbmeta.img")) {
                            outputName = "firmware_" + base;
                        }
                    }

                    images.put(outputName, destination);
                }

                zip.closeEntry();
            }
        }
    }

    private static void convertDatBr(
            File compressedFile,
            File transferList,
            File outputImage
    ) throws Exception {

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        new FileInputStream(transferList),
                        StandardCharsets.UTF_8
                ));
             BrotliInputStream brotli = new BrotliInputStream(
                     new FileInputStream(compressedFile)
             );
             RandomAccessFile output =
                     new RandomAccessFile(outputImage, "rw")) {

            String versionLine = reader.readLine();
String blocksLine = reader.readLine();
String stashEntriesLine = reader.readLine();
String maxStashEntriesLine = reader.readLine();

if (versionLine == null || blocksLine == null ||
        stashEntriesLine == null || maxStashEntriesLine == null) {
    throw new Exception("Transfer list tidak valid.");
}

            int version = Integer.parseInt(versionLine.trim());
            long totalBlocks = Long.parseLong(blocksLine.trim());

            if (version != 4) {
                throw new Exception(
                        "Versi transfer list belum didukung: " + version
                );
            }

            if (totalBlocks <= 0 ||
                    totalBlocks > Long.MAX_VALUE / BLOCK_SIZE) {
                throw new Exception("Ukuran image tidak valid.");
            }

            long imageSize = totalBlocks * BLOCK_SIZE;
            output.setLength(imageSize);

            byte[] buffer = new byte[BUFFER_SIZE];
            String line;

            while ((line = reader.readLine()) != null) {
                line = line.trim();

                if (line.isEmpty()) {
                    continue;
                }

                String[] command = line.split(" ", 2);
                String operation = command[0];

                if (operation.equals("new")) {
                    if (command.length < 2) {
                        throw new Exception("Perintah NEW tidak valid.");
                    }

                    String[] values = command[1].split(",");
                    int rangeCount = Integer.parseInt(values[0]);

                    if (rangeCount <= 0 ||
                            rangeCount % 2 != 0 ||
                            values.length != rangeCount + 1) {
                        throw new Exception("Daftar blok NEW tidak valid.");
                    }

                    for (int i = 1; i < values.length; i += 2) {
                        long start = Long.parseLong(values[i]);
                        long end = Long.parseLong(values[i + 1]);

                        if (start < 0 || end < start ||
                                end > totalBlocks) {
                            throw new Exception("Rentang blok di luar batas.");
                        }

                        long remaining = (end - start) * BLOCK_SIZE;

                        output.seek(start * BLOCK_SIZE);

                        while (remaining > 0) {
                            int wanted = (int) Math.min(
                                    buffer.length,
                                    remaining
                            );

                            int count = brotli.read(
                                    buffer, 0, wanted
                            );

                            if (count == -1) {
                                throw new Exception(
                                        "Data Brotli terpotong atau rusak."
                                );
                            }

                            output.write(buffer, 0, count);
                            remaining -= count;
                        }
                    }

                } else if (operation.equals("zero")
                        || operation.equals("erase")) {
                    // Area ini dibiarkan nol karena image baru
                    // dibuat dengan panjang penuh.
                } else {
                    throw new Exception(
                            "Operasi transfer belum didukung: " + operation
                    );
                }
            }

            int extra = brotli.read(buffer, 0, 1);

            if (extra != -1) {
                throw new Exception(
                        "Ukuran data Brotli lebih besar dari transfer list."
                );
            }
        }
    }

    private static void copyImagesToFolder(
            ContentResolver resolver,
            Uri treeUri,
            Map<String, File> images
    ) throws Exception {

        String documentId =
                DocumentsContract.getTreeDocumentId(treeUri);

        Uri parentUri =
                DocumentsContract.buildDocumentUriUsingTree(
                        treeUri,
                        documentId
                );

        for (Map.Entry<String, File> item : images.entrySet()) {
            String name = item.getKey();
            File source = item.getValue();

            if (!source.exists()) {
                continue;
            }

            Uri outputUri = DocumentsContract.createDocument(
                    resolver,
                    parentUri,
                    "application/octet-stream",
                    name
            );

            if (outputUri == null) {
                throw new Exception(
                        "Gagal membuat file keluaran: " + name
                );
            }

            try (InputStream in = new FileInputStream(source);
                 OutputStream out =
                         resolver.openOutputStream(outputUri, "w")) {

                if (out == null) {
                    throw new Exception(
                            "Tidak bisa menulis file: " + name
                    );
                }

                byte[] buffer = new byte[BUFFER_SIZE];
                int count;

                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                }

                out.flush();
            }
        }
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) {
            return;
        }

        if (file.isDirectory()) {
            File[] children = file.listFiles();

            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }

        file.delete();
    }
}
