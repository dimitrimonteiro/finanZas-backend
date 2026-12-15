package com.finanzas.finanzas.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The transaction removed by {@code POST /api/lancamentos/desfazer-ultimo},
 * echoed back so the caller can tell the user exactly what was undone.
 * {@code tipo} is {@code entrada} or {@code saida}.
 */
public record DesfazerUltimoResponse(
        Long id,
        String tipo,
        String descricao,
        BigDecimal valor,
        String categoria,
        LocalDate data) {}
