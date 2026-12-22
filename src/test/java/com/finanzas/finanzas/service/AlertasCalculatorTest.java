package com.finanzas.finanzas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.finanzas.finanzas.dto.AlertasResponse.Alerta;
import com.finanzas.finanzas.service.AlertasCalculator.CartaoInfo;
import com.finanzas.finanzas.service.AlertasCalculator.EntradaInfo;
import com.finanzas.finanzas.service.AlertasCalculator.OrcamentoInfo;
import com.finanzas.finanzas.service.AlertasCalculator.SaidaInfo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertasCalculatorTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 22);

    private static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    private static SaidaInfo saida(long id, String descricao, String categoria, String valor,
                                   LocalDate data) {
        return new SaidaInfo(id, descricao, categoria, bd(valor), data, null, null);
    }

    private static List<Alerta> doTipo(List<Alerta> alertas, String tipo) {
        return alertas.stream().filter(a -> a.tipo().equals(tipo)).toList();
    }

    @Test
    void faturaDentroDeSeteDiasSomaParcelasDoMesmoVencimento() {
        var resposta = AlertasCalculator.calcular(HOJE,
                List.of(new CartaoInfo(3L, "Nubank")),
                List.of(
                        new SaidaInfo(1L, "TV (1/3)", "outros", bd("300.00"), HOJE.plusDays(3), 3L, null),
                        new SaidaInfo(2L, "Mercado", "alimentacao", bd("150.50"), HOJE.plusDays(3), 3L, null),
                        // Next month's bill must not leak into this alert.
                        new SaidaInfo(3L, "TV (2/3)", "outros", bd("300.00"), HOJE.plusDays(33), 3L, null)),
                List.of(), List.of());

        List<Alerta> faturas = doTipo(resposta.alertas(), "FATURA_CARTAO");
        assertEquals(1, faturas.size());
        Alerta fatura = faturas.get(0);
        assertEquals("fatura:3:2026-12-25", fatura.id());
        assertEquals(bd("450.50"), fatura.valor());
        assertEquals(3, fatura.diasRestantes());
        assertEquals("warning", fatura.gravidade());
        assertEquals("/cartoes", fatura.rota());
        // Card installments are not also reported as upcoming bills.
        assertTrue(doTipo(resposta.alertas(), "CONTA_FUTURA").isEmpty());
    }

    @Test
    void faturaVencendoHojeOuAmanhaEhDangerEForaDaJanelaNaoAlerta() {
        var resposta = AlertasCalculator.calcular(HOJE,
                List.of(new CartaoInfo(1L, "A"), new CartaoInfo(2L, "B"), new CartaoInfo(3L, "C")),
                List.of(
                        new SaidaInfo(1L, "x", "outros", bd("10.00"), HOJE.plusDays(1), 1L, null),
                        new SaidaInfo(2L, "y", "outros", bd("20.00"), HOJE.plusDays(8), 2L, null)),
                List.of(), List.of());

        List<Alerta> faturas = doTipo(resposta.alertas(), "FATURA_CARTAO");
        // Card B is 8 days out, card C has no bill at all.
        assertEquals(1, faturas.size());
        assertEquals("danger", faturas.get(0).gravidade());
        assertTrue(faturas.get(0).titulo().contains("vence amanhã"));
    }

    @Test
    void contasFuturasProximasSemCartaoNemMeta() {
        var resposta = AlertasCalculator.calcular(HOJE, List.of(),
                List.of(
                        saida(1L, "Aluguel", "moradia", "1500.00", HOJE.plusDays(5)),
                        saida(2L, "Internet", "moradia", "120.00", HOJE),
                        saida(3L, "Longe", "outros", "50.00", HOJE.plusDays(8)),
                        saida(4L, "Passada", "outros", "50.00", HOJE.minusDays(1)),
                        new SaidaInfo(5L, "Aporte", "metas", bd("200.00"), HOJE.plusDays(2), null, 9L)),
                List.of(), List.of());

        List<Alerta> contas = doTipo(resposta.alertas(), "CONTA_FUTURA");
        assertEquals(2, contas.size());
        // Sorted by severity then date: today's bill (warning) first.
        assertEquals("conta:2:2026-12-22", contas.get(0).id());
        assertEquals("warning", contas.get(0).gravidade());
        assertEquals(0, contas.get(0).diasRestantes());
        assertEquals("info", contas.get(1).gravidade());
        assertEquals("/saidas", contas.get(1).rota());
    }

    @Test
    void orcamentoEm80WarningE100DangerIgnorandoGastoFuturo() {
        var resposta = AlertasCalculator.calcular(HOJE, List.of(),
                List.of(
                        saida(1L, "Mercado", "alimentacao", "850.00", HOJE.minusDays(2)),
                        saida(2L, "Restaurante", "lazer", "320.00", HOJE.minusDays(1)),
                        // Future-dated: not "spent" yet, must not push lazer over.
                        saida(3L, "Show", "lazer", "500.00", HOJE.plusDays(4)),
                        saida(4L, "Ônibus", "transporte", "100.00", HOJE.minusDays(3))),
                List.of(),
                List.of(
                        new OrcamentoInfo("alimentacao", bd("1000.00")),
                        new OrcamentoInfo("lazer", bd("300.00")),
                        new OrcamentoInfo("transporte", bd("500.00"))));

        List<Alerta> orcamentos = doTipo(resposta.alertas(), "ORCAMENTO");
        assertEquals(2, orcamentos.size());
        Alerta lazer = orcamentos.stream()
                .filter(a -> a.id().contains("lazer")).findFirst().orElseThrow();
        assertEquals("danger", lazer.gravidade());
        assertEquals("orcamento:lazer:2026-12:100", lazer.id());
        assertEquals(bd("106.67"), lazer.percentual());
        Alerta alimentacao = orcamentos.stream()
                .filter(a -> a.id().contains("alimentacao")).findFirst().orElseThrow();
        assertEquals("warning", alimentacao.gravidade());
        assertEquals(bd("85.00"), alimentacao.percentual());
    }

    @Test
    void resumoSemanalUltimosSeteDiasIncluindoHoje() {
        var resposta = AlertasCalculator.calcular(HOJE, List.of(),
                List.of(
                        saida(1L, "Mercado", "alimentacao", "400.00", HOJE.minusDays(6)),
                        saida(2L, "Antiga", "outros", "999.00", HOJE.minusDays(7)),
                        new SaidaInfo(3L, "Aporte", "metas", bd("200.00"), HOJE, null, 9L)),
                List.of(
                        new EntradaInfo(bd("1000.00"), HOJE),
                        new EntradaInfo(bd("500.00"), HOJE.minusDays(7))),
                List.of());

        List<Alerta> resumo = doTipo(resposta.alertas(), "RESUMO_SEMANAL");
        assertEquals(1, resumo.size());
        assertEquals("resumo-semanal:2026-12-22", resumo.get(0).id());
        assertEquals(bd("600.00"), resumo.get(0).valor());
        assertEquals("info", resumo.get(0).gravidade());
    }

    @Test
    void semMovimentoSemanaNaoGeraResumoNemAlertas() {
        var resposta = AlertasCalculator.calcular(HOJE, List.of(), List.of(), List.of(), List.of());
        assertEquals(HOJE, resposta.dataReferencia());
        assertTrue(resposta.alertas().isEmpty());
    }

    @Test
    void ordenaDangerAntesDeWarningAntesDeInfo() {
        var resposta = AlertasCalculator.calcular(HOJE,
                List.of(new CartaoInfo(1L, "A")),
                List.of(
                        new SaidaInfo(1L, "x", "outros", bd("10.00"), HOJE.plusDays(1), 1L, null),
                        saida(2L, "Conta", "moradia", "90.00", HOJE.plusDays(6)),
                        saida(3L, "Mercado", "alimentacao", "900.00", HOJE.minusDays(1))),
                List.of(new EntradaInfo(bd("2000.00"), HOJE)),
                List.of(new OrcamentoInfo("alimentacao", bd("1000.00"))));

        List<String> gravidades = resposta.alertas().stream().map(Alerta::gravidade).toList();
        assertEquals(List.of("danger", "warning", "info", "info"), gravidades);
    }
}
