package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.ConviteEspacoResponse;
import com.finanzas.finanzas.dto.EspacoResponse;
import com.finanzas.finanzas.dto.MembroEspacoResponse;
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
import com.finanzas.finanzas.security.UsuarioAtual;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Shared spaces (couple/family finances): creation, single-use invite codes
 * (optionally bound to an e-mail), membership and roles.
 *
 * <p>Isolation rules enforced here and by the record controllers:
 * a space the caller does not belong to is indistinguishable from a
 * nonexistent one (404, never 403), only the {@code DONO} invites, removes
 * members, renames or deletes the space, and shared records stay in the
 * space when a member leaves or is removed (they lose access; the records
 * do not follow them). If the owner leaves with members remaining,
 * ownership passes to the oldest member; if the owner is alone (or deletes
 * the space), its records revert to personal records of whoever created
 * them instead of being deleted.
 */
@Service
public class EspacoService {

    static final Duration VALIDADE_CONVITE = Duration.ofDays(7);
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int TAMANHO_CODIGO = 8;

    private final EspacoCompartilhadoRepository espacos;
    private final MembroEspacoRepository membros;
    private final ConviteEspacoRepository convites;
    private final EntradaRepository entradas;
    private final SaidaRepository saidas;
    private final MetaFinanceiraRepository metas;
    private final AssinaturaService assinaturas;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public EspacoService(EspacoCompartilhadoRepository espacos,
                         MembroEspacoRepository membros,
                         ConviteEspacoRepository convites,
                         EntradaRepository entradas,
                         SaidaRepository saidas,
                         MetaFinanceiraRepository metas,
                         AssinaturaService assinaturas,
                         Clock clock) {
        this.espacos = espacos;
        this.membros = membros;
        this.convites = convites;
        this.entradas = entradas;
        this.saidas = saidas;
        this.metas = metas;
        this.assinaturas = assinaturas;
        this.clock = clock;
    }

    /** Resolved list scope for the record/insights queries. */
    public record Consulta(EscopoVisao escopo, List<Long> espacoIds, boolean incluiPessoal) {}

    // ---------- spaces ----------

    public List<EspacoResponse> listar(String userId) {
        List<MembroEspaco> minhas = membros.findByUserIdOrderByEntrouEmAsc(userId);
        if (minhas.isEmpty()) return List.of();
        List<Long> ids = minhas.stream().map(MembroEspaco::getEspacoId).toList();
        Map<Long, EspacoCompartilhado> porId = espacos.findAllById(ids).stream()
                .collect(Collectors.toMap(EspacoCompartilhado::getId, Function.identity()));
        Map<Long, Long> totais = membros.findByEspacoIdIn(ids).stream()
                .collect(Collectors.groupingBy(MembroEspaco::getEspacoId, Collectors.counting()));
        return minhas.stream()
                .filter(m -> porId.containsKey(m.getEspacoId()))
                .map(m -> resposta(porId.get(m.getEspacoId()), m.getPapel(),
                        totais.getOrDefault(m.getEspacoId(), 1L)))
                .toList();
    }

    @Transactional
    public EspacoResponse criar(String userId, String email, String nomeUsuario, String nomeEspaco) {
        EspacoCompartilhado espaco = new EspacoCompartilhado();
        espaco.setNome(nomeEspaco.trim());
        espaco.setDonoUserId(userId);
        espaco.setCriadoEm(agora());
        espaco = espacos.save(espaco);
        membros.save(novoMembro(espaco.getId(), userId, email, nomeUsuario, PapelEspaco.DONO));
        return resposta(espaco, PapelEspaco.DONO, 1);
    }

    public EspacoResponse detalhe(String userId, Long espacoId) {
        MembroEspaco membro = exigirMembro(userId, espacoId);
        return resposta(buscarEspaco(espacoId), membro.getPapel(), membros.countByEspacoId(espacoId));
    }

    @Transactional
    public EspacoResponse renomear(String userId, Long espacoId, String nome) {
        exigirDono(userId, espacoId);
        EspacoCompartilhado espaco = buscarEspaco(espacoId);
        espaco.setNome(nome.trim());
        espacos.save(espaco);
        return resposta(espaco, PapelEspaco.DONO, membros.countByEspacoId(espacoId));
    }

    @Transactional
    public void excluir(String userId, Long espacoId) {
        exigirDono(userId, espacoId);
        apagarEspaco(espacoId);
    }

    public List<MembroEspacoResponse> membros(String userId, Long espacoId) {
        exigirMembro(userId, espacoId);
        return membros.findByEspacoIdOrderByEntrouEmAsc(espacoId).stream()
                .map(m -> new MembroEspacoResponse(m.getUserId(), m.getEmail(), m.getNome(),
                        m.getPapel().name(), m.getUserId().equals(userId), m.getEntrouEm()))
                .toList();
    }

    @Transactional
    public void removerMembro(String userId, Long espacoId, String alvoUserId) {
        exigirDono(userId, espacoId);
        if (alvoUserId.equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Para sair do espaço, use POST /api/espacos/" + espacoId + "/sair.");
        }
        MembroEspaco alvo = membros.findByEspacoIdAndUserId(espacoId, alvoUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Membro não encontrado."));
        membros.delete(alvo);
    }

    @Transactional
    public void sair(String userId, Long espacoId) {
        MembroEspaco eu = exigirMembro(userId, espacoId);
        List<MembroEspaco> todos = membros.findByEspacoIdOrderByEntrouEmAsc(espacoId);
        if (eu.getPapel() != PapelEspaco.DONO) {
            membros.delete(eu);
            return;
        }
        List<MembroEspaco> outros = todos.stream()
                .filter(m -> !m.getUserId().equals(userId)).toList();
        if (outros.isEmpty()) {
            apagarEspaco(espacoId);
            return;
        }
        // Ownership passes to the oldest remaining member.
        MembroEspaco herdeiro = outros.get(0);
        herdeiro.setPapel(PapelEspaco.DONO);
        membros.save(herdeiro);
        EspacoCompartilhado espaco = buscarEspaco(espacoId);
        espaco.setDonoUserId(herdeiro.getUserId());
        espacos.save(espaco);
        membros.delete(eu);
    }

    // ---------- invites ----------

    @Transactional
    public ConviteEspacoResponse criarConvite(String userId, Long espacoId, String email) {
        exigirDono(userId, espacoId);
        EspacoCompartilhado espaco = buscarEspaco(espacoId);
        String emailNormalizado = normalizarEmail(email);
        if (emailNormalizado != null) {
            boolean jaMembro = membros.findByEspacoIdOrderByEntrouEmAsc(espacoId).stream()
                    .anyMatch(m -> emailNormalizado.equalsIgnoreCase(m.getEmail()));
            if (jaMembro) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Este e-mail já é membro do espaço.");
            }
            // A fresh invite for the same e-mail supersedes the pending one.
            convites.findByEspacoIdOrderByCriadoEmDesc(espacoId).stream()
                    .filter(c -> c.getStatus() == StatusConvite.PENDENTE
                            && emailNormalizado.equalsIgnoreCase(c.getEmailConvidado()))
                    .forEach(c -> {
                        c.setStatus(StatusConvite.REVOGADO);
                        convites.save(c);
                    });
        }
        String codigo = gerarCodigo();
        ConviteEspaco convite = new ConviteEspaco();
        convite.setEspacoId(espacoId);
        convite.setEmailConvidado(emailNormalizado);
        convite.setCodigoHash(hash(normalizarCodigo(codigo)));
        convite.setCriadoPorUserId(userId);
        convite.setStatus(StatusConvite.PENDENTE);
        convite.setCriadoEm(agora());
        convite.setExpiraEm(agora().plus(VALIDADE_CONVITE));
        convite = convites.save(convite);
        return respostaConvite(convite, espaco.getNome(), codigo);
    }

    public List<ConviteEspacoResponse> listarConvites(String userId, Long espacoId) {
        exigirDono(userId, espacoId);
        String nome = buscarEspaco(espacoId).getNome();
        return convites.findByEspacoIdOrderByCriadoEmDesc(espacoId).stream()
                .map(c -> respostaConvite(c, nome, null))
                .toList();
    }

    @Transactional
    public void revogarConvite(String userId, Long espacoId, Long conviteId) {
        exigirDono(userId, espacoId);
        ConviteEspaco convite = convites.findByIdAndEspacoId(conviteId, espacoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Convite não encontrado."));
        if (convite.getStatus() == StatusConvite.ACEITO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Convite já foi aceito.");
        }
        convite.setStatus(StatusConvite.REVOGADO);
        convites.save(convite);
    }

    /** Pending, unexpired invites addressed to the caller's e-mail (no codes). */
    public List<ConviteEspacoResponse> convitesPendentesPara(String email) {
        String normalizado = normalizarEmail(email);
        if (normalizado == null) return List.of();
        return convites
                .findByEmailConvidadoIgnoreCaseAndStatusOrderByCriadoEmDesc(normalizado, StatusConvite.PENDENTE)
                .stream()
                .filter(c -> c.getExpiraEm().isAfter(agora()))
                .map(c -> respostaConvite(c,
                        espacos.findById(c.getEspacoId()).map(EspacoCompartilhado::getNome).orElse(null),
                        null))
                .toList();
    }

    @Transactional
    public EspacoResponse aceitar(String userId, String email, String nomeUsuario, String codigo) {
        return aceitar(userId, email, nomeUsuario, codigo, null);
    }

    @Transactional
    public EspacoResponse aceitar(String userId, String email, String nomeUsuario,
                                  String codigo, Long conviteId) {
        if ((codigo == null || codigo.isBlank()) == (conviteId == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Informe o código do convite ou o conviteId, não os dois.");
        }
        ConviteEspaco convite;
        if (conviteId != null) {
            // Accepting by id is only for invites addressed to my e-mail;
            // anything else looks like a nonexistent invite.
            convite = convites.findById(conviteId)
                    .filter(c -> c.getEmailConvidado() != null
                            && c.getEmailConvidado().equalsIgnoreCase(normalizarEmail(email)))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Convite não encontrado."));
        } else {
            convite = convites.findByCodigoHash(hash(normalizarCodigo(codigo)))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Convite não encontrado. Confira o código."));
        }
        if (convite.getStatus() != StatusConvite.PENDENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Este convite já foi usado ou revogado.");
        }
        if (!convite.getExpiraEm().isAfter(agora())) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "Este convite expirou. Peça um novo código.");
        }
        if (convite.getEmailConvidado() != null
                && !convite.getEmailConvidado().equalsIgnoreCase(normalizarEmail(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Este convite foi enviado para outro e-mail.");
        }
        if (membros.existsByEspacoIdAndUserId(convite.getEspacoId(), userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Você já é membro deste espaço.");
        }
        EspacoCompartilhado espaco = buscarEspaco(convite.getEspacoId());
        membros.save(novoMembro(espaco.getId(), userId, email, nomeUsuario, PapelEspaco.MEMBRO));
        convite.setStatus(StatusConvite.ACEITO);
        convite.setAceitoPorUserId(userId);
        convite.setAceitoEm(agora());
        convites.save(convite);
        return resposta(espaco, PapelEspaco.MEMBRO, membros.countByEspacoId(espaco.getId()));
    }

    // ---------- access helpers for the record controllers ----------

    public List<Long> idsDosEspacos(String userId) {
        return membros.findByUserIdOrderByEntrouEmAsc(userId).stream()
                .map(MembroEspaco::getEspacoId).toList();
    }

    /** 404 (not 403) for a space the caller does not belong to: no existence leak. */
    public MembroEspaco exigirMembro(String userId, Long espacoId) {
        if (espacoId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Espaço não encontrado.");
        }
        return membros.findByEspacoIdAndUserId(espacoId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Espaço não encontrado."));
    }

    /** Validates an optional {@code espacoId} on create/update of a record. */
    public void validarEspacoOpcional(String userId, Long espacoId) {
        if (espacoId != null) {
            // Writing into a shared space is Pro (casal); personal records stay free.
            assinaturas.exigirPro(userId, UsuarioAtual.email(), "Finanças do casal");
            exigirMembro(userId, espacoId);
        }
    }

    /** Access to one record: own personal record, or member of its space. */
    public boolean podeAcessar(String userId, String donoRegistroUserId, Long espacoIdRegistro) {
        if (espacoIdRegistro == null) return userId.equals(donoRegistroUserId);
        return membros.existsByEspacoIdAndUserId(espacoIdRegistro, userId);
    }

    public Consulta resolverConsulta(String userId, String escopo, Long espacoIdFiltro) {
        EscopoVisao visao = EscopoVisao.parse(escopo);
        // Pro gating (casal): explicitly asking for the shared scope is a
        // 403 for free users; the default "tudo" scope silently narrows to
        // personal so basic lists/insights keep working on the free plan
        // without leaking shared records.
        boolean pediuCompartilhado = espacoIdFiltro != null
                || (escopo != null && escopo.trim().equalsIgnoreCase("compartilhado"));
        if (pediuCompartilhado) {
            assinaturas.exigirPro(userId, UsuarioAtual.email(), "Finanças do casal");
        } else if (visao != EscopoVisao.PESSOAL
                && !assinaturas.temAcessoPro(userId, UsuarioAtual.email())) {
            return new Consulta(EscopoVisao.PESSOAL, EscopoVisao.NENHUM, true);
        }
        if (espacoIdFiltro != null) {
            if (visao == EscopoVisao.PESSOAL && escopo != null && !escopo.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "escopo=pessoal não pode ser combinado com espacoId.");
            }
            exigirMembro(userId, espacoIdFiltro);
            if (escopo == null || escopo.isBlank()) visao = EscopoVisao.COMPARTILHADO;
        }
        List<Long> ids = visao == EscopoVisao.PESSOAL
                ? EscopoVisao.NENHUM
                : visao.idsParaConsulta(idsDosEspacos(userId), espacoIdFiltro);
        return new Consulta(visao, ids, visao.incluiPessoal(espacoIdFiltro));
    }

    // ---------- internals ----------

    private void apagarEspaco(Long espacoId) {
        // Records survive as personal records of their creators.
        entradas.limparEspacoId(espacoId);
        saidas.limparEspacoId(espacoId);
        metas.limparEspacoId(espacoId);
        convites.deleteByEspacoId(espacoId);
        membros.deleteByEspacoId(espacoId);
        espacos.deleteById(espacoId);
    }

    private MembroEspaco exigirDono(String userId, Long espacoId) {
        MembroEspaco membro = exigirMembro(userId, espacoId);
        if (membro.getPapel() != PapelEspaco.DONO) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Apenas o dono do espaço pode fazer isso.");
        }
        return membro;
    }

    private EspacoCompartilhado buscarEspaco(Long espacoId) {
        return espacos.findById(espacoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Espaço não encontrado."));
    }

    private MembroEspaco novoMembro(Long espacoId, String userId, String email, String nome,
                                    PapelEspaco papel) {
        MembroEspaco membro = new MembroEspaco();
        membro.setEspacoId(espacoId);
        membro.setUserId(userId);
        membro.setEmail(normalizarEmail(email));
        membro.setNome(nome != null && !nome.isBlank() ? nome.trim() : null);
        membro.setPapel(papel);
        membro.setEntrouEm(agora());
        return membro;
    }

    private EspacoResponse resposta(EspacoCompartilhado espaco, PapelEspaco papel, long totalMembros) {
        return new EspacoResponse(espaco.getId(), espaco.getNome(), espaco.getDonoUserId(),
                papel.name(), papel == PapelEspaco.DONO, totalMembros, espaco.getCriadoEm());
    }

    private ConviteEspacoResponse respostaConvite(ConviteEspaco convite, String espacoNome, String codigo) {
        String status = convite.getStatus() == StatusConvite.PENDENTE
                && !convite.getExpiraEm().isAfter(agora())
                ? "EXPIRADO" : convite.getStatus().name();
        return new ConviteEspacoResponse(convite.getId(), convite.getEspacoId(), espacoNome,
                convite.getEmailConvidado(), codigo, status, convite.getExpiraEm(), convite.getCriadoEm());
    }

    private LocalDateTime agora() {
        return LocalDateTime.now(clock);
    }

    private String gerarCodigo() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < TAMANHO_CODIGO; i++) {
            if (i == TAMANHO_CODIGO / 2) sb.append('-');
            sb.append(ALFABETO.charAt(random.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    static String normalizarCodigo(String codigo) {
        return codigo == null ? "" : codigo.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    static String hash(String normalizado) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(normalizado.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    private static String normalizarEmail(String email) {
        if (email == null || email.isBlank()) return null;
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
