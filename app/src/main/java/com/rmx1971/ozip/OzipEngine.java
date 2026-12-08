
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

        if (magic[0] == 'P' && magic[1] == 'K') {
            file.seek(0);
            byte[] copy = new byte[BUFFER_SIZE];
            int n;

            while ((n = file.read(copy)) != -1) {
                out.write(copy, 0, n);
            }
            return;
        }

        if (!Arrays.equals(
                magic,
                "OPPOENCRYPT!".getBytes(
                        StandardCharsets.US_ASCII
                ))) {
            throw new Exception("Header OZIP tidak dikenal.");
        }

        file.seek(0x10);

        byte[] sizeBytes = new byte[16];
        file.readFully(sizeBytes);

        String sizeText = new String(
                sizeBytes,
                StandardCharsets.US_ASCII
        ).replace("\0", "").trim();

        if (!sizeText.matches("[0-9]+")) {
            throw new Exception("Ukuran ZIP tidak valid.");
        }

        long remaining = Long.parseLong(sizeText);

        if (remaining <= 0 ||
                remaining > file.length() - 0x1050) {
            throw new Exception("Ukuran ZIP melewati batas file.");
        }

        Cipher cipher = Cipher.getInstance(
                "AES/ECB/NoPadding"
        );

        cipher.init(
                Cipher.DECRYPT_MODE,
                new SecretKeySpec(
                        hexToBytes(AES_KEY), "AES"
                )
        );

        file.seek(0x1050);

        while (remaining > 0) {

            int encryptedLength = (int) Math.min(
                    0x4000L,
                    ((remaining + 15) / 16) * 16
            );

            byte[] encrypted = new byte[encryptedLength];
            file.readFully(encrypted);

            byte[] decrypted = cipher.doFinal(encrypted);

            int outputLength = (int) Math.min(
                    remaining, decrypted.length
            );

            out.write(decrypted, 0, outputLength);
            remaining -= outputLength;
        }
    }

    try (FileInputStream in =
                 new FileInputStream(output)) {

        byte[] signature = new byte[4];

        if (in.read(signature) != 4 ||
                signature[0] != 'P' ||
                signature[1] != 'K' ||
                signature[2] != 3 ||
                signature[3] != 4) {

            output.delete();

            throw new Exception(
                    "Dekripsi gagal: ZIP signature tidak cocok."
            );
        }
    }
}
