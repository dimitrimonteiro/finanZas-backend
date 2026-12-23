package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.ConviteEspacoResponse;
import com.finanzas.finanzas.dto.EspacoResponse;
import com.finanzas.finanzas.model.ConviteEspaco;
import com.finanzas.finanzas.model.EspacoCompartilhado;
import com.finanzas.finanzas.model.MembroEspaco;
import com.finanzas.finanzas.model.PapelEspaco;
import com.finanzas.finanzas.model.StatusConvite;
import com.finanzas.finanzas.repository.ConviteEspacoRepository;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.EspacoCompartilhadoRepository;
import com.finanzas.finanzas.repository.MembroEspacoRepository;
import com.finanzas.finanzas.repository.MetaFinanceiraRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Isolation and lifecycle of shared spaces, against in-memory fakes of the
 * repositories (Mockito answers backed by lists) — no database needed.
 */
class EspacoServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    /** Settable clock so invite expiry can be exercised. */
    private static final class Relogio extends Clock {
        private Instant instante = Instant.parse("2026-12-22T15:00:00Z");
        void avancar(Duration d) { instante = instante.plus(d); }
        @Override public ZoneId getZone() { return ZONA; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instante; }
    }

    private final Relogio relogio = new Relogio();
    private final List<EspacoCompartilhado> espacosDb = new ArrayList<>();
    private final List<MembroEspaco> membrosDb = new ArrayList<>();
    private final List<ConviteEspaco> convitesDb = new ArrayList<>();
    private final AtomicLong seq = new AtomicLong(1);

    private EntradaRepository entradas;
    private SaidaRepository saidas;
    private MetaFinanceiraRepository metas;
    private EspacoService service;
    private AssinaturaService assinaturas;

    @BeforeEach
    void setUp() {
        EspacoCompartilhadoRepository espacos = mock(EspacoCompartilhadoRepository.class);
        when(espacos.save(any())).thenAnswer(inv -> {
            EspacoCompartilhado e = inv.getArgument(0);
            if (e.getId() == null) e.setId(seq.getAndIncrement());
            if (!espacosDb.contains(e)) espacosDb.add(e);
            return e;
        });
        when(espacos.findById(anyLong())).thenAnswer(inv -> espacosDb.stream()
                .filter(e -> e.getId().equals(inv.<Long>getArgument(0))).findFirst());
        when(espacos.findAllById(anyCollection())).thenAnswer(inv -> {
            Collection<Long> ids = inv.getArgument(0);
            return espacosDb.stream().filter(e -> ids.contains(e.getId())).toList();
        });
        org.mockito.Mockito.doAnswer(inv -> {
            espacosDb.removeIf(e -> e.getId().equals(inv.<Long>getArgument(0)));
            return null;
        }).when(espacos).deleteById(anyLong());

        MembroEspacoRepository membros = mock(MembroEspacoRepository.class);
        when(membros.save(any())).thenAnswer(inv -> {
            MembroEspaco m = inv.getArgument(0);
            if (m.getId() == null) m.setId(seq.getAndIncrement());
            if (!membrosDb.contains(m)) membrosDb.add(m);
            return m;
        });
        when(membros.findByUserIdOrderByEntrouEmAsc(anyString())).thenAnswer(inv ->
                membrosDb.stream().filter(m -> m.getUserId().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(MembroEspaco::getEntrouEm)).toList());
        when(membros.findByEspacoIdOrderByEntrouEmAsc(anyLong())).thenAnswer(inv ->
                membrosDb.stream().filter(m -> m.getEspacoId().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(MembroEspaco::getEntrouEm)
                                .thenComparing(MembroEspaco::getId)).toList());
        when(membros.findByEspacoIdIn(anyCollection())).thenAnswer(inv -> {
            Collection<Long> ids = inv.getArgument(0);
            return membrosDb.stream().filter(m -> ids.contains(m.getEspacoId())).toList();
        });
        when(membros.findByEspacoIdAndUserId(anyLong(), anyString())).thenAnswer(inv ->
                membrosDb.stream()
                        .filter(m -> m.getEspacoId().equals(inv.getArgument(0))
                                && m.getUserId().equals(inv.getArgument(1)))
                        .findFirst());
        when(membros.existsByEspacoIdAndUserId(anyLong(), anyString())).thenAnswer(inv ->
                membrosDb.stream().anyMatch(m -> m.getEspacoId().equals(inv.getArgument(0))
                        && m.getUserId().equals(inv.getArgument(1))));
        when(membros.countByEspacoId(anyLong())).thenAnswer(inv ->
                membrosDb.stream().filter(m -> m.getEspacoId().equals(inv.getArgument(0))).count());
        org.mockito.Mockito.doAnswer(inv -> {
            membrosDb.remove(inv.<MembroEspaco>getArgument(0));
            return null;
        }).when(membros).delete(any(MembroEspaco.class));
        org.mockito.Mockito.doAnswer(inv -> {
            membrosDb.removeIf(m -> m.getEspacoId().equals(inv.<Long>getArgument(0)));
            return null;
        }).when(membros).deleteByEspacoId(anyLong());

        ConviteEspacoRepository convites = mock(ConviteEspacoRepository.class);
        when(convites.save(any())).thenAnswer(inv -> {
            ConviteEspaco c = inv.getArgument(0);
            if (c.getId() == null) c.setId(seq.getAndIncrement());
            if (!convitesDb.contains(c)) convitesDb.add(c);
            return c;
        });
        when(convites.findById(anyLong())).thenAnswer(inv -> convitesDb.stream()
                .filter(c -> c.getId().equals(inv.<Long>getArgument(0))).findFirst());
        when(convites.findByCodigoHash(anyString())).thenAnswer(inv -> convitesDb.stream()
                .filter(c -> c.getCodigoHash().equals(inv.getArgument(0))).findFirst());
        when(convites.findByEspacoIdOrderByCriadoEmDesc(anyLong())).thenAnswer(inv ->
                convitesDb.stream().filter(c -> c.getEspacoId().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(ConviteEspaco::getCriadoEm).reversed()).toList());
        when(convites.findByEmailConvidadoIgnoreCaseAndStatusOrderByCriadoEmDesc(anyString(), any()))
                .thenAnswer(inv -> convitesDb.stream()
                        .filter(c -> inv.<String>getArgument(0).equalsIgnoreCase(c.getEmailConvidado())
                                && c.getStatus() == inv.getArgument(1))
                        .toList());
        when(convites.findByIdAndEspacoId(anyLong(), anyLong())).thenAnswer(inv ->
                convitesDb.stream()
                        .filter(c -> c.getId().equals(inv.getArgument(0))
                                && c.getEspacoId().equals(inv.getArgument(1)))
                        .findFirst());
        org.mockito.Mockito.doAnswer(inv -> {
            convitesDb.removeIf(c -> c.getEspacoId().equals(inv.<Long>getArgument(0)));
            return null;
        }).when(convites).deleteByEspacoId(anyLong());

        entradas = mock(EntradaRepository.class);
        saidas = mock(SaidaRepository.class);
        metas = mock(MetaFinanceiraRepository.class);
        assinaturas = mock(AssinaturaService.class);
        when(assinaturas.temAcessoPro(anyString(), any())).thenReturn(true);
        service = new EspacoService(espacos, membros, convites, entradas, saidas, metas, assinaturas, relogio);
    }

    private EspacoResponse criarEspacoDoDono() {
        return service.criar("dono", "dono@exemplo.com", "Dono", "Casal");
    }

    private EspacoResponse espacoComParceira() {
        EspacoResponse espaco = criarEspacoDoDono();
        ConviteEspacoResponse convite = service.criarConvite("dono", espaco.id(), null);
        service.aceitar("parceira", "parceira@exemplo.com", "Parceira", convite.codigo());
        return espaco;
    }

    private static void assertStatus(HttpStatus esperado, Runnable acao) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, acao::run);
        assertEquals(esperado, e.getStatusCode());
    }

    @Test
    void criarEspacoTornaCriadorDonoEMembro() {
        EspacoResponse espaco = criarEspacoDoDono();
        assertEquals("DONO", espaco.papel());
        assertTrue(espaco.dono());
        assertEquals(1, espaco.totalMembros());
        assertEquals(List.of(espaco.id()),
                service.listar("dono").stream().map(EspacoResponse::id).toList());
        assertTrue(service.listar("estranho").isEmpty());
    }

    @Test
    void convitePorCodigoAceitaUmaUnicaVezEOGuardaSoOHash() {
        EspacoResponse espaco = criarEspacoDoDono();
        ConviteEspacoResponse convite = service.criarConvite("dono", espaco.id(), null);
        assertTrue(convite.codigo().matches("[A-Z2-9]{4}-[A-Z2-9]{4}"), convite.codigo());
        assertEquals("PENDENTE", convite.status());
        // Only the hash is persisted, never the plaintext code.
        assertNotEquals(convite.codigo(), convitesDb.get(0).getCodigoHash());
        assertEquals(64, convitesDb.get(0).getCodigoHash().length());
        // Listing never reveals the code again.
        assertNull(service.listarConvites("dono", espaco.id()).get(0).codigo());

        // Lowercase / no hyphen is accepted (people retype codes).
        EspacoResponse aceito = service.aceitar("parceira", "p@exemplo.com", "P",
                convite.codigo().replace("-", "").toLowerCase());
        assertEquals("MEMBRO", aceito.papel());
        assertEquals(2, aceito.totalMembros());
        assertEquals(StatusConvite.ACEITO, convitesDb.get(0).getStatus());

        assertStatus(HttpStatus.CONFLICT,
                () -> service.aceitar("terceiro", "t@exemplo.com", "T", convite.codigo()));
        assertEquals(2, service.membros("dono", espaco.id()).size());
    }

    @Test
    void convitePorEmailSoAceitaAqueleEmail() {
        EspacoResponse espaco = criarEspacoDoDono();
        ConviteEspacoResponse convite =
                service.criarConvite("dono", espaco.id(), "Parceira@Exemplo.com");
        assertEquals("parceira@exemplo.com", convite.emailConvidado());

        assertEquals(1, service.convitesPendentesPara("parceira@exemplo.com").size());
        assertNull(service.convitesPendentesPara("parceira@exemplo.com").get(0).codigo());
        assertTrue(service.convitesPendentesPara("outra@exemplo.com").isEmpty());
        assertTrue(service.convitesPendentesPara(null).isEmpty());

        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.aceitar("outra", "outra@exemplo.com", "O", convite.codigo()));
        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.aceitar("sem-email", null, "S", convite.codigo()));
        EspacoResponse aceito = service.aceitar(
                "parceira", "PARCEIRA@exemplo.com", "P", convite.codigo());
        assertEquals("MEMBRO", aceito.papel());
    }

    @Test
    void aceitarPorConviteIdSoParaConviteDoMeuEmail() {
        EspacoResponse espaco = criarEspacoDoDono();
        ConviteEspacoResponse porEmail =
                service.criarConvite("dono", espaco.id(), "parceira@exemplo.com");
        ConviteEspacoResponse soCodigo = service.criarConvite("dono", espaco.id(), null);

        // Code-only invites and other people's invites are invisible by id.
        assertStatus(HttpStatus.NOT_FOUND, () -> service.aceitar(
                "parceira", "parceira@exemplo.com", "P", null, soCodigo.id()));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.aceitar(
                "outra", "outra@exemplo.com", "O", null, porEmail.id()));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.aceitar(
                "parceira", "parceira@exemplo.com", "P", porEmail.codigo(), porEmail.id()));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.aceitar(
                "parceira", "parceira@exemplo.com", "P", null, null));

        EspacoResponse aceito = service.aceitar(
                "parceira", "parceira@exemplo.com", "P", null, porEmail.id());
        assertEquals("MEMBRO", aceito.papel());
    }

    @Test
    void conviteExpiradoRevogadoOuInexistenteNaoEntra() {
        EspacoResponse espaco = criarEspacoDoDono();
        ConviteEspacoResponse expirado = service.criarConvite("dono", espaco.id(), null);
        relogio.avancar(Duration.ofDays(8));
        assertStatus(HttpStatus.GONE,
                () -> service.aceitar("parceira", "p@exemplo.com", "P", expirado.codigo()));
        assertEquals("EXPIRADO", service.listarConvites("dono", espaco.id()).get(0).status());

        ConviteEspacoResponse revogado = service.criarConvite("dono", espaco.id(), null);
        service.revogarConvite("dono", espaco.id(), revogado.id());
        assertStatus(HttpStatus.CONFLICT,
                () -> service.aceitar("parceira", "p@exemplo.com", "P", revogado.codigo()));
        assertStatus(HttpStatus.NOT_FOUND,
                () -> service.aceitar("parceira", "p@exemplo.com", "P", "ZZZZ-ZZZZ"));
    }

    @Test
    void naoMembroNaoVeEspacoNemConvites() {
        EspacoResponse espaco = espacoComParceira();
        assertStatus(HttpStatus.NOT_FOUND, () -> service.detalhe("estranho", espaco.id()));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.membros("estranho", espaco.id()));
        assertStatus(HttpStatus.NOT_FOUND,
                () -> service.criarConvite("estranho", espaco.id(), null));
        assertStatus(HttpStatus.NOT_FOUND,
                () -> service.removerMembro("estranho", espaco.id(), "parceira"));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.sair("estranho", espaco.id()));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.excluir("estranho", espaco.id()));
        // Nonexistent space looks exactly the same.
        assertStatus(HttpStatus.NOT_FOUND, () -> service.detalhe("dono", 999999L));
    }

    @Test
    void membroNaoDonoNaoConvidaRemoveRenomeiaNemExclui() {
        EspacoResponse espaco = espacoComParceira();
        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.criarConvite("parceira", espaco.id(), null));
        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.listarConvites("parceira", espaco.id()));
        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.removerMembro("parceira", espaco.id(), "dono"));
        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.renomear("parceira", espaco.id(), "Novo nome"));
        assertStatus(HttpStatus.FORBIDDEN, () -> service.excluir("parceira", espaco.id()));
        // But she can see the space and its members.
        assertEquals("MEMBRO", service.detalhe("parceira", espaco.id()).papel());
        assertEquals(2, service.membros("parceira", espaco.id()).size());
    }

    @Test
    void donoRemoveMembroQuePerdeAcesso() {
        EspacoResponse espaco = espacoComParceira();
        assertStatus(HttpStatus.BAD_REQUEST,
                () -> service.removerMembro("dono", espaco.id(), "dono"));
        assertStatus(HttpStatus.NOT_FOUND,
                () -> service.removerMembro("dono", espaco.id(), "estranho"));
        service.removerMembro("dono", espaco.id(), "parceira");
        assertStatus(HttpStatus.NOT_FOUND, () -> service.detalhe("parceira", espaco.id()));
        assertFalse(service.podeAcessar("parceira", "dono", espaco.id()));
    }

    @Test
    void membroSaiEDonoSaiTransferindoPosse() {
        EspacoResponse espaco = espacoComParceira();
        service.sair("dono", espaco.id());
        EspacoResponse daParceira = service.detalhe("parceira", espaco.id());
        assertEquals("DONO", daParceira.papel());
        assertEquals("parceira", daParceira.donoUserId());
        assertStatus(HttpStatus.NOT_FOUND, () -> service.detalhe("dono", espaco.id()));

        service.sair("parceira", espaco.id());
        assertTrue(espacosDb.isEmpty());
        // Records revert to personal instead of being deleted.
        verify(entradas).limparEspacoId(espaco.id());
        verify(saidas).limparEspacoId(espaco.id());
        verify(metas).limparEspacoId(espaco.id());
    }

    @Test
    void excluirEspacoLimpaRegistrosConvitesEMembros() {
        EspacoResponse espaco = espacoComParceira();
        service.excluir("dono", espaco.id());
        assertTrue(espacosDb.isEmpty());
        assertTrue(membrosDb.isEmpty());
        assertTrue(convitesDb.isEmpty());
        verify(entradas).limparEspacoId(espaco.id());
        verify(saidas).limparEspacoId(espaco.id());
        verify(metas).limparEspacoId(espaco.id());
    }

    @Test
    void jaMembroNaoAceitaOutroConviteNemRecebeConvitePorEmail() {
        EspacoResponse espaco = espacoComParceira();
        ConviteEspacoResponse outro = service.criarConvite("dono", espaco.id(), null);
        assertStatus(HttpStatus.CONFLICT,
                () -> service.aceitar("parceira", "parceira@exemplo.com", "P", outro.codigo()));
        assertStatus(HttpStatus.CONFLICT,
                () -> service.criarConvite("dono", espaco.id(), "parceira@exemplo.com"));
    }

    @Test
    void podeAcessarRespeitaPessoalECompartilhado() {
        EspacoResponse espaco = espacoComParceira();
        assertTrue(service.podeAcessar("dono", "dono", null));
        assertFalse(service.podeAcessar("parceira", "dono", null));
        assertTrue(service.podeAcessar("parceira", "dono", espaco.id()));
        assertTrue(service.podeAcessar("dono", "parceira", espaco.id()));
        assertFalse(service.podeAcessar("estranho", "dono", espaco.id()));
    }

    @Test
    void resolverConsultaEscopos() {
        EspacoResponse espaco = espacoComParceira();

        EspacoService.Consulta tudo = service.resolverConsulta("parceira", null, null);
        assertEquals(EscopoVisao.TUDO, tudo.escopo());
        assertTrue(tudo.incluiPessoal());
        assertEquals(List.of(espaco.id()), tudo.espacoIds());

        EspacoService.Consulta pessoal = service.resolverConsulta("parceira", "pessoal", null);
        assertTrue(pessoal.incluiPessoal());
        assertEquals(EscopoVisao.NENHUM, pessoal.espacoIds());

        EspacoService.Consulta compartilhado =
                service.resolverConsulta("parceira", "compartilhado", null);
        assertFalse(compartilhado.incluiPessoal());
        assertEquals(List.of(espaco.id()), compartilhado.espacoIds());

        EspacoService.Consulta filtrado = service.resolverConsulta("parceira", null, espaco.id());
        assertEquals(EscopoVisao.COMPARTILHADO, filtrado.escopo());
        assertFalse(filtrado.incluiPessoal());
        assertEquals(List.of(espaco.id()), filtrado.espacoIds());

        // User without any space: tudo == old personal behaviour.
        EspacoService.Consulta semEspaco = service.resolverConsulta("estranho", null, null);
        assertTrue(semEspaco.incluiPessoal());
        assertEquals(EscopoVisao.NENHUM, semEspaco.espacoIds());

        assertStatus(HttpStatus.NOT_FOUND,
                () -> service.resolverConsulta("estranho", null, espaco.id()));
        assertStatus(HttpStatus.BAD_REQUEST,
                () -> service.resolverConsulta("dono", "banana", null));
        assertStatus(HttpStatus.BAD_REQUEST,
                () -> service.resolverConsulta("dono", "pessoal", espaco.id()));
    }

    @Test
    void gratisNaoVeCompartilhadoETudoEstreitaParaPessoal() {
        EspacoResponse espaco = espacoComParceira();
        when(assinaturas.temAcessoPro(anyString(), any())).thenReturn(false);
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Pro"))
                .when(assinaturas).exigirPro(anyString(), any(), anyString());
        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.resolverConsulta("parceira", "compartilhado", null));
        assertStatus(HttpStatus.FORBIDDEN,
                () -> service.resolverConsulta("parceira", null, espaco.id()));
        EspacoService.Consulta tudo = service.resolverConsulta("parceira", null, null);
        assertEquals(EscopoVisao.PESSOAL, tudo.escopo());
        assertTrue(tudo.incluiPessoal());
        assertEquals(EscopoVisao.NENHUM, tudo.espacoIds());
    }

    @Test
    void validarEspacoOpcionalRejeitaEspacoAlheio() {
        EspacoResponse espaco = espacoComParceira();
        service.validarEspacoOpcional("parceira", null);
        service.validarEspacoOpcional("parceira", espaco.id());
        assertStatus(HttpStatus.NOT_FOUND,
                () -> service.validarEspacoOpcional("estranho", espaco.id()));
        assertEquals(PapelEspaco.DONO, membrosDb.get(0).getPapel());
        assertEquals(Optional.of(espaco.id()), Optional.ofNullable(espacosDb.get(0).getId()));
    }
}
