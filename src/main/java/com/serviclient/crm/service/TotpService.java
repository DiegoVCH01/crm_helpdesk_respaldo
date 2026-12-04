package com.serviclient.crm.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/**
 * Implementación de {@link ITotpService} basada en RFC 6238 (HMAC-SHA1, 6 dígitos,
 * pasos de 30 segundos) y generación de códigos QR PNG con ZXing.
 */
@Service
public class TotpService implements ITotpService {

    private static final String ISSUER = "ServiClient";
    private static final String HMAC_ALGORITHM = "HmacSHA1";
    private static final int SECRET_BYTES = 20;
    private static final int CODE_DIGITS = 6;
    private static final long TIME_STEP_SECONDS = 30L;
    private static final int WINDOW_SKEW = 1;
    private static final int QR_SIZE_PX = 220;

    private static final char[] BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final int[] BASE32_LOOKUP = new int[128];

    static {
        java.util.Arrays.fill(BASE32_LOOKUP, -1);
        for (int i = 0; i < BASE32_ALPHABET.length; i++) {
            BASE32_LOOKUP[BASE32_ALPHABET[i]] = i;
        }
    }

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String generarSecreto() {
        byte[] buffer = new byte[SECRET_BYTES];
        secureRandom.nextBytes(buffer);
        return encodeBase32(buffer);
    }

    @Override
    public String construirOtpAuthUri(String email, String secreto) {
        String encodedIssuer = urlEncode(ISSUER);
        String encodedAccount = urlEncode(email != null ? email : "usuario");
        return String.format(
                "otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=%d&period=%d",
                encodedIssuer, encodedAccount, secreto, encodedIssuer, CODE_DIGITS, TIME_STEP_SECONDS);
    }

    @Override
    public String generarQrBase64(String otpAuthUri) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            Map<EncodeHintType, Object> hints = Map.of(EncodeHintType.MARGIN, 1);
            BitMatrix bitMatrix = writer.encode(otpAuthUri, BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX, hints);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            String base64 = Base64.getEncoder().encodeToString(outputStream.toByteArray());
            return "data:image/png;base64," + base64;
        } catch (WriterException | IOException ex) {
            throw new IllegalStateException("No se pudo generar el código QR para 2FA", ex);
        }
    }

    @Override
    public boolean verificarCodigo(String secreto, String codigo) {
        if (secreto == null || secreto.isBlank() || codigo == null) {
            return false;
        }
        String normalizedCode = codigo.replaceAll("\\s+", "");
        if (!normalizedCode.matches("\\d{6}")) {
            return false;
        }

        byte[] key = decodeBase32(secreto);
        long currentStep = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
        byte[] targetBytes = normalizedCode.getBytes(StandardCharsets.US_ASCII);

        for (long offset = -WINDOW_SKEW; offset <= WINDOW_SKEW; offset++) {
            String candidate = generateCodeForStep(key, currentStep + offset);
            if (MessageDigest.isEqual(candidate.getBytes(StandardCharsets.US_ASCII), targetBytes)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String generarCodigoActual(String secreto) {
        byte[] key = decodeBase32(secreto);
        long currentStep = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
        return generateCodeForStep(key, currentStep);
    }

    private String generateCodeForStep(byte[] key, long timeStep) {
        try {
            byte[] data = ByteBuffer.allocate(8).putLong(timeStep).array();
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(data);

            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);

            int otp = binary % 1_000_000;
            return String.format("%06d", otp);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Error calculando código TOTP", ex);
        }
    }

    private static String encodeBase32(byte[] data) {
        StringBuilder result = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;

        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                result.append(BASE32_ALPHABET[(buffer >> (bitsLeft - 5)) & 0x1F]);
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            result.append(BASE32_ALPHABET[(buffer << (5 - bitsLeft)) & 0x1F]);
        }
        return result.toString();
    }

    private static byte[] decodeBase32(String base32) {
        String clean = base32.trim().toUpperCase().replaceAll("[=\\s-]", "");
        ByteArrayOutputStream out = new ByteArrayOutputStream(clean.length() * 5 / 8);
        int buffer = 0;
        int bitsLeft = 0;

        for (int i = 0; i < clean.length(); i++) {
            char ch = clean.charAt(i);
            if (ch >= BASE32_LOOKUP.length || BASE32_LOOKUP[ch] == -1) {
                throw new IllegalArgumentException("Carácter Base32 inválido en secreto TOTP");
            }
            buffer = (buffer << 5) | BASE32_LOOKUP[ch];
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out.write((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return out.toByteArray();
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
