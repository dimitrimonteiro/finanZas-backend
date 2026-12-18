package com.finanzas.finanzas.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Monthly insights summary ({@code GET /api/insights/resumo}).
 *
 * <p>All money values have scale 2. Percentages are numbers like
 * {@code 42.50} meaning 42.50%. Month-over-month percentage changes are
 * {@code null} when the previous month was zero and the current is not
 * (growth from zero has no meaningful percentage).
 *
 * @param podeGastar safe-to-spend estimate; see
 *                   {@code InsightsCalculator} for the exact formula. May be
 *                   negative when spending plus remaining budget commitments
 *                   already exceed the month's income.
 */
public record InsightsResponse(
        String mes,
        BigDecimal totalEntradas,
        BigDecimal totalSaidas,
        BigDecimal saldo,
        List<CategoriaTotal> gastosPorCategoria,
        List<CategoriaTotal> entradasPorCategoria,
        Comparativo comparativoMesAnterior,
        List<OrcamentoUso> orcamentos,
        BigDecimal podeGastar) {

    /** Category share of its side's (income or expense) monthly total. */
    public record CategoriaTotal(String categoria, BigDecimal total, BigDecimal percentual) {}

    public record Comparativo(
            String mesAnterior,
            BigDecimal totalEntradas,
            BigDecimal totalSaidas,
            BigDecimal saldo,
            BigDecimal variacaoEntradasPercentual,
            BigDecimal variacaoSaidasPercentual,
            BigDecimal variacaoSaldo) {}

    /**
     * Budget usage for one category.
     *
     * @param percentualUsado percentage of the limit already spent;
     *                        {@code null} only for a zero limit with spending
     *                        (undefined percentage, status {@code exceeded})
     * @param status {@code ok} below 80% of the limit, {@code warning} from
     *               80% up to the limit, {@code exceeded} at or above 100%
     */
    public record OrcamentoUso(
            String categoria,
            BigDecimal limite,
            BigDecimal gasto,
            BigDecimal restante,
            BigDecimal percentualUsado,
            String status) {}
}
