package com.finanzas.finanzas.dto;

import com.finanzas.finanzas.model.PeriodoAssinatura;
import com.finanzas.finanzas.model.Plano;
import com.finanzas.finanzas.model.StatusAssinatura;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * @param plano stored plan (GRATIS when there is no subscription row)
 * @param planoEfetivo plan the user effectively has right now; PRO during
 *        the launch window ({@code BILLING_ENFORCEMENT=false}) or for the
 *        allowlist, even without a paid subscription
 * @param checkoutDisponivel whether a payment provider token is configured
 */
public record AssinaturaResponse(
        Plano plano,
        Plano planoEfetivo,
        StatusAssinatura status,
        PeriodoAssinatura periodo,
        boolean proLiberado,
        boolean vitalicio,
        boolean billingEnforcement,
        boolean checkoutDisponivel,
        String moeda,
        BigDecimal valorMensal,
        BigDecimal valorAnual,
        Instant inicio,
        Instant fimPeriodoAtual,
        Instant canceladaEm) {}
