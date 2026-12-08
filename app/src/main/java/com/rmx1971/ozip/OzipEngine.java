
package com.rmx1971.ozip;

import android.content.ContentResolver;
import android.net.Uri;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class OzipEngine {

    private static final int HEADER_SIZE = 0x1050;
    private static final int AES_BLOCK = 16;
    private static final int PLAIN_CHUNK = 0x4000;

    // Kunci Realme 5 Pro / RMX1971
    private static final String KEY =
        "1C4C1EA3A12531AE491B21BB31613C11";

    private static void skipFully(
        InputStream in, long count
    ) throws IOException {
        while (count > 0) {
            long n = in.skip(count);
            if (n <= 0) {
                if (in.read() == -1)
                    throw new IOException("Header OZIP tidak lengkap.");
                n = 1;
            }
            count -= n;
        }
    }

    private static void readFully(
        InputStream in, byte[] data, int length
    ) throws IOException {
        int offset = 0;
        while (offset < length) {
            int n = in.read(data, offset, length - offset);
            if (n < 0)
                throw new IOException("Data OZIP terpotong.");
            offset += n;
        }
    }

    private static long readOriginalSize(
        ContentResolver resolver, Uri input
    ) throws Exception {
        try (InputStream in = resolver.openInputStream(input)) {
            if (in == null) throw new IOException("File tidak bisa dibuka.");

            skipFully(in, 0x10);

            byte[] sizeBytes = new byte[16];
            readFully(in, sizeBytes, 16);

            String value = new String(
                sizeBytes, StandardCharsets.US_ASCII
            ).replace("\0", "").trim();

            long size = Long.parseLong(value);

            if (size <= 0)
                throw new IOException("Ukuran arsip tidak valid.");

            return size;
        }
    }

    public static String decryptToZip(
        ContentResolver resolver,
        Uri input,
        Uri output
    ) throws Exception {

        long remaining = readOriginalSize(resolver, input);

        Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
        SecretKeySpec secret = new SecretKeySpec(
            hexToBytes(KEY), "AES"
        );
        cipher.init(Cipher.DECRYPT_MODE, secret);

        try (InputStream in = resolver.openInputStream(input);
             OutputStream out = resolver.openOutputStream(output, "w")) {

            if (in == null || out == null)
                throw new IOException("Tidak bisa membuka file.");

            byte[] magic = new byte[12];
            readFully(in, magic, 12);

            if (!new String(magic, StandardCharsets.US_ASCII)
                    .equals("OPPOENCRYPT!")) {
                throw new IOException(
                    "Bukan OZIP mandiri. Header OPPOENCRYPT! tidak ditemukan."
                );
            }

            skipFully(in, HEADER_SIZE - 12);

            byte[] encrypted = new byte[AES_BLOCK];
            byte[] plainBuffer = new byte[PLAIN_CHUNK];

            // Periksa blok pertama sebelum menulis hasil.
            readFully(in, encrypted, AES_BLOCK);
            byte[] first = cipher.doFinal(encrypted);

            if (first[0] != 'P' || first[1] != 'K') {
                throw new IOException(
                    "Kunci AES tidak cocok atau format OZIP berbeda."
                );
            }

            int firstCount = (int) Math.min(16, remaining);
            out.write(first, 0, firstCount);
            remaining -= firstCount;

            while (remaining > 0) {

                int plainCount = (int) Math.min(
                    PLAIN_CHUNK, remaining
                );

                readFully(in, plainBuffer, plainCount);
                out.write(plainBuffer, 0, plainCount);
                remaining -= plainCount;

                if (remaining <= 0) break;

                readFully(in, encrypted, AES_BLOCK);
                byte[] decrypted = cipher.doFinal(encrypted);

                int encryptedCount = (int) Math.min(
                    AES_BLOCK, remaining
                );

                out.write(decrypted, 0, encryptedCount);
                remaining -= encryptedCount;
            }

            out.flush();
        }

        return "Dekripsi selesai. File ZIP berhasil dibuat.";
    }

    private static byte[] hexToBytes(String hex) {
        byte[] result = new byte[hex.length() / 2];

        for (int i = 0; i < result.length; i++) {
            int index = i * 2;
            result[i] = (byte) Integer.parseInt(
                hex.substring(index, index + 2), 16
            );
        }

        return result;
    }
}
