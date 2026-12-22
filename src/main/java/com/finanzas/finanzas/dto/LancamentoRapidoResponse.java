package com.finanzas.finanzas.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Interpreted quick-add transaction. {@code id} is null for a draft
 * ({@code confirmado=false}) and the persisted record id after confirmation.
 */
public record LancamentoRapidoResponse(
        boolean confirmado,
        Long id,
        String tipo,
        BigDecimal valor,
        String categoria,
        String descricao,
        LocalDate data,
        Long espacoId) {}
