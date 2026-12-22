package com.finanzas.finanzas.dto;

import com.finanzas.finanzas.model.PeriodoAssinatura;

/** {@code periodo} is optional and defaults to MENSAL. */
public record CheckoutRequest(PeriodoAssinatura periodo) {
    public PeriodoAssinatura periodoOuPadrao() {
        return periodo != null ? periodo : PeriodoAssinatura.MENSAL;
    }
}
