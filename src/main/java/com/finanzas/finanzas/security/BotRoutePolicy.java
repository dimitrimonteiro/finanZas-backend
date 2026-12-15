package com.finanzas.finanzas.security;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Allowlist of routes the WhatsApp bot may call on behalf of a linked user.
 *
 * <p>The bot authenticates with a single shared key and impersonates the
 * linked user, so its blast radius must be small: it can record and read
 * transactions, read budgets/goals/insights and manage its own WhatsApp
 * link — nothing else. The single exception is undo
 * ({@code POST /api/lancamentos/desfazer-ultimo}), which can only remove
 * the linked user's most recent transaction, never an arbitrary record.
 * In particular it cannot update or delete financial records by id,
 * manage recurring transactions or goal contributions, generate
 * link codes, list/unlink other numbers, or export/import data. Those
 * remain web-only (Firebase JWT) operations.
 *
 * <p>Pure and static so the policy can be unit-tested without a servlet
 * container.
 */
public final class BotRoutePolicy {

    /**
     * WhatsApp ids as sent by whatsapp-web.js: digits (country code + number,
     * E.164 has at most 15 digits; {@code @lid} ids can be a little longer),
     * optionally suffixed with the chat domain. Anything else — whitespace,
     * punctuation, oversized values that would overflow the database column —
     * is rejected before it reaches a repository or an in-memory map key.
     */
    private static final Pattern WHATSAPP_ID =
            Pattern.compile("^[0-9]{7,20}(@c\\.us|@s\\.whatsapp\\.net|@lid)?$");

    private static final int WHATSAPP_ID_MAX_LENGTH = 32;

    private static final Set<String> GET_PERMITIDOS = Set.of(
            "/api/entradas",
            "/api/entradas/total",
            "/api/saidas",
            "/api/saidas/total",
            "/api/orcamentos",
            "/api/metas",
            "/api/whatsapp/status",
            "/api/insights/resumo");

    private static final Set<String> POST_PERMITIDOS = Set.of(
            "/api/entradas",
            "/api/saidas",
            "/api/whatsapp/vincular",
            "/api/lancamentos/rapido",
            "/api/lancamentos/desfazer-ultimo");

    /** The bot may only unlink its own number; never financial records. */
    private static final Set<String> DELETE_PERMITIDOS = Set.of("/api/whatsapp/vinculo");

    /** Read-only list of a goal's contributions: {@code GET /api/metas/{id}/aportes}. */
    private static final Pattern APORTES = Pattern.compile("^/api/metas/[0-9]+/aportes$");

    private BotRoutePolicy() {}

    public static boolean whatsappIdValido(String whatsappId) {
        return whatsappId != null
                && whatsappId.length() <= WHATSAPP_ID_MAX_LENGTH
                && WHATSAPP_ID.matcher(whatsappId).matches();
    }

    public static boolean permitido(String metodo, String caminho) {
        if (metodo == null || caminho == null) {
            return false;
        }
        String path = normalizar(caminho);
        return switch (metodo) {
            case "GET" -> GET_PERMITIDOS.contains(path) || APORTES.matcher(path).matches();
            case "POST" -> POST_PERMITIDOS.contains(path);
            case "DELETE" -> DELETE_PERMITIDOS.contains(path);
            default -> false;
        };
    }

    /** Treats a single trailing slash as the same route ("/api/entradas/" == "/api/entradas"). */
    static String normalizar(String caminho) {
        if (caminho.length() > 1 && caminho.endsWith("/")) {
            return caminho.substring(0, caminho.length() - 1);
        }
        return caminho;
    }
}
