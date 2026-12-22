package com.finanzas.finanzas.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Validates the Mercado Pago webhook signature ({@code x-signature} header).
 *
 * <p>Mercado Pago signs {@code id:<data.id>;request-id:<x-request-id>;ts:<ts>;}
 * with HMAC-SHA256 using the webhook secret from the developer panel and
 * sends it as {@code x-signature: ts=<ts>,v1=<hex hmac>}. Comparison is
 * constant-time. Pure and static so it is unit-testable without Spring.
 */
public final class MercadoPagoWebhookValidator {

    private MercadoPagoWebhookValidator() {}

    public static boolean assinaturaValida(
            String secret, String xSignature, String xRequestId, String dataId) {
        if (secret == null || secret.isBlank()
                || xSignature == null || dataId == null || dataId.isBlank()) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String parte : xSignature.split(",")) {
            String[] kv = parte.trim().split("=", 2);
            if (kv.length != 2) continue;
            if ("ts".equals(kv[0].trim())) ts = kv[1].trim();
            if ("v1".equals(kv[0].trim())) v1 = kv[1].trim();
        }
        if (ts == null || v1 == null) return false;

        StringBuilder manifest = new StringBuilder("id:").append(dataId).append(';');
        if (xRequestId != null && !xRequestId.isBlank()) {
            manifest.append("request-id:").append(xRequestId).append(';');
        }
        manifest.append("ts:").append(ts).append(';');

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String esperado = HexFormat.of()
                    .formatHex(mac.doFinal(manifest.toString().getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    esperado.getBytes(StandardCharsets.UTF_8),
                    v1.toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }
}
