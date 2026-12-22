package com.finanzas.finanzas.dto;

import java.time.LocalDateTime;

/**
 * @param papel          the caller's role in this space: {@code DONO} or {@code MEMBRO}
 * @param dono           convenience flag, {@code papel == "DONO"}
 * @param totalMembros   current member count
 */
public record EspacoResponse(
        Long id,
        String nome,
        String donoUserId,
        String papel,
        boolean dono,
        long totalMembros,
        LocalDateTime criadoEm) {}
