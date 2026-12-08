
package com.rmx1971.ozip;

import android.content.ContentResolver;
import android.net.Uri;

import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class OzipEngine {

    public static String inspect(
            ContentResolver resolver,
            Uri fileUri
    ) throws IOException {

        byte[] header = new byte[32];

        try (InputStream in =
                resolver.openInputStream(fileUri)) {

            if (in == null) {
                throw new IOException(
                    "File tidak dapat dibuka."
                );
            }

            int count = in.read(header);

            if (count <= 0) {
                throw new IOException(
                    "File kosong atau tidak terbaca."
                );
            }

            String signature = new String(
                header,
                0,
                Math.min(count, 12),
                StandardCharsets.US_ASCII
            );

            if (signature.startsWith("OPPOENCRYPT!")) {
                return "FORMAT OZIP TERENKRIPSI TERDETEKSI";
            }

            if (header[0] == 'P' &&
                header[1] == 'K') {
                return "ARSIP ZIP TERDETEKSI";
            }

            return "FORMAT TIDAK DIKENALI";
        }
    }
}
