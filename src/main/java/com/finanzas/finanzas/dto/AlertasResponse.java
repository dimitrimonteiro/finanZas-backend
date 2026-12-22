package com.finanzas.finanzas.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Proactive alerts ({@code GET /api/alertas}), computed on the fly from the
 * user's own cards, transactions and budgets — nothing is persisted, so an
 * alert disappears by itself once the underlying data changes (bill paid /
 * rescheduled, budget raised, week rolls over).
 *
 * @param dataReferencia "today" the calculation used (America/Sao_Paulo)
 * @param alertas        sorted by severity ({@code danger} first), then by
 *                       {@code data} ascending (dateless alerts last)
 */
public record AlertasResponse(LocalDate dataReferencia, List<Alerta> alertas) {

    /**
     * One alert. {@code id} is stable for the same underlying fact (e.g.
     * {@code fatura:3:2026-12-25}) so the client can persist read state and
     * per-type preferences in localStorage.
     *
     * @param tipo          {@code FATURA_CARTAO}, {@code CONTA_FUTURA},
     *                      {@code ORCAMENTO} or {@code RESUMO_SEMANAL}
     * @param gravidade     {@code danger}, {@code warning} or {@code info}
     * @param valor         amount the alert is about (bill total, upcoming
     *                      expense, amount spent in the category, or the
     *                      week's net balance); scale 2
     * @param data          due date / reference date, when applicable
     * @param diasRestantes days from {@code dataReferencia} to {@code data}
     *                      (0 = today); {@code null} when not applicable
     * @param percentual    budget usage percentage for {@code ORCAMENTO}
     *                      alerts; {@code null} otherwise
     * @param rota          frontend route the alert links to
     */
    public record Alerta(
            String id,
            String tipo,
            String gravidade,
            String titulo,
            String mensagem,
            BigDecimal valor,
            LocalDate data,
            Integer diasRestantes,
            BigDecimal percentual,
            String rota) {}
}
