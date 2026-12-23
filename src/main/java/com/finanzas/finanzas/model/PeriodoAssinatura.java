package com.finanzas.finanzas.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.math.BigDecimal;
import java.util.Locale;

/** Billing periods for the Pro plan. Prices in BRL, single source of truth. */
public enum PeriodoAssinatura {
    MENSAL(new BigDecimal("9.90"), 1),
    ANUAL(new BigDecimal("79.90"), 12);

    private final BigDecimal valor;
    private final int meses;

    PeriodoAssinatura(BigDecimal valor, int meses) {
        this.valor = valor;
        this.meses = meses;
    }

    /**
     * The frontend contract uses lowercase values ("mensal"/"anual"), while
     * Java enum names are uppercase. Accept both instead of rejecting the
     * checkout request body as invalid.
     */
    @JsonCreator
    public static PeriodoAssinatura fromJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    public BigDecimal valor() { return valor; }
    public int meses() { return meses; }
}
