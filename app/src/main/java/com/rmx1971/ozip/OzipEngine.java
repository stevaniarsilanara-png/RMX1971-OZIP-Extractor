
package com.rmx1971.ozip;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.brotli.dec.BrotliInputStream;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.Enumeration;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public class OzipEngine {

    private static final int BLOCK_SIZE = 4096;
    private static final int BUFFER_SIZE = 1024 * 1024;
    private static final long OZIP_DATA_OFFSET = 0x1050L;

    private static final String AES_KEY =
            "1C4C1EA3A12531AE491B21BB31613C11";

    public static void extractRom(
            Context context,
            Uri inputUri,
            Uri outputTree
    ) throws Exception {

        File workDir = new File(
                context.getCacheDir(), "rmx1971_work"
        );

        deleteRecursive(workDir);

        if (!workDir.mkdirs()) {
            throw new Exception("Gagal membuat folder kerja.");
        }

        try {
            File encrypted = new File(workDir, "input.ozip");
            File decrypted = new File(workDir, "decrypted.zip");

            copyUriToFile(
                    context.getContentResolver(),
                    inputUri,
                    encrypted
            );

            decryptOzip(encrypted, decrypted);

            Map<String, File> images = new LinkedHashMap<>();

            extractZip(decrypted, workDir, images);

            File systemBr = new File(workDir, "system.new.dat.br");
            File vendorBr = new File(workDir, "vendor.new.dat.br");

            File systemList =
                    new File(workDir, "system.transfer.list");

            File vendorList =
                    new File(workDir, "vendor.transfer.list");

            if (!systemBr.isFile() || !systemList.isFile()) {
                throw new Exception(
                        "system.new.dat.br atau transfer list tidak ditemukan."
                );
            }

            if (!vendorBr.isFile() || !vendorList.isFile()) {
                throw new Exception(
                        "vendor.new.dat.br atau transfer list tidak ditemukan."
                );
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

    private static void copyUriToFile(
            ContentResolver resolver,
            Uri uri,
            File destination
    ) throws Exception {

        InputStream in = resolver.openInputStream(uri);

        if (in == null) {
            throw new Exception("Tidak bisa membaca file OZIP.");
        }

        try (InputStream input = in;
             FileOutputStream out =
                     new FileOutputStream(destination)) {

            byte[] buffer = new byte[BUFFER_SIZE];
            int count;

            while ((count = input.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
    }

    private static void decryptOzip(
            File input,
            File output
    ) throws Exception {

        try (RandomAccessFile file =
                     new RandomAccessFile(input, "r");
             FileOutputStream out =
                     new FileOutputStream(output)) {

            byte[] magic = new byte[12];
            file.readFully(magic);

            if (!Arrays.equals(
                    magic,
                    "OPPOENCRYPT!".getBytes(StandardCharsets.US_ASCII)
            )) {
                throw new Exception(
                        "Header bukan OPPOENCRYPT! Format OZIP tidak dikenal."
                );
            }

            if (file.length() <= OZIP_DATA_OFFSET) {
                throw new Exception("File OZIP terlalu kecil.");
            }

            byte[] key = hexToBytes(AES_KEY);

            Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");

            cipher.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(key, "AES")
            );

            file.seek(OZIP_DATA_OFFSET);

            byte[] encryptedBlock = new byte[16];
            byte[] plainBlock;
            byte[] buffer = new byte[0x4000];

            while (file.getFilePointer() < file.length()) {

                int first = file.read(encryptedBlock);

                if (first == -1) {
                    break;
                }

                if (first != 16) {
                    throw new Exception(
                            "Blok AES OZIP tidak lengkap."
                    );
                }

                plainBlock = cipher.doFinal(encryptedBlock);

                out.write(plainBlock);

                int count = file.read(buffer);

                if (count > 0) {
                    out.write(buffer, 0, count);
                }
            }
        }

        try (FileInputStream in = new FileInputStream(output)) {
            byte[] signature = new byte[4];

            if (in.read(signature) != 4 ||
                    signature[0] != 'P' ||
                    signature[1] != 'K') {

                output.delete();

                throw new Exception(
                        "Dekripsi gagal. ZIP signature tidak valid. " +
                        "Periksa kunci AES atau format OZIP."
                );
            }
        }
    }

    private static byte[] hexToBytes(String hex) {

        byte[] result = new byte[hex.length() / 2];

        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(
                    hex.substring(i * 2, i * 2 + 2), 16
            );
        }

        return result;
    }

    private static void extractZip(
            File zipFile,
            File workDir,
            Map<String, File> images
    ) throws Exception {

        try (ZipFile zip = new ZipFile(zipFile)) {

            Enumeration<? extends ZipEntry> entries =
                    zip.entries();

            while (entries.hasMoreElements()) {

                ZipEntry entry = entries.nextElement();

                if (entry.isDirectory()) {
                    continue;
                }

                String name = entry.getName();

                String base = name.substring(
                        name.lastIndexOf('/') + 1
                );

                boolean wanted =
                        base.equals("system.new.dat.br") ||
                        base.equals("vendor.new.dat.br") ||
                        base.equals("system.transfer.list") ||
                        base.equals("vendor.transfer.list") ||
                        base.endsWith(".img");

                if (!wanted) {
                    continue;
                }

                File destination = new File(workDir, base);

                try (InputStream in = zip.getInputStream(entry);
                     FileOutputStream out =
                             new FileOutputStream(destination)) {

                    byte[] buffer = new byte[BUFFER_SIZE];
                    int count;

                    while ((count = in.read(buffer)) != -1) {
                        out.write(buffer, 0, count);
                    }
                }

                if (base.endsWith(".img")) {

                    String outputName = base;

                    if (name.startsWith("firmware-update/") &&
                            !base.equals("dtbo.img") &&
                            !base.equals("vbmeta.img")) {

                        outputName = "firmware_" + base;
                    }

                    images.put(outputName, destination);
                }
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
             BrotliInputStream brotli =
                     new BrotliInputStream(
                             new FileInputStream(compressedFile)
                     );
             RandomAccessFile output =
                     new RandomAccessFile(outputImage, "rw")) {

            String versionLine = reader.readLine();
            String blocksLine = reader.readLine();

            if (versionLine == null || blocksLine == null) {
                throw new Exception("Transfer list tidak lengkap.");
            }

            int version = Integer.parseInt(versionLine.trim());
            long totalBlocks = Long.parseLong(blocksLine.trim());

            if (version != 4 || totalBlocks <= 0 ||
                    totalBlocks > Long.MAX_VALUE / BLOCK_SIZE) {

                throw new Exception(
                        "Versi atau ukuran transfer list tidak valid."
                );
            }

            output.setLength(totalBlocks * BLOCK_SIZE);

            reader.readLine();
            reader.readLine();

            byte[] buffer = new byte[BUFFER_SIZE];
            String line;

            while ((line = reader.readLine()) != null) {

                line = line.trim();

                if (line.isEmpty()) {
                    continue;
                }

                String[] command = line.split("\\s+", 2);
                String operation = command[0];

                if (operation.equals("new")) {

                    if (command.length != 2) {
                        throw new Exception("Perintah NEW tidak valid.");
                    }

                    String[] values = command[1].split(",");

                    int rangeCount = Integer.parseInt(values[0]);

                    if (rangeCount <= 0 ||
                            rangeCount % 2 != 0 ||
                            values.length != rangeCount + 1) {

                        throw new Exception("Rentang NEW tidak valid.");
                    }

                    for (int i = 1; i < values.length; i += 2) {

                        long start = Long.parseLong(values[i]);
                        long end = Long.parseLong(values[i + 1]);

                        if (start < 0 || end <= start ||
                                end > totalBlocks) {

                            throw new Exception(
                                    "Rentang blok melewati batas image."
                            );
                        }

                        long remaining =
                                (end - start) * BLOCK_SIZE;

                        output.seek(start * BLOCK_SIZE);

                        while (remaining > 0) {

                            int wanted = (int) Math.min(
                                    buffer.length, remaining
                            );

                            int count = brotli.read(
                                    buffer, 0, wanted
                            );

                            if (count == -1) {
                                throw new Exception(
                                        "Data Brotli terpotong."
                                );
                            }

                            output.write(buffer, 0, count);
                            remaining -= count;
                        }
                    }

                } else if (
                        operation.equals("zero") ||
                        operation.equals("erase")
                ) {
                    // Area sudah bernilai nol.

                } else {
                    throw new Exception(
                            "Operasi transfer belum didukung: " +
                            operation
                    );
                }
            }

            if (brotli.read() != -1) {
                throw new Exception(
                        "Data Brotli lebih besar dari transfer list."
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

            if (!source.isFile()) {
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
                        "Gagal membuat file: " + name
                );
            }

            try (InputStream in = new FileInputStream(source);
                 OutputStream out =
                         resolver.openOutputStream(outputUri, "w")) {

                if (out == null) {
                    throw new Exception(
                            "Gagal menulis file: " + name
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
