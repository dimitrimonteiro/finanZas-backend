package com.finanzas.finanzas.service;

import com.finanzas.finanzas.repository.*;
import java.time.Clock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * LGPD account deletion: cancels any Pro subscription at Mercado Pago
 * first (aborting if that fails), leaves shared spaces (ownership
 * transfers to the partner, solo spaces are erased), then deletes every
 * personal record. The Firebase Auth user is deleted by the client
 * right after this succeeds.
 */
@Service
public class ContaService {

    static final long REAUTH_MAX_SEGUNDOS = 600;

    private final AssinaturaService assinaturaService;
    private final EspacoService espacoService;
    private final MembroEspacoRepository membros;
    private final ConviteEspacoRepository convites;
    private final EntradaRepository entradas;
    private final SaidaRepository saidas;
    private final MetaFinanceiraRepository metas;
    private final OrcamentoRepository orcamentos;
    private final RecorrenteTransacaoRepository recorrentes;
    private final CartaoRepository cartoes;
    private final PreferenciaDashboardRepository preferencias;
    private final VinculoWhatsappRepository vinculos;
    private final AssinaturaRepository assinaturas;
    private final Clock clock;

    public ContaService(AssinaturaService assinaturaService, EspacoService espacoService,
            MembroEspacoRepository membros, ConviteEspacoRepository convites,
            EntradaRepository entradas, SaidaRepository saidas, MetaFinanceiraRepository metas,
            OrcamentoRepository orcamentos, RecorrenteTransacaoRepository recorrentes,
            CartaoRepository cartoes, PreferenciaDashboardRepository preferencias,
            VinculoWhatsappRepository vinculos, AssinaturaRepository assinaturas, Clock clock) {
        this.assinaturaService = assinaturaService;
        this.espacoService = espacoService;
        this.membros = membros;
        this.convites = convites;
        this.entradas = entradas;
        this.saidas = saidas;
        this.metas = metas;
        this.orcamentos = orcamentos;
        this.recorrentes = recorrentes;
        this.cartoes = cartoes;
        this.preferencias = preferencias;
        this.vinculos = vinculos;
        this.assinaturas = assinaturas;
        this.clock = clock;
    }

    @Transactional
    public void excluir(String userId, String email, String confirmacao, Long authTime) {
        if (!"EXCLUIR".equals(confirmacao)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Digite EXCLUIR para confirmar a exclusão da conta.");
        }
        long agora = clock.instant().getEpochSecond();
        if (authTime == null || agora - authTime > REAUTH_MAX_SEGUNDOS || authTime > agora + 60) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Confirme sua identidade de novo para excluir a conta.");
        }
        // 1) Stop future charges before erasing anything.
        assinaturaService.cancelarParaExclusao(userId);
        // 2) Leave shared spaces: partner keeps the space and their records.
        membros.findByUserIdOrderByEntrouEmAsc(userId)
                .forEach(m -> espacoService.sair(userId, m.getEspacoId()));
        // 3) Erase personal data.
        saidas.deleteByUserId(userId);
        entradas.deleteByUserId(userId);
        metas.deleteByUserId(userId);
        orcamentos.deleteByUserId(userId);
        recorrentes.deleteByUserId(userId);
        cartoes.deleteByUserId(userId);
        preferencias.deleteByUserId(userId);
        vinculos.deleteByUserId(userId);
        convites.deleteByCriadoPorUserId(userId);
        convites.deleteByAceitoPorUserId(userId);
        if (email != null && !email.isBlank()) convites.deleteByEmailConvidadoIgnoreCase(email);
        membros.deleteByUserId(userId);
        assinaturas.deleteByUserId(userId);
    }
}
