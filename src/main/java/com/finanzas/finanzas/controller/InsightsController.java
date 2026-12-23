package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.InsightsResponse;
import com.finanzas.finanzas.dto.ProjecaoResponse;
import com.finanzas.finanzas.dto.RelatorioMensalResponse;
import com.finanzas.finanzas.repository.RecorrenteTransacaoRepository;
import com.finanzas.finanzas.repository.MetaFinanceiraRepository;
import com.finanzas.finanzas.repository.CartaoRepository;
import com.finanzas.finanzas.service.ProjecaoCalculator;
import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.OrcamentoRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.AssinaturaService;
import com.finanzas.finanzas.service.EspacoService;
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

/**
 * Monthly insights: {@code GET /api/insights/resumo?mes=YYYY-MM}
 * (defaults to the current month). Everything is scoped to the current
 * user — web JWT or linked WhatsApp bot — and the aggregation itself lives
 * in the pure {@link InsightsCalculator}.
 *
 * <p>Both endpoints accept {@code ?escopo=pessoal|compartilhado|tudo}
 * (default {@code tudo}) and {@code ?espacoId=}. Budgets and recurring
 * transactions are personal-only, so they only count when the scope
 * includes personal records.
 */
@RestController
@RequestMapping("/api/insights")
public class InsightsController {

    private final EntradaRepository entradaRepository;
    private final SaidaRepository saidaRepository;
    private final OrcamentoRepository orcamentoRepository;
    private final RecorrenteTransacaoRepository recorrenteRepository;
    private final MetaFinanceiraRepository metaRepository;
    private final CartaoRepository cartaoRepository;
    private final EspacoService espacos;
    private final AssinaturaService assinaturas;
    private final Clock clock;

    public InsightsController(EntradaRepository entradaRepository,
                              SaidaRepository saidaRepository,
                              OrcamentoRepository orcamentoRepository,
                              RecorrenteTransacaoRepository recorrenteRepository,
                              MetaFinanceiraRepository metaRepository,
                              CartaoRepository cartaoRepository,
                              EspacoService espacos,
                              AssinaturaService assinaturas,
                              Clock clock) {
        this.entradaRepository = entradaRepository;
        this.saidaRepository = saidaRepository;
        this.orcamentoRepository = orcamentoRepository;
        this.recorrenteRepository = recorrenteRepository;
        this.metaRepository = metaRepository;
        this.cartaoRepository = cartaoRepository;
        this.espacos = espacos;
        this.assinaturas = assinaturas;
        this.clock = clock;
    }

    @GetMapping("/resumo")
    public InsightsResponse resumo(@RequestParam(required = false) String mes,
                                   @RequestParam(required = false) String escopo,
                                   @RequestParam(required = false) Long espacoId) {
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        YearMonth mesAtual = parseMes(mes);
        YearMonth mesAnterior = mesAtual.minusMonths(1);

        List<LimiteOrcamento> orcamentos = !consulta.incluiPessoal() ? List.of()
                : orcamentoRepository.findByUserId(userId).stream()
                        .map(o -> new LimiteOrcamento(o.getCategoria(), o.getLimite()))
                        .toList();

        return InsightsCalculator.calcular(
                mesAtual,
                entradas(userId, consulta, mesAtual),
                saidas(userId, consulta, mesAtual),
                entradas(userId, consulta, mesAnterior),
                saidas(userId, consulta, mesAnterior),
                orcamentos);
    }

    @GetMapping("/projecao")
    public ProjecaoResponse projecao(@RequestParam(defaultValue = "6") int meses,
                                     @RequestParam(required = false) String escopo,
                                     @RequestParam(required = false) Long espacoId) {
        if (meses < 1 || meses > 24) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "meses deve estar entre 1 e 24.");
        assinaturas.exigirPro(UsuarioAtual.uid(), UsuarioAtual.email(), "Projeção dos próximos meses");
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        var entradas = entradaRepository.findNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds()).stream()
            .map(e -> new ProjecaoCalculator.Lanc(e.getData(), e.getValor())).toList();
        var saidas = saidaRepository.findNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds()).stream()
            .map(e -> new ProjecaoCalculator.Lanc(e.getData(), e.getValor())).toList();
        var recorrentes = !consulta.incluiPessoal() ? List.<ProjecaoCalculator.Recorrente>of()
            : recorrenteRepository.findByUserIdAndAtivaTrue(userId).stream()
            .map(r -> new ProjecaoCalculator.Recorrente(r.getTipoTransacao(), r.getValor(), r.getDiaVencimento())).toList();
        return ProjecaoCalculator.calcular(java.time.LocalDate.now(clock), meses, entradas, saidas, recorrentes);
    }


    @GetMapping("/relatorio-mensal")
    public RelatorioMensalResponse relatorioMensal(@RequestParam(required = false) String mes,
                                                   @RequestParam(required = false) String escopo,
                                                   @RequestParam(required = false) Long espacoId) {
        assinaturas.exigirPro(UsuarioAtual.uid(), UsuarioAtual.email(), "Relatório mensal em PDF");
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        YearMonth ym = parseMes(mes);
        InsightsResponse resumo = resumo(mes, escopo, espacoId);
        var saidasMes = saidaRepository.findNoEscopoEDataBetween(userId, consulta.incluiPessoal(), consulta.espacoIds(), ym.atDay(1), ym.atEndOfMonth());
        var todasSaidas = saidaRepository.findNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds());
        java.time.LocalDate hoje = java.time.LocalDate.now(clock);
        var metas = metaRepository.findNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds()).stream().map(m -> {
            java.math.BigDecimal objetivo = m.getValorObjetivo() == null ? java.math.BigDecimal.ZERO : m.getValorObjetivo();
            java.math.BigDecimal atual = m.getValorAtual() == null ? java.math.BigDecimal.ZERO : m.getValorAtual();
            java.math.BigDecimal pct = objetivo.signum() == 0 ? java.math.BigDecimal.ZERO : atual.multiply(java.math.BigDecimal.valueOf(100)).divide(objetivo, 2, java.math.RoundingMode.HALF_UP);
            java.math.BigDecimal aportes = saidasMes.stream().filter(x -> m.getId().equals(x.getMetaId())).map(Saida::getValor).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            return new RelatorioMensalResponse.Meta(m.getNomeMeta(), objetivo, atual, pct, aportes, m.getDataLimite());
        }).toList();
        var cartoes = !consulta.incluiPessoal() ? List.<RelatorioMensalResponse.CartaoResumo>of() : cartaoRepository.findByUserId(userId).stream().map(c -> {
            var doCartao = todasSaidas.stream().filter(x -> c.getId().equals(x.getCartaoId())).toList();
            java.math.BigDecimal fatura = doCartao.stream().filter(x -> YearMonth.from(x.getData()).equals(ym)).map(Saida::getValor).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            var futuras = doCartao.stream().filter(x -> !x.getData().isBefore(hoje)).toList();
            java.math.BigDecimal totalFuturas = futuras.stream().map(Saida::getValor).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            return new RelatorioMensalResponse.CartaoResumo(c.getNome(), c.getLimite(), fatura, totalFuturas, futuras.size(), c.getLimite().subtract(totalFuturas), c.getDiaFechamento(), c.getDiaVencimento());
        }).toList();
        return new RelatorioMensalResponse(ym.toString(), resumo, metas, cartoes, projecao(3, escopo, espacoId));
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

    private List<Lancamento> entradas(String userId, EspacoService.Consulta consulta, YearMonth mes) {
        return entradaRepository
                .findNoEscopoEDataBetween(userId, consulta.incluiPessoal(), consulta.espacoIds(),
                        mes.atDay(1), mes.atEndOfMonth())
                .stream()
                .map((Entrada e) -> new Lancamento(e.getCategoria(), e.getValor()))
                .toList();
    }

    private List<Lancamento> saidas(String userId, EspacoService.Consulta consulta, YearMonth mes) {
        return saidaRepository
                .findNoEscopoEDataBetween(userId, consulta.incluiPessoal(), consulta.espacoIds(),
                        mes.atDay(1), mes.atEndOfMonth())
                .stream()
                .map((Saida s) -> new Lancamento(s.getCategoria(), s.getValor()))
                .toList();
    }
}
