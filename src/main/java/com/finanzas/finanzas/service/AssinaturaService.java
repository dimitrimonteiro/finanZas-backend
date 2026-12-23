package com.finanzas.finanzas.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.finanzas.finanzas.dto.AssinaturaResponse;
import com.finanzas.finanzas.model.Assinatura;
import com.finanzas.finanzas.model.PeriodoAssinatura;
import com.finanzas.finanzas.model.Plano;
import com.finanzas.finanzas.model.StatusAssinatura;
import com.finanzas.finanzas.repository.AssinaturaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pro plan (R$ 9,90/mês ou R$ 79,90/ano) via Mercado Pago.
 *
 * <p>Enforcement is ON by default ({@code BILLING_ENFORCEMENT=true}):
 * free users are blocked from Pro features (403) and the frontend sends
 * them to /assinatura. {@code PRO_ALLOWLIST}
 * (comma-separated e-mails and/or Firebase UIDs) still always has Pro,
 * so the owner is never locked out of their own product.
 *
 * <p>Checkout creates a pending Mercado Pago preapproval:
 * without {@code MERCADOPAGO_ACCESS_TOKEN} it returns "indisponível".
 * With MP_ACCESS_TOKEN it POSTs /preapproval (status=pending,
 * external_reference=userId, payer_email, back_url, auto_recurring
 * frequency=1|12 months, BRL 9.90|79.90) and returns init_point. Nothing here
 * grants Pro on the client's word: only a signature-validated webhook
 * activates a subscription.
 */
@Service
public class AssinaturaService {

    private static final Logger log = LoggerFactory.getLogger(AssinaturaService.class);
    static final String PROVEDOR = "MERCADO_PAGO";
    static final String PROVEDOR_VITALICIO = "VITALICIO_PRE_LANCAMENTO";
    /** Lançamento: 01/01/2027 00:00 America/Sao_Paulo (UTC-3). Quem já tinha
     *  acesso antes disso ganha Pro vitalício gratuito, para sempre. */
    static final Instant CORTE_VITALICIO = Instant.parse("2027-01-01T03:00:00Z");

    private final AssinaturaRepository repository;
    private final Clock clock;
    private final boolean enforcement;
    private final Set<String> allowlist;
    private final String mercadoPagoAccessToken;
    private final String mercadoPagoWebhookSecret;
    private final MercadoPagoClient mercadoPagoClient;

    public AssinaturaService(
            AssinaturaRepository repository,
            Clock clock,
            MercadoPagoClient mercadoPagoClient,
            @Value("${app.billing.enforcement:false}") boolean enforcement,
            @Value("${app.billing.pro-allowlist:}") String proAllowlist,
            @Value("${app.mercadopago.access-token:}") String mercadoPagoAccessToken,
            @Value("${app.mercadopago.webhook-secret:}") String mercadoPagoWebhookSecret) {
        this.repository = repository;
        this.clock = clock;
        this.enforcement = enforcement;
        this.allowlist = Arrays.stream(proAllowlist.split(","))
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .collect(Collectors.toUnmodifiableSet());
        this.mercadoPagoAccessToken = mercadoPagoAccessToken;
        this.mercadoPagoWebhookSecret = mercadoPagoWebhookSecret;
        this.mercadoPagoClient = mercadoPagoClient;
    }

    @Transactional
    public AssinaturaResponse obter(String userId, String email) {
        return resposta(userId, email, garantirVitalicio(userId, email));
    }

    /**
     * Concede (uma única vez, persistido) o Pro vitalício a quem já tinha
     * acesso antes do lançamento: acessou antes do corte ou tem registro
     * próprio anterior a ele. Contas novas pós-lançamento não recebem.
     */
    @Transactional
    public Assinatura garantirVitalicio(String userId, String email) {
        Assinatura assinatura = repository.findByUserId(userId).orElse(null);
        if (assinatura != null && assinatura.isVitalicio()) return assinatura;
        Instant agora = clock.instant();
        boolean elegivel = agora.isBefore(CORTE_VITALICIO)
                || repository.temRegistroAnteriorAoLancamento(
                        userId, LocalDateTime.ofInstant(CORTE_VITALICIO, ZoneOffset.UTC),
                        CORTE_VITALICIO);
        if (!elegivel) return assinatura;
        if (assinatura == null) {
            assinatura = new Assinatura();
            assinatura.setUserId(userId);
            assinatura.setCriadoEm(agora);
        }
        // Se já pagava no pré-lançamento, para a cobrança recorrente:
        // vitalício é gratuito para sempre.
        cancelarNoProvedorSeAtiva(assinatura);
        if (assinatura.getEmail() == null) assinatura.setEmail(email);
        assinatura.setPlano(Plano.PRO);
        assinatura.setPeriodo(null);
        assinatura.setStatus(StatusAssinatura.ATIVA);
        assinatura.setVitalicio(true);
        assinatura.setProvedor(PROVEDOR_VITALICIO);
        assinatura.setProvedorAssinaturaId(null);
        if (assinatura.getInicio() == null) assinatura.setInicio(agora);
        assinatura.setFimPeriodoAtual(null);
        assinatura.setCanceladaEm(null);
        assinatura.setAtualizadoEm(agora);
        return repository.save(assinatura);
    }

    private void cancelarNoProvedorSeAtiva(Assinatura assinatura) {
        boolean ativa = assinatura.getStatus() == StatusAssinatura.ATIVA
                || assinatura.getStatus() == StatusAssinatura.PENDENTE;
        if (ativa && assinatura.getProvedorAssinaturaId() != null
                && !assinatura.getProvedorAssinaturaId().isBlank()
                && mercadoPagoAccessToken != null && !mercadoPagoAccessToken.isBlank()) {
            try {
                mercadoPagoClient.cancelarPreapproval(assinatura.getProvedorAssinaturaId());
            } catch (RuntimeException e) {
                log.warn("Falha ao cancelar preapproval ao conceder vitalício userId={}",
                        assinatura.getUserId(), e);
            }
        }
    }

    /**
     * Gating helper for Pro-only features. Call sites decide what to gate;
     * nothing existing is gated yet, and with enforcement off (launch
     * default) or an allowlisted user this always passes.
     */
    @Transactional
    public boolean temAcessoPro(String userId, String email) {
        Assinatura assinatura = garantirVitalicio(userId, email);
        if (assinatura != null && assinatura.isVitalicio()) return true;
        if (!enforcement) return true;
        if (naAllowlist(userId, email)) return true;
        return assinatura != null && vigente(assinatura);
    }

    public void exigirPro(String userId, String email) {
        exigirPro(userId, email, null);
    }

    /** 403 naming the gated feature, so the UI can explain the redirect. */
    public void exigirPro(String userId, String email, String recurso) {
        if (!temAcessoPro(userId, email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    (recurso == null || recurso.isBlank()
                            ? "Recurso do plano Pro."
                            : recurso + " é um recurso do plano Pro.")
                            + " Assine para continuar.");
        }
    }

    private boolean naAllowlist(String userId, String email) {
        return (userId != null && allowlist.contains(userId.toLowerCase(Locale.ROOT)))
                || (email != null && allowlist.contains(email.trim().toLowerCase(Locale.ROOT)));
    }

    /** Active, or cancelled but still inside the paid period. */
    private boolean vigente(Assinatura a) {
        if (a.isVitalicio()) return a.getPlano() == Plano.PRO;
        if (a.getPlano() != Plano.PRO) return false;
        Instant agora = clock.instant();
        boolean dentroDoPeriodo =
                a.getFimPeriodoAtual() == null || a.getFimPeriodoAtual().isAfter(agora);
        return dentroDoPeriodo
                && (a.getStatus() == StatusAssinatura.ATIVA
                        || a.getStatus() == StatusAssinatura.CANCELADA);
    }

    /**
     * Starts checkout. Placeholder: never charges. Returns a body the
     * frontend can render as-is ({@code disponivel}, {@code mensagem},
     * price) plus the HTTP status to use.
     */
    @Transactional
    public CheckoutResultado checkout(String userId, String email, PeriodoAssinatura periodo) {
        Assinatura existente = garantirVitalicio(userId, email);
        if (existente != null && existente.isVitalicio()) {
            return new CheckoutResultado(HttpStatus.OK, Map.of(
                    "disponivel", false,
                    "vitalicio", true,
                    "checkoutUrl", "",
                    "mensagem", "Você já é Pro vitalício: gratuito para sempre, sem cobrança."));
        }
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("provedor", PROVEDOR);
        corpo.put("periodo", periodo.name());
        corpo.put("valor", periodo.valor());
        corpo.put("moeda", "BRL");
        corpo.put("checkoutUrl", null);

        if (mercadoPagoAccessToken == null || mercadoPagoAccessToken.isBlank()) {
            corpo.put("disponivel", false);
            corpo.put("mensagem",
                    "Assinatura Pro ainda indisponível: pagamento não configurado. "
                            + "No lançamento, o Pro está liberado para todos.");
            return new CheckoutResultado(HttpStatus.SERVICE_UNAVAILABLE, corpo);
        }
        if (email == null || email.isBlank()) {
            corpo.put("disponivel", false);
            corpo.put("mensagem", "É preciso um e-mail na conta para assinar.");
            return new CheckoutResultado(HttpStatus.BAD_REQUEST, corpo);
        }
        JsonNode preapproval = mercadoPagoClient.criarPreapproval(userId, email, periodo);
        String preapprovalId = primeiroTexto(preapproval, "id");
        String initPoint = primeiroTexto(preapproval, "init_point");
        if (preapprovalId == null || initPoint == null || initPoint.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Mercado Pago não retornou o link de assinatura.");
        }
        Instant agora = clock.instant();
        Assinatura assinatura = repository.findByUserId(userId).orElseGet(Assinatura::new);
        if (assinatura.getCriadoEm() == null) assinatura.setCriadoEm(agora);
        assinatura.setUserId(userId);
        assinatura.setEmail(email);
        assinatura.setPlano(Plano.PRO);
        assinatura.setPeriodo(periodo);
        assinatura.setStatus(StatusAssinatura.PENDENTE);
        assinatura.setProvedor(PROVEDOR);
        assinatura.setProvedorAssinaturaId(preapprovalId);
        assinatura.setCanceladaEm(null);
        assinatura.setAtualizadoEm(agora);
        repository.save(assinatura);
        corpo.put("disponivel", true);
        corpo.put("checkoutUrl", initPoint);
        corpo.put("init_point", initPoint);
        corpo.put("preapprovalId", preapprovalId);
        corpo.put("mensagem", "Redirecionando para o Mercado Pago para autorizar a assinatura.");
        return new CheckoutResultado(HttpStatus.OK, corpo);
    }

    public record CheckoutResultado(HttpStatus status, Map<String, Object> corpo) {}

    /**
     * Cancels locally and keeps access until the end of the paid period.
     * Idempotent: cancelling with no subscription just returns the
     * current (free) state. Cancelling the preapproval at Mercado Pago
     * (PUT /preapproval/{id} {"status":"cancelled"}) joins the checkout
     * integration step; until then no real charge exists to stop.
     */
    @Transactional
    public AssinaturaResponse cancelar(String userId, String email) {
        Assinatura assinatura = garantirVitalicio(userId, email);
        if (assinatura != null && assinatura.isVitalicio()) {
            // Vitalício não cancela nem cobra: é para sempre.
            return resposta(userId, email, assinatura);
        }
        if (assinatura != null
                && (assinatura.getStatus() == StatusAssinatura.ATIVA
                        || assinatura.getStatus() == StatusAssinatura.PENDENTE)) {
            if (mercadoPagoAccessToken != null && !mercadoPagoAccessToken.isBlank()
                    && assinatura.getProvedorAssinaturaId() != null
                    && !assinatura.getProvedorAssinaturaId().isBlank()) {
                mercadoPagoClient.cancelarPreapproval(assinatura.getProvedorAssinaturaId());
            }
            Instant agora = clock.instant();
            assinatura.setStatus(StatusAssinatura.CANCELADA);
            assinatura.setCanceladaEm(agora);
            assinatura.setAtualizadoEm(agora);
            repository.save(assinatura);
        }
        return resposta(userId, email, assinatura);
    }

    /**
     * Account deletion: cancels the preapproval at Mercado Pago first.
     * Throws if the provider call fails, so data is never erased while
     * a charge could still recur.
     */
    public void cancelarParaExclusao(String userId) {
        Assinatura assinatura = repository.findByUserId(userId).orElse(null);
        if (assinatura == null) return;
        boolean ativa = assinatura.getStatus() == StatusAssinatura.ATIVA
                || assinatura.getStatus() == StatusAssinatura.PENDENTE;
        if (ativa && assinatura.getProvedorAssinaturaId() != null
                && !assinatura.getProvedorAssinaturaId().isBlank()) {
            if (mercadoPagoAccessToken == null || mercadoPagoAccessToken.isBlank()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Não foi possível cancelar a assinatura agora. Tente de novo em instantes.");
            }
            mercadoPagoClient.cancelarPreapproval(assinatura.getProvedorAssinaturaId());
        }
    }

    /**
     * Mercado Pago webhook. Without a configured secret nothing is
     * processed (an unauthenticated caller must never grant Pro); with a
     * secret, the HMAC signature must validate. The real notification
     * only carries the preapproval id, so a status present in the payload
     * is applied, and without one the event is acknowledged for the
     * future "fetch preapproval from Mercado Pago" step instead of
     * guessing a status.
     */
    @Transactional
    public Map<String, Object> webhook(String xSignature, String xRequestId, JsonNode payload) {
        if (mercadoPagoWebhookSecret == null || mercadoPagoWebhookSecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Webhook de pagamento não configurado.");
        }
        String dataId = texto(payload, "data", "id");
        if (!MercadoPagoWebhookValidator.assinaturaValida(
                mercadoPagoWebhookSecret, xSignature, xRequestId, dataId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Assinatura inválida.");
        }

        String statusProvedor = primeiroTexto(payload, "status");
        if (statusProvedor == null) statusProvedor = texto(payload, "data", "status");
        String externalReference = primeiroTexto(payload, "external_reference");
        if (externalReference == null) externalReference = texto(payload, "data", "external_reference");
        JsonNode remoto = null;
        if ((statusProvedor == null || externalReference == null)
                && dataId != null && !dataId.isBlank()
                && mercadoPagoAccessToken != null && !mercadoPagoAccessToken.isBlank()) {
            remoto = mercadoPagoClient.buscarPreapproval(dataId);
            if (statusProvedor == null) statusProvedor = primeiroTexto(remoto, "status");
            if (externalReference == null) {
                externalReference = primeiroTexto(remoto, "external_reference");
            }
        }

        Assinatura assinatura = repository.findByProvedorAssinaturaId(dataId).orElse(null);
        if (assinatura == null && externalReference != null && !externalReference.isBlank()) {
            assinatura = repository.findByUserId(externalReference).orElseGet(Assinatura::new);
            assinatura.setUserId(externalReference);
        }
        if (assinatura != null && assinatura.isVitalicio()) {
            // Webhook de cobrança antiga nunca rebaixa um vitalício.
            return Map.of("recebido", true, "processado", false, "vitalicio", true);
        }
        if (assinatura == null || statusProvedor == null) {
            log.info("Webhook Mercado Pago recebido sem assinatura/status aplicável (data.id={})", dataId);
            return Map.of("recebido", true, "processado", false);
        }

        Instant agora = clock.instant();
        if (assinatura.getCriadoEm() == null) assinatura.setCriadoEm(agora);
        assinatura.setProvedor(PROVEDOR);
        assinatura.setProvedorAssinaturaId(dataId);
        if (remoto != null) {
            int frequencia = remoto.path("auto_recurring").path("frequency").asInt(0);
            if (frequencia == 12) assinatura.setPeriodo(PeriodoAssinatura.ANUAL);
            else if (frequencia == 1) assinatura.setPeriodo(PeriodoAssinatura.MENSAL);
            String payerEmail = primeiroTexto(remoto, "payer_email");
            if (payerEmail != null) assinatura.setEmail(payerEmail);
        }
        assinatura.setPlano(Plano.PRO);
        assinatura.setAtualizadoEm(agora);
        switch (statusProvedor.toLowerCase(Locale.ROOT)) {
            case "authorized", "active" -> {
                assinatura.setStatus(StatusAssinatura.ATIVA);
                if (assinatura.getInicio() == null) assinatura.setInicio(agora);
                int meses = assinatura.getPeriodo() != null ? assinatura.getPeriodo().meses() : 1;
                assinatura.setFimPeriodoAtual(
                        agora.atZone(ZoneOffset.UTC).plusMonths(meses).toInstant());
                assinatura.setCanceladaEm(null);
            }
            case "cancelled", "canceled" -> {
                assinatura.setStatus(StatusAssinatura.CANCELADA);
                assinatura.setCanceladaEm(agora);
            }
            case "paused", "pending" -> assinatura.setStatus(StatusAssinatura.PENDENTE);
            default -> {
                log.info("Webhook Mercado Pago com status desconhecido: {}", statusProvedor);
                return Map.of("recebido", true, "processado", false);
            }
        }
        repository.save(assinatura);
        return Map.of("recebido", true, "processado", true);
    }

    private AssinaturaResponse resposta(String userId, String email, Assinatura a) {
        boolean vitalicio = a != null && a.isVitalicio();
        boolean liberado = vitalicio || !enforcement || naAllowlist(userId, email)
                || (a != null && vigente(a));
        return new AssinaturaResponse(
                a != null ? a.getPlano() : Plano.GRATIS,
                liberado ? Plano.PRO : Plano.GRATIS,
                a != null ? a.getStatus() : null,
                vitalicio ? null : (a != null ? a.getPeriodo() : null),
                liberado,
                vitalicio,
                enforcement,
                mercadoPagoAccessToken != null && !mercadoPagoAccessToken.isBlank(),
                "BRL",
                PeriodoAssinatura.MENSAL.valor(),
                PeriodoAssinatura.ANUAL.valor(),
                a != null ? a.getInicio() : null,
                vitalicio ? null : (a != null ? a.getFimPeriodoAtual() : null),
                vitalicio ? null : (a != null ? a.getCanceladaEm() : null));
    }

    private static String texto(JsonNode payload, String pai, String campo) {
        if (payload == null) return null;
        JsonNode no = payload.path(pai).path(campo);
        return no.isMissingNode() || no.isNull() ? null : no.asText();
    }

    private static String primeiroTexto(JsonNode payload, String campo) {
        if (payload == null) return null;
        JsonNode no = payload.path(campo);
        return no.isMissingNode() || no.isNull() ? null : no.asText();
    }
}
