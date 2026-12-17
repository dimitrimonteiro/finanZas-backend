package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.InsightsResponse;
import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.OrcamentoRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.InsightsCalculator;
import com.finanzas.finanzas.service.InsightsCalculator.Lancamento;
import com.finanzas.finanzas.service.InsightsCalculator.LimiteOrcamento;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Monthly insights: {@code GET /api/insights/resumo?mes=YYYY-MM}
 * (defaults to the current month). Everything is scoped to the current
 * user — web JWT or linked WhatsApp bot — and the aggregation itself lives
 * in the pure {@link InsightsCalculator}.
 */
@RestController
@RequestMapping("/api/insights")
@Tag(name = "Insights", description = "Resumo mensal e indicadores financeiros")
public class InsightsController {

    private final EntradaRepository entradaRepository;
    private final SaidaRepository saidaRepository;
    private final OrcamentoRepository orcamentoRepository;
    private final Clock clock;

    public InsightsController(EntradaRepository entradaRepository,
                              SaidaRepository saidaRepository,
                              OrcamentoRepository orcamentoRepository,
                              Clock clock) {
        this.entradaRepository = entradaRepository;
        this.saidaRepository = saidaRepository;
        this.orcamentoRepository = orcamentoRepository;
        this.clock = clock;
    }

    @GetMapping("/resumo")
    public InsightsResponse resumo(@RequestParam(required = false) String mes) {
        String userId = UsuarioAtual.uid();
        YearMonth mesAtual = parseMes(mes);
        YearMonth mesAnterior = mesAtual.minusMonths(1);

        List<LimiteOrcamento> orcamentos = orcamentoRepository.findByUserId(userId).stream()
                .map(o -> new LimiteOrcamento(o.getCategoria(), o.getLimite()))
                .toList();

        return InsightsCalculator.calcular(
                mesAtual,
                entradas(userId, mesAtual),
                saidas(userId, mesAtual),
                entradas(userId, mesAnterior),
                saidas(userId, mesAnterior),
                orcamentos);
    }

    private YearMonth parseMes(String mes) {
        if (mes == null || mes.isBlank()) {
            return YearMonth.now(clock);
        }
        try {
            if (!mes.matches("\\d{4}-\\d{2}")) {
                throw new DateTimeParseException("formato", mes, 0);
            }
            return YearMonth.parse(mes);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Parâmetro mes inválido; use o formato YYYY-MM.");
        }
    }

    private List<Lancamento> entradas(String userId, YearMonth mes) {
        return entradaRepository
                .findByUserIdAndDataBetween(userId, mes.atDay(1), mes.atEndOfMonth())
                .stream()
                .map((Entrada e) -> new Lancamento(e.getCategoria(), e.getValor()))
                .toList();
    }

    private List<Lancamento> saidas(String userId, YearMonth mes) {
        return saidaRepository
                .findByUserIdAndDataBetween(userId, mes.atDay(1), mes.atEndOfMonth())
                .stream()
                .map((Saida s) -> new Lancamento(s.getCategoria(), s.getValor()))
                .toList();
    }
}
