package com.finanzas.finanzas.dto;

import java.time.LocalDateTime;

/** @param voce true when this member is the caller */
public record MembroEspacoResponse(
        String userId,
        String email,
        String nome,
        String papel,
        boolean voce,
        LocalDateTime entrouEm) {}
