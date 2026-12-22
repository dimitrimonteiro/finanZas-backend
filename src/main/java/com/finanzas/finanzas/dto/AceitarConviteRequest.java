package com.finanzas.finanzas.dto;

import jakarta.validation.constraints.Size;

/**
 * Accept by {@code codigo} (shared by the inviter, works for any invite)
 * or by {@code conviteId} (only for invites addressed to the caller's
 * e-mail, e.g. picked from {@code GET /api/espacos/convites/pendentes}).
 * Exactly one of the two must be sent.
 */
public record AceitarConviteRequest(
        @Size(max = 32, message = "deve ter no máximo 32 caracteres")
        String codigo,
        Long conviteId) {}
