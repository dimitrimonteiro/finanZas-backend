package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.InsightsResponse;
import com.finanzas.finanzas.service.InsightsCalculator.Lancamento;
import com.finanzas.finanzas.service.InsightsCalculator.LimiteOrcamento;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class InsightsCalculatorTest {

    private static Lancamento l(String categoria, String valor) {
        return new Lancamento(categoria, new BigDecimal(valor));
    }

    @Test
    void totaisSaldoEBreakdown() {
        InsightsResponse r = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(l("salario", "5000"), l("freelance", "1000")),
                List.of(l("alimentacao", "600"), l("alimentacao", "400"), l("moradia", "1000")),
                List.of(), List.of(), List.of());

        assertEquals("2026-12", r.mes());
        assertEquals(new BigDecimal("6000.00"), r.totalEntradas());
        assertEquals(new BigDecimal("2000.00"), r.totalSaidas());
        assertEquals(new BigDecimal("4000.00"), r.saldo());
        // breakdown sorted by total desc, percentages of the expense total
        assertEquals(2, r.gastosPorCategoria().size());
        assertEquals("alimentacao", r.gastosPorCategoria().get(0).categoria());
        assertEquals(new BigDecimal("1000.00"), r.gastosPorCategoria().get(0).total());
        assertEquals(new BigDecimal("50.00"), r.gastosPorCategoria().get(0).percentual());
        assertEquals(new BigDecimal("83.33"), r.entradasPorCategoria().get(0).percentual());
    }

    @Test
    void comparativoMesAnterior() {
        InsightsResponse r = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(l("salario", "6000")),
                List.of(l("outros", "1500")),
                List.of(l("salario", "5000")),
                List.of(l("outros", "1000")),
                List.of());

        assertEquals("2026-11", r.comparativoMesAnterior().mesAnterior());
        assertEquals(new BigDecimal("20.00"),
                r.comparativoMesAnterior().variacaoEntradasPercentual());
        assertEquals(new BigDecimal("50.00"),
                r.comparativoMesAnterior().variacaoSaidasPercentual());
        assertEquals(new BigDecimal("500.00"), r.comparativoMesAnterior().variacaoSaldo());
    }

    @Test
    void variacaoAPartirDeZeroEhNula() {
        InsightsResponse r = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(l("salario", "1000")), List.of(),
                List.of(), List.of(), List.of());
        assertNull(r.comparativoMesAnterior().variacaoEntradasPercentual());
        assertEquals(new BigDecimal("0.00"),
                r.comparativoMesAnterior().variacaoSaidasPercentual());
    }

    @Test
    void statusDoOrcamentoNosLimiares() {
        InsightsResponse r = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(),
                List.of(l("alimentacao", "799.99"), l("lazer", "800"), l("transporte", "1000")),
                List.of(), List.of(),
                List.of(new LimiteOrcamento("alimentacao", new BigDecimal("1000")),
                        new LimiteOrcamento("lazer", new BigDecimal("1000")),
                        new LimiteOrcamento("transporte", new BigDecimal("1000")),
                        new LimiteOrcamento("saude", new BigDecimal("500"))));

        var porCategoria = new java.util.HashMap<String, InsightsResponse.OrcamentoUso>();
        r.orcamentos().forEach(o -> porCategoria.put(o.categoria(), o));
        assertEquals("ok", porCategoria.get("alimentacao").status());        // 79.99%
        assertEquals("warning", porCategoria.get("lazer").status());         // exactly 80%
        assertEquals("exceeded", porCategoria.get("transporte").status());   // exactly 100%
        assertEquals("ok", porCategoria.get("saude").status());              // no spending
        assertEquals(new BigDecimal("0.00"), porCategoria.get("saude").gasto());
        assertEquals(new BigDecimal("500.00"), porCategoria.get("saude").restante());
        // sorted by usage desc
        assertEquals("transporte", r.orcamentos().get(0).categoria());
    }

    @Test
    void podeGastarDescontaCompromissosRestantes() {
        // income 6000 - spent 2000 - remaining budget room (alimentacao 500
        // of 1500 left, moradia 0 of 1000 left) = 3500
        InsightsResponse r = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(l("salario", "6000")),
                List.of(l("alimentacao", "1000"), l("moradia", "1000")),
                List.of(), List.of(),
                List.of(new LimiteOrcamento("alimentacao", new BigDecimal("1500")),
                        new LimiteOrcamento("moradia", new BigDecimal("1000"))));
        assertEquals(new BigDecimal("3500.00"), r.podeGastar());
    }

    @Test
    void podeGastarSemOrcamentosEhOSaldoEPodeSerNegativo() {
        InsightsResponse semOrcamento = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(l("salario", "1000")), List.of(l("outros", "300")),
                List.of(), List.of(), List.of());
        assertEquals(new BigDecimal("700.00"), semOrcamento.podeGastar());

        InsightsResponse negativo = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(l("salario", "1000")), List.of(l("outros", "1300")),
                List.of(), List.of(), List.of());
        assertEquals(new BigDecimal("-300.00"), negativo.podeGastar());
    }

    @Test
    void mesVazioNaoDividePorZero() {
        InsightsResponse r = InsightsCalculator.calcular(
                YearMonth.of(2026, 12), List.of(), List.of(), List.of(), List.of(), List.of());
        assertEquals(new BigDecimal("0.00"), r.totalEntradas());
        assertEquals(new BigDecimal("0.00"), r.saldo());
        assertEquals(new BigDecimal("0.00"), r.podeGastar());
        assertEquals(List.of(), r.gastosPorCategoria());
    }

    @Test
    void limiteZeroComGastoEhExcedidoSemPercentual() {
        InsightsResponse r = InsightsCalculator.calcular(
                YearMonth.of(2026, 12),
                List.of(),
                List.of(l("lazer", "50")),
                List.of(), List.of(),
                List.of(new LimiteOrcamento("lazer", BigDecimal.ZERO),
                        new LimiteOrcamento("moradia", new BigDecimal("1000"))));

        // Zero limit with spending: exceeded, undefined percentage, sorted first.
        assertEquals("lazer", r.orcamentos().get(0).categoria());
        assertEquals("exceeded", r.orcamentos().get(0).status());
        assertNull(r.orcamentos().get(0).percentualUsado());
    }
}
