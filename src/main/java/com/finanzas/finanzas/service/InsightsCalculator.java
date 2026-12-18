package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.InsightsResponse;
import com.finanzas.finanzas.dto.InsightsResponse.CategoriaTotal;
import com.finanzas.finanzas.dto.InsightsResponse.Comparativo;
import com.finanzas.finanzas.dto.InsightsResponse.OrcamentoUso;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure aggregation behind {@code GET /api/insights/resumo}: no database, no
 * clock, no Spring — the controller loads the user's transactions and this
 * class does the math, so every rule is unit-testable in isolation.
 *
 * <p><b>Safe-to-spend ({@code podeGastar}) formula:</b>
 * <pre>
 * podeGastar = totalEntradasDoMes
 *            - totalSaidasDoMes
 *            - Σ max(limiteDoOrcamento - gastoNaCategoria, 0)   (per budgeted category)
 * </pre>
 * In words: what came in, minus what already went out, minus the budget
 * room still reserved for budgeted categories. It answers "how much can I
 * spend outside my budgets without breaking them or going negative this
 * month". Categories without a budget reserve nothing; a category already
 * over budget reserves nothing extra (its overspend is already counted in
 * totalSaidas). The result is returned as-is, including when negative.
 */
public final class InsightsCalculator {

    /** Minimal transaction view the calculator needs. */
    public record Lancamento(String categoria, BigDecimal valor) {}

    /** Minimal budget view the calculator needs. */
    public record LimiteOrcamento(String categoria, BigDecimal limite) {}

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal LIMIAR_ALERTA = BigDecimal.valueOf(80);

    private InsightsCalculator() {}

    public static InsightsResponse calcular(
            YearMonth mes,
            List<Lancamento> entradas,
            List<Lancamento> saidas,
            List<Lancamento> entradasMesAnterior,
            List<Lancamento> saidasMesAnterior,
            List<LimiteOrcamento> orcamentos) {

        BigDecimal totalEntradas = soma(entradas);
        BigDecimal totalSaidas = soma(saidas);
        BigDecimal saldo = dinheiro(totalEntradas.subtract(totalSaidas));

        Map<String, BigDecimal> gastoPorCategoria = agrupar(saidas);
        List<OrcamentoUso> usos = orcamentos.stream()
                .map(o -> uso(o, gastoPorCategoria.getOrDefault(o.categoria(), BigDecimal.ZERO)))
                .sorted(Comparator.comparing(OrcamentoUso::percentualUsado,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .toList();

        BigDecimal compromissosRestantes = usos.stream()
                .map(u -> u.restante().max(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal podeGastar = dinheiro(
                totalEntradas.subtract(totalSaidas).subtract(compromissosRestantes));

        return new InsightsResponse(
                mes.toString(),
                dinheiro(totalEntradas),
                dinheiro(totalSaidas),
                saldo,
                breakdown(saidas, totalSaidas),
                breakdown(entradas, totalEntradas),
                comparativo(mes.minusMonths(1), entradasMesAnterior, saidasMesAnterior,
                        totalEntradas, totalSaidas, saldo),
                usos,
                podeGastar);
    }

    private static Comparativo comparativo(
            YearMonth mesAnterior,
            List<Lancamento> entradasAnt,
            List<Lancamento> saidasAnt,
            BigDecimal totalEntradas,
            BigDecimal totalSaidas,
            BigDecimal saldo) {

        BigDecimal entradasAnterior = soma(entradasAnt);
        BigDecimal saidasAnterior = soma(saidasAnt);
        BigDecimal saldoAnterior = dinheiro(entradasAnterior.subtract(saidasAnterior));
        return new Comparativo(
                mesAnterior.toString(),
                dinheiro(entradasAnterior),
                dinheiro(saidasAnterior),
                saldoAnterior,
                variacaoPercentual(entradasAnterior, totalEntradas),
                variacaoPercentual(saidasAnterior, totalSaidas),
                dinheiro(saldo.subtract(saldoAnterior)));
    }

    /** Null when growing from zero (undefined); 0.00 when both months are zero. */
    private static BigDecimal variacaoPercentual(BigDecimal anterior, BigDecimal atual) {
        if (anterior.compareTo(BigDecimal.ZERO) == 0) {
            return atual.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO.setScale(2) : null;
        }
        return atual.subtract(anterior)
                .divide(anterior, 4, RoundingMode.HALF_UP)
                .multiply(CEM)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static OrcamentoUso uso(LimiteOrcamento orcamento, BigDecimal gasto) {
        BigDecimal limite = orcamento.limite();
        // A zero limit (only reachable via legacy/manual data — the API
        // requires >= 0.01) has no meaningful percentage: null when there
        // is spending, and any spending at all exceeds it.
        BigDecimal percentual = limite.compareTo(BigDecimal.ZERO) == 0
                ? (gasto.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO.setScale(2) : null)
                : gasto.divide(limite, 4, RoundingMode.HALF_UP)
                        .multiply(CEM)
                        .setScale(2, RoundingMode.HALF_UP);
        // Thresholds compare exact amounts, not the rounded percentage
        // (799.99 of 1000 displays as 80.00% but is still below 80%).
        String status = gasto.compareTo(limite) >= 0 && gasto.compareTo(BigDecimal.ZERO) > 0
                ? "exceeded"
                : limite.compareTo(BigDecimal.ZERO) > 0
                        && gasto.multiply(CEM).compareTo(limite.multiply(LIMIAR_ALERTA)) >= 0
                        ? "warning" : "ok";
        return new OrcamentoUso(
                orcamento.categoria(),
                dinheiro(limite),
                dinheiro(gasto),
                dinheiro(limite.subtract(gasto)),
                percentual,
                status);
    }

    private static List<CategoriaTotal> breakdown(List<Lancamento> lancamentos, BigDecimal total) {
        return agrupar(lancamentos).entrySet().stream()
                .map(e -> new CategoriaTotal(
                        e.getKey(),
                        dinheiro(e.getValue()),
                        total.compareTo(BigDecimal.ZERO) == 0
                                ? BigDecimal.ZERO.setScale(2)
                                : e.getValue().divide(total, 4, RoundingMode.HALF_UP)
                                        .multiply(CEM)
                                        .setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(CategoriaTotal::total).reversed())
                .toList();
    }

    private static Map<String, BigDecimal> agrupar(List<Lancamento> lancamentos) {
        Map<String, BigDecimal> porCategoria = new LinkedHashMap<>();
        for (Lancamento l : lancamentos) {
            String categoria = l.categoria() == null || l.categoria().isBlank()
                    ? "outros" : l.categoria();
            porCategoria.merge(categoria, l.valor(), BigDecimal::add);
        }
        return porCategoria;
    }

    private static BigDecimal soma(List<Lancamento> lancamentos) {
        return lancamentos.stream().map(Lancamento::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
