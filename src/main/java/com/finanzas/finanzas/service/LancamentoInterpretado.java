package com.finanzas.finanzas.service;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Draft transaction produced by interpreting free text. Not yet persisted:
 * the caller shows it for confirmation and only then saves it.
 *
 * @param tipo      entrada (income) or saida (expense)
 * @param valor     positive amount, scale 2
 * @param categoria one of the closed category values accepted by the
 *                  {@code Entrada}/{@code Saida} entities for this type
 * @param descricao cleaned-up description (never blank, at most 255 chars)
 * @param data      transaction date (today unless the text hints otherwise)
 */
public record LancamentoInterpretado(
        TipoLancamento tipo,
        BigDecimal valor,
        String categoria,
        String descricao,
        LocalDate data) {}
