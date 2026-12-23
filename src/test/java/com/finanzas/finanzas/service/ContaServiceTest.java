package com.finanzas.finanzas.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.finanzas.finanzas.model.MembroEspaco;
import com.finanzas.finanzas.repository.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ContaServiceTest {
    private static final Instant AGORA = Instant.parse("2026-12-23T12:00:00Z");
    private final AssinaturaService assinaturaService = mock(AssinaturaService.class);
    private final EspacoService espacoService = mock(EspacoService.class);
    private final MembroEspacoRepository membros = mock(MembroEspacoRepository.class);
    private final ConviteEspacoRepository convites = mock(ConviteEspacoRepository.class);
    private final EntradaRepository entradas = mock(EntradaRepository.class);
    private final SaidaRepository saidas = mock(SaidaRepository.class);
    private final MetaFinanceiraRepository metas = mock(MetaFinanceiraRepository.class);
    private final OrcamentoRepository orcamentos = mock(OrcamentoRepository.class);
    private final RecorrenteTransacaoRepository recorrentes = mock(RecorrenteTransacaoRepository.class);
    private final CartaoRepository cartoes = mock(CartaoRepository.class);
    private final PreferenciaDashboardRepository preferencias = mock(PreferenciaDashboardRepository.class);
    private final VinculoWhatsappRepository vinculos = mock(VinculoWhatsappRepository.class);
    private final AssinaturaRepository assinaturas = mock(AssinaturaRepository.class);

    private ContaService service() {
        return new ContaService(assinaturaService, espacoService, membros, convites, entradas,
                saidas, metas, orcamentos, recorrentes, cartoes, preferencias, vinculos,
                assinaturas, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void excluiTudoDepoisDeCancelarAssinaturaESairDoEspaco() {
        MembroEspaco m = new MembroEspaco();
        m.setEspacoId(7L); m.setUserId("u1");
        when(membros.findByUserIdOrderByEntrouEmAsc("u1")).thenReturn(List.of(m));
        service().excluir("u1", "a@b.com", "EXCLUIR", AGORA.getEpochSecond() - 60);
        var ordem = inOrder(assinaturaService, espacoService, saidas);
        ordem.verify(assinaturaService).cancelarParaExclusao("u1");
        ordem.verify(espacoService).sair("u1", 7L);
        ordem.verify(saidas).deleteByUserId("u1");
        verify(entradas).deleteByUserId("u1");
        verify(metas).deleteByUserId("u1");
        verify(cartoes).deleteByUserId("u1");
        verify(vinculos).deleteByUserId("u1");
        verify(convites).deleteByEmailConvidadoIgnoreCase("a@b.com");
        verify(assinaturas).deleteByUserId("u1");
    }

    @Test
    void exigeConfirmacaoEReautenticacaoRecente() {
        assertThrows(ResponseStatusException.class,
                () -> service().excluir("u1", "a@b.com", "excluir", AGORA.getEpochSecond()));
        assertThrows(ResponseStatusException.class,
                () -> service().excluir("u1", "a@b.com", "EXCLUIR", AGORA.getEpochSecond() - 3600));
        verifyNoInteractions(assinaturaService, saidas);
    }
}
