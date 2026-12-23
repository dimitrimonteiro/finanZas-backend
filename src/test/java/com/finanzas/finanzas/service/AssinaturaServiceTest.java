package com.finanzas.finanzas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finanzas.finanzas.model.Assinatura;
import com.finanzas.finanzas.model.PeriodoAssinatura;
import com.finanzas.finanzas.model.Plano;
import com.finanzas.finanzas.model.StatusAssinatura;
import com.finanzas.finanzas.repository.AssinaturaRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AssinaturaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-22T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(AGORA, ZoneOffset.UTC);

    private final AssinaturaRepository repository = mock(AssinaturaRepository.class);
    private final MercadoPagoClient mercadoPagoClient = mock(MercadoPagoClient.class);

    private AssinaturaService service(boolean enforcement, String allowlist,
                                      String token, String secret) {
        return new AssinaturaService(repository, CLOCK, mercadoPagoClient, enforcement, allowlist, token, secret);
    }

    private Assinatura assinatura(StatusAssinatura status, Instant fimPeriodo) {
        Assinatura a = new Assinatura();
        a.setUserId("user-1");
        a.setPlano(Plano.PRO);
        a.setPeriodo(PeriodoAssinatura.MENSAL);
        a.setStatus(status);
        a.setFimPeriodoAtual(fimPeriodo);
        return a;
    }

    @Test
    void semAssinaturaEhGratisMasProLiberadoNoLancamento() {
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());
        var r = service(false, "", "", "").obter("user-1", "a@b.com");
        assertEquals(Plano.GRATIS, r.plano());
        assertEquals(Plano.PRO, r.planoEfetivo());
        assertTrue(r.proLiberado());
        assertFalse(r.billingEnforcement());
        assertFalse(r.checkoutDisponivel());
        assertEquals(new BigDecimal("9.90"), r.valorMensal());
        assertEquals(new BigDecimal("79.90"), r.valorAnual());
    }

    @Test
    void enforcementLigadoBloqueiaQuemNaoPagaENaoEstaNaAllowlist() {
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());
        var s = service(true, "dono@finanzas.com.br", "", "");
        assertFalse(s.temAcessoPro("user-1", "outro@b.com"));
        assertThrows(ResponseStatusException.class, () -> s.exigirPro("user-1", "outro@b.com"));
        var erro = assertThrows(ResponseStatusException.class,
                () -> s.exigirPro("user-1", "outro@b.com", "Cartões"));
        assertEquals(HttpStatus.FORBIDDEN, erro.getStatusCode());
        assertTrue(erro.getReason().contains("Cartões é um recurso do plano Pro"));
    }

    @Test
    void allowlistPorEmailOuUidNuncaEhBloqueada() {
        var s = service(true, "Dono@Finanzas.com.br, uid-dono ", "", "");
        assertTrue(s.temAcessoPro("qualquer", "dono@finanzas.com.br"));
        assertTrue(s.temAcessoPro("uid-dono", null));
    }

    @Test
    void assinaturaAtivaLiberaECanceladaValeAteFimDoPeriodo() {
        var s = service(true, "", "", "");
        when(repository.findByUserId("user-1"))
                .thenReturn(Optional.of(assinatura(StatusAssinatura.ATIVA, AGORA.plusSeconds(86400))));
        assertTrue(s.temAcessoPro("user-1", null));

        when(repository.findByUserId("user-1"))
                .thenReturn(Optional.of(assinatura(StatusAssinatura.CANCELADA, AGORA.plusSeconds(86400))));
        assertTrue(s.temAcessoPro("user-1", null));

        when(repository.findByUserId("user-1"))
                .thenReturn(Optional.of(assinatura(StatusAssinatura.CANCELADA, AGORA.minusSeconds(1))));
        assertFalse(s.temAcessoPro("user-1", null));

        when(repository.findByUserId("user-1"))
                .thenReturn(Optional.of(assinatura(StatusAssinatura.PENDENTE, AGORA.plusSeconds(86400))));
        assertFalse(s.temAcessoPro("user-1", null));
    }

    @Test
    void checkoutSemTokenRetornaIndisponivelSemCobrar() {
        var r = service(false, "", "", "").checkout("user-1", "a@b.com", PeriodoAssinatura.ANUAL);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, r.status());
        assertEquals(false, r.corpo().get("disponivel"));
        assertEquals(new BigDecimal("79.90"), r.corpo().get("valor"));
        verify(repository, never()).save(any());
    }

    @Test
    void checkoutComTokenCriaPreapprovalPendenteERetornaInitPoint() throws Exception {
        when(mercadoPagoClient.criarPreapproval("user-1", "a@b.com", PeriodoAssinatura.ANUAL))
                .thenReturn(new ObjectMapper().readTree(
                        "{\"id\":\"pre-9\",\"status\":\"pending\","
                                + "\"init_point\":\"https://www.mercadopago.com.br/subscriptions/checkout?preapproval_id=pre-9\"}"));
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());
        var r = service(false, "", "token-configurado", "")
                .checkout("user-1", "a@b.com", PeriodoAssinatura.ANUAL);
        assertEquals(HttpStatus.OK, r.status());
        assertEquals(true, r.corpo().get("disponivel"));
        assertEquals(new BigDecimal("79.90"), r.corpo().get("valor"));
        assertTrue(String.valueOf(r.corpo().get("checkoutUrl")).contains("pre-9"));
        var captor = org.mockito.ArgumentCaptor.forClass(Assinatura.class);
        verify(repository).save(captor.capture());
        assertEquals(StatusAssinatura.PENDENTE, captor.getValue().getStatus());
        assertEquals(PeriodoAssinatura.ANUAL, captor.getValue().getPeriodo());
        assertEquals("pre-9", captor.getValue().getProvedorAssinaturaId());
    }

    @Test
    void webhookSemStatusBuscaPreapprovalNoMercadoPagoEAtiva() throws Exception {
        String secret = "segredo-webhook";
        String assinatura = assinar(secret, "pre-2", "req-2", "1700000000");
        var payload = new ObjectMapper().readTree(
                "{\"type\":\"subscription_preapproval\",\"data\":{\"id\":\"pre-2\"}}");
        when(mercadoPagoClient.buscarPreapproval("pre-2")).thenReturn(new ObjectMapper().readTree(
                "{\"id\":\"pre-2\",\"status\":\"authorized\",\"external_reference\":\"user-1\","
                        + "\"payer_email\":\"a@b.com\",\"auto_recurring\":{\"frequency\":12,\"frequency_type\":\"months\"}}"));
        when(repository.findByProvedorAssinaturaId("pre-2")).thenReturn(Optional.empty());
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());
        var r = service(true, "", "token-configurado", secret).webhook(assinatura, "req-2", payload);
        assertEquals(true, r.get("processado"));
        var captor = org.mockito.ArgumentCaptor.forClass(Assinatura.class);
        verify(repository).save(captor.capture());
        assertEquals(StatusAssinatura.ATIVA, captor.getValue().getStatus());
        assertEquals(PeriodoAssinatura.ANUAL, captor.getValue().getPeriodo());
    }

    @Test
    void cancelarMantemAcessoAteFimDoPeriodoEEhIdempotente() {
        Assinatura a = assinatura(StatusAssinatura.ATIVA, AGORA.plusSeconds(86400));
        when(repository.findByUserId("user-1")).thenReturn(Optional.of(a));
        var s = service(true, "", "", "");
        var r = s.cancelar("user-1", null);
        assertEquals(StatusAssinatura.CANCELADA, r.status());
        assertEquals(AGORA, r.canceladaEm());
        assertTrue(r.proLiberado());
        verify(repository).save(a);

        when(repository.findByUserId("sem-assinatura")).thenReturn(Optional.empty());
        assertEquals(Plano.GRATIS, s.cancelar("sem-assinatura", null).plano());
    }

    @Test
    void webhookSemSecretNaoProcessaNada() throws Exception {
        var payload = new ObjectMapper().readTree(
                "{\"data\":{\"id\":\"pre-1\"},\"status\":\"authorized\",\"external_reference\":\"user-1\"}");
        var ex = assertThrows(ResponseStatusException.class,
                () -> service(false, "", "", "").webhook(null, null, payload));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
        verify(repository, never()).save(any());
    }

    @Test
    void webhookComAssinaturaInvalidaEhRejeitado() throws Exception {
        var payload = new ObjectMapper().readTree(
                "{\"data\":{\"id\":\"pre-1\"},\"status\":\"authorized\",\"external_reference\":\"user-1\"}");
        var ex = assertThrows(ResponseStatusException.class,
                () -> service(false, "", "", "segredo")
                        .webhook("ts=123,v1=deadbeef", "req-1", payload));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
        verify(repository, never()).save(any());
    }

    @Test
    void webhookValidoAutorizadoAtivaAssinatura() throws Exception {
        String secret = "segredo-webhook";
        String assinatura = assinar(secret, "pre-1", "req-1", "1700000000");
        var payload = new ObjectMapper().readTree(
                "{\"data\":{\"id\":\"pre-1\"},\"status\":\"authorized\",\"external_reference\":\"user-1\"}");
        when(repository.findByProvedorAssinaturaId("pre-1")).thenReturn(Optional.empty());
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());

        var r = service(true, "", "", secret).webhook(assinatura, "req-1", payload);

        assertEquals(true, r.get("processado"));
        var captor = org.mockito.ArgumentCaptor.forClass(Assinatura.class);
        verify(repository).save(captor.capture());
        assertEquals(StatusAssinatura.ATIVA, captor.getValue().getStatus());
        assertEquals("user-1", captor.getValue().getUserId());
        assertEquals("pre-1", captor.getValue().getProvedorAssinaturaId());
        assertTrue(captor.getValue().getFimPeriodoAtual().isAfter(AGORA));
    }

    @Test
    void webhookValidoSemStatusSoConfirmaRecebimento() throws Exception {
        String secret = "segredo-webhook";
        String assinatura = assinar(secret, "pre-1", "req-1", "1700000000");
        var payload = new ObjectMapper().readTree("{\"type\":\"subscription_preapproval\",\"data\":{\"id\":\"pre-1\"}}");
        when(repository.findByProvedorAssinaturaId("pre-1")).thenReturn(Optional.empty());

        var r = service(true, "", "", secret).webhook(assinatura, "req-1", payload);

        assertEquals(true, r.get("recebido"));
        assertEquals(false, r.get("processado"));
        verify(repository, never()).save(any());
    }

    private static String assinar(String secret, String dataId, String requestId, String ts)
            throws Exception {
        String manifest = "id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String v1 = HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
        return "ts=" + ts + ",v1=" + v1;
    }
}
