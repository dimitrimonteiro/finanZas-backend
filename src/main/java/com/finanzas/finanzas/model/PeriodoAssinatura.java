package com.finanzas.finanzas.model;

import java.math.BigDecimal;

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

    public BigDecimal valor() { return valor; }
    public int meses() { return meses; }
}
