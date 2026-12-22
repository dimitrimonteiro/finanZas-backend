package com.finanzas.finanzas.dto;

import java.time.LocalDateTime;

/**
 * @param codigo plaintext join code, present ONLY in the creation response
 *               (only its hash is stored); {@code null} when listing
 * @param status {@code PENDENTE}, {@code ACEITO}, {@code REVOGADO} or
 *               {@code EXPIRADO} (pending past {@code expiraEm})
 */
public record ConviteEspacoResponse(
        Long id,
        Long espacoId,
        String espacoNome,
        String emailConvidado,
        String codigo,
        String status,
        LocalDateTime expiraEm,
        LocalDateTime criadoEm) {}
