package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.AlertasResponse;
import com.finanzas.finanzas.dto.AlertasResponse.Alerta;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure calculation behind {@code GET /api/alertas}: no database, no clock,
 * no Spring — {@link AlertasService} loads the user's data and this class
 * decides which proactive alerts exist today.
 *
 * <p>Rules (windows are inclusive of today):
 * <ul>
 *   <li><b>FATURA_CARTAO</b> — a card whose next bill (sum of its
 *       installments dated on the earliest upcoming due date; installment
 *       rows carry the bill's due date, see {@code CartaoService}) falls
 *       within the next {@value #JANELA_DIAS} days. Cards with no upcoming
 *       installment produce no alert: there is no bill to warn about.</li>
 *   <li><b>CONTA_FUTURA</b> — each non-card expense (goal contributions
 *       excluded) dated within the next {@value #JANELA_DIAS} days, capped
 *       at the {@value #MAX_CONTAS_FUTURAS} nearest so the bell never floods.</li>
 *   <li><b>ORCAMENTO</b> — current-month spending per budgeted category at
 *       80%+ of the limit ({@code warning}) or 100%+ ({@code danger}).
 *       Only expenses dated up to today count as "spent"; future-dated
 *       rows are already covered by the two alerts above. Thresholds
 *       compare exact amounts, not the rounded percentage.</li>
 *   <li><b>RESUMO_SEMANAL</b> — income vs. expenses (goal contributions
 *       excluded) over the last 7 days including today; emitted only when
 *       there was some movement. Its id carries today's date, so it shows
 *       up unread once a day instead of staying read forever.</li>
 * </ul>
 */
public final class AlertasCalculator {

    public static final int JANELA_DIAS = 7;
    static final int MAX_CONTAS_FUTURAS = 10;

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal LIMIAR_ORCAMENTO = BigDecimal.valueOf(80);
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM");

    private static final Map<String, String> ROTULOS_CATEGORIA = Map.of(
            "moradia", "Moradia",
            "alimentacao", "Alimentação",
            "transporte", "Transporte",
            "lazer", "Lazer",
            "saude", "Saúde",
            "educacao", "Educação",
            "assinaturas", "Assinaturas",
            "outros", "Outros",
            "metas", "Metas");

    /** Minimal card view the calculator needs. */
    public record CartaoInfo(Long id, String nome) {}

    /** Minimal expense view; {@code cartaoId}/{@code metaId} may be null. */
    public record SaidaInfo(Long id, String descricao, String categoria, BigDecimal valor,
                            LocalDate data, Long cartaoId, Long metaId) {}

    /** Minimal income view. */
    public record EntradaInfo(BigDecimal valor, LocalDate data) {}

    /** Minimal budget view. */
    public record OrcamentoInfo(String categoria, BigDecimal limite) {}

    private AlertasCalculator() {}

    public static AlertasResponse calcular(LocalDate hoje,
                                           List<CartaoInfo> cartoes,
                                           List<SaidaInfo> saidas,
                                           List<EntradaInfo> entradas,
                                           List<OrcamentoInfo> orcamentos) {
        List<Alerta> alertas = new ArrayList<>();
        alertas.addAll(faturas(hoje, cartoes, saidas));
        alertas.addAll(contasFuturas(hoje, saidas));
        alertas.addAll(orcamentos(hoje, saidas, orcamentos));
        resumoSemanal(hoje, entradas, saidas).ifPresent(alertas::add);

        alertas.sort(Comparator
                .comparingInt((Alerta a) -> ordemGravidade(a.gravidade()))
                .thenComparing(Alerta::data, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Alerta::id));
        return new AlertasResponse(hoje, List.copyOf(alertas));
    }

    private static List<Alerta> faturas(LocalDate hoje, List<CartaoInfo> cartoes,
                                        List<SaidaInfo> saidas) {
        LocalDate limite = hoje.plusDays(JANELA_DIAS);
        List<Alerta> alertas = new ArrayList<>();
        for (CartaoInfo cartao : cartoes) {
            // Earliest upcoming due date for this card, then sum every
            // installment landing on that same date = the bill total.
            LocalDate vencimento = saidas.stream()
                    .filter(s -> cartao.id() != null && cartao.id().equals(s.cartaoId()))
                    .map(SaidaInfo::data)
                    .filter(d -> !d.isBefore(hoje) && !d.isAfter(limite))
                    .min(Comparator.naturalOrder())
                    .orElse(null);
            if (vencimento == null) {
                continue;
            }
            BigDecimal total = saidas.stream()
                    .filter(s -> cartao.id().equals(s.cartaoId()) && vencimento.equals(s.data()))
                    .map(SaidaInfo::valor)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (total.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            int dias = diasEntre(hoje, vencimento);
            alertas.add(new Alerta(
                    "fatura:" + cartao.id() + ":" + vencimento,
                    "FATURA_CARTAO",
                    dias <= 2 ? "danger" : "warning",
                    "Fatura do cartão " + cartao.nome() + " " + quandoVence(dias),
                    "A fatura de " + moeda(total) + " vence em " + vencimento.format(DATA_BR)
                            + " (" + faltam(dias) + ").",
                    dinheiro(total),
                    vencimento,
                    dias,
                    null,
                    "/cartoes"));
        }
        return alertas;
    }

    private static List<Alerta> contasFuturas(LocalDate hoje, List<SaidaInfo> saidas) {
        LocalDate limite = hoje.plusDays(JANELA_DIAS);
        return saidas.stream()
                .filter(s -> s.cartaoId() == null && s.metaId() == null)
                .filter(s -> !s.data().isBefore(hoje) && !s.data().isAfter(limite))
                .sorted(Comparator.comparing(SaidaInfo::data)
                        .thenComparing(SaidaInfo::valor, Comparator.reverseOrder()))
                .limit(MAX_CONTAS_FUTURAS)
                .map(s -> {
                    int dias = diasEntre(hoje, s.data());
                    String descricao = s.descricao() == null || s.descricao().isBlank()
                            ? rotulo(s.categoria()) : s.descricao().trim();
                    return new Alerta(
                            "conta:" + s.id() + ":" + s.data(),
                            "CONTA_FUTURA",
                            dias <= 2 ? "warning" : "info",
                            descricao + " " + quandoVence(dias),
                            moeda(s.valor()) + " em " + s.data().format(DATA_BR)
                                    + " (" + faltam(dias) + ").",
                            dinheiro(s.valor()),
                            s.data(),
                            dias,
                            null,
                            "/saidas");
                })
                .toList();
    }

    private static List<Alerta> orcamentos(LocalDate hoje, List<SaidaInfo> saidas,
                                           List<OrcamentoInfo> orcamentos) {
        YearMonth mes = YearMonth.from(hoje);
        Map<String, BigDecimal> gastoPorCategoria = new LinkedHashMap<>();
        saidas.stream()
                .filter(s -> YearMonth.from(s.data()).equals(mes) && !s.data().isAfter(hoje))
                .forEach(s -> gastoPorCategoria.merge(
                        s.categoria() == null || s.categoria().isBlank() ? "outros" : s.categoria(),
                        s.valor(), BigDecimal::add));

        List<Alerta> alertas = new ArrayList<>();
        for (OrcamentoInfo orcamento : orcamentos) {
            BigDecimal limite = orcamento.limite();
            if (limite == null || limite.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal gasto = gastoPorCategoria.getOrDefault(orcamento.categoria(), BigDecimal.ZERO);
            boolean estourou = gasto.compareTo(limite) >= 0 && gasto.compareTo(BigDecimal.ZERO) > 0;
            boolean perto = gasto.multiply(CEM).compareTo(limite.multiply(LIMIAR_ORCAMENTO)) >= 0;
            if (!perto) {
                continue;
            }
            BigDecimal percentual = gasto.divide(limite, 4, RoundingMode.HALF_UP)
                    .multiply(CEM).setScale(2, RoundingMode.HALF_UP);
            String nome = rotulo(orcamento.categoria());
            alertas.add(new Alerta(
                    "orcamento:" + orcamento.categoria() + ":" + mes + ":" + (estourou ? "100" : "80"),
                    "ORCAMENTO",
                    estourou ? "danger" : "warning",
                    estourou
                            ? "Orçamento de " + nome + " estourado"
                            : "Orçamento de " + nome + " quase no limite",
                    estourou
                            ? "Você gastou " + moeda(gasto) + " de " + moeda(limite)
                                    + " neste mês (excedeu " + moeda(gasto.subtract(limite)) + ")."
                            : percentual.setScale(0, RoundingMode.HALF_UP) + "% usado neste mês. Restam "
                                    + moeda(limite.subtract(gasto)) + " de " + moeda(limite) + ".",
                    dinheiro(gasto),
                    null,
                    null,
                    percentual,
                    "/orcamentos"));
        }
        return alertas;
    }

    private static java.util.Optional<Alerta> resumoSemanal(LocalDate hoje,
                                                            List<EntradaInfo> entradas,
                                                            List<SaidaInfo> saidas) {
        LocalDate inicio = hoje.minusDays(JANELA_DIAS - 1L);
        BigDecimal totalEntradas = entradas.stream()
                .filter(e -> !e.data().isBefore(inicio) && !e.data().isAfter(hoje))
                .map(EntradaInfo::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalSaidas = saidas.stream()
                .filter(s -> s.metaId() == null)
                .filter(s -> !s.data().isBefore(inicio) && !s.data().isAfter(hoje))
                .map(SaidaInfo::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalEntradas.compareTo(BigDecimal.ZERO) == 0
                && totalSaidas.compareTo(BigDecimal.ZERO) == 0) {
            return java.util.Optional.empty();
        }
        BigDecimal saldo = totalEntradas.subtract(totalSaidas);
        return java.util.Optional.of(new Alerta(
                "resumo-semanal:" + hoje,
                "RESUMO_SEMANAL",
                saldo.compareTo(BigDecimal.ZERO) < 0 ? "warning" : "info",
                "Resumo dos últimos 7 dias",
                "Entraram " + moeda(totalEntradas) + " e saíram " + moeda(totalSaidas)
                        + " (saldo de " + moeda(saldo) + ").",
                dinheiro(saldo),
                hoje,
                null,
                null,
                "/relatorios"));
    }

    private static int ordemGravidade(String gravidade) {
        return switch (gravidade) {
            case "danger" -> 0;
            case "warning" -> 1;
            default -> 2;
        };
    }

    private static int diasEntre(LocalDate hoje, LocalDate data) {
        return (int) ChronoUnit.DAYS.between(hoje, data);
    }

    private static String quandoVence(int dias) {
        return switch (dias) {
            case 0 -> "vence hoje";
            case 1 -> "vence amanhã";
            default -> "vence em " + dias + " dias";
        };
    }

    private static String faltam(int dias) {
        return switch (dias) {
            case 0 -> "hoje";
            case 1 -> "amanhã";
            default -> "faltam " + dias + " dias";
        };
    }

    private static String rotulo(String categoria) {
        return ROTULOS_CATEGORIA.getOrDefault(categoria, "Outros");
    }

    private static String moeda(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(valor);
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
