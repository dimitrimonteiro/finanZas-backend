package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.AlertasResponse;
import com.finanzas.finanzas.repository.CartaoRepository;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.OrcamentoRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.service.AlertasCalculator.CartaoInfo;
import com.finanzas.finanzas.service.AlertasCalculator.EntradaInfo;
import com.finanzas.finanzas.service.AlertasCalculator.OrcamentoInfo;
import com.finanzas.finanzas.service.AlertasCalculator.SaidaInfo;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Loads only the window {@link AlertasCalculator} needs — expenses from the
 * start of the current month / last 7 days (whichever is earlier) through
 * the next {@value AlertasCalculator#JANELA_DIAS} days, income from the last
 * 7 days — always scoped to the given user id (taken from the token by the
 * controller, never from the request).
 */
@Service
public class AlertasService {

    private final CartaoRepository cartaoRepository;
    private final SaidaRepository saidaRepository;
    private final EntradaRepository entradaRepository;
    private final OrcamentoRepository orcamentoRepository;
    private final Clock clock;

    public AlertasService(CartaoRepository cartaoRepository,
                          SaidaRepository saidaRepository,
                          EntradaRepository entradaRepository,
                          OrcamentoRepository orcamentoRepository,
                          Clock clock) {
        this.cartaoRepository = cartaoRepository;
        this.saidaRepository = saidaRepository;
        this.entradaRepository = entradaRepository;
        this.orcamentoRepository = orcamentoRepository;
        this.clock = clock;
    }

    public AlertasResponse alertasDoUsuario(String userId) {
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicioSemana = hoje.minusDays(AlertasCalculator.JANELA_DIAS - 1L);
        LocalDate inicioSaidas = YearMonth.from(hoje).atDay(1).isBefore(inicioSemana)
                ? YearMonth.from(hoje).atDay(1) : inicioSemana;

        return AlertasCalculator.calcular(
                hoje,
                cartaoRepository.findByUserId(userId).stream()
                        .map(c -> new CartaoInfo(c.getId(), c.getNome()))
                        .toList(),
                saidaRepository
                        .findByUserIdAndDataBetween(userId, inicioSaidas,
                                hoje.plusDays(AlertasCalculator.JANELA_DIAS))
                        .stream()
                        .map(s -> new SaidaInfo(s.getId(), s.getDescricao(), s.getCategoria(),
                                s.getValor(), s.getData(), s.getCartaoId(), s.getMetaId()))
                        .toList(),
                entradaRepository.findByUserIdAndDataBetween(userId, inicioSemana, hoje).stream()
                        .map(e -> new EntradaInfo(e.getValor(), e.getData()))
                        .toList(),
                orcamentoRepository.findByUserId(userId).stream()
                        .map(o -> new OrcamentoInfo(o.getCategoria(), o.getLimite()))
                        .toList());
    }
}
