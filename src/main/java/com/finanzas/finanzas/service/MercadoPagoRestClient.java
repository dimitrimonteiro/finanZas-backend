package com.finanzas.finanzas.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.finanzas.finanzas.model.PeriodoAssinatura;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Real Mercado Pago preapproval client. The access token comes only from
 * the environment (MP_ACCESS_TOKEN); it is never logged or returned.
 * Creates a pending subscription (no card on our side): the buyer
 * authorizes payment at the returned init_point checkout.
 */
@Component
public class MercadoPagoRestClient implements MercadoPagoClient {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoRestClient.class);

    private final RestClient restClient;
    private final String accessToken;
    private final String backUrl;

    public MercadoPagoRestClient(
            @Value("${app.mercadopago.access-token:}") String accessToken,
            @Value("${app.mercadopago.back-url:https://usefinanzas.com.br/assinatura}") String backUrl,
            @Value("${app.mercadopago.api-base-url:https://api.mercadopago.com}") String apiBaseUrl) {
        this.accessToken = accessToken;
        this.backUrl = backUrl;
        this.restClient = RestClient.builder().baseUrl(apiBaseUrl).build();
    }

    @Override
    public JsonNode criarPreapproval(String userId, String email, PeriodoAssinatura periodo) {
        Map<String, Object> body = Map.of(
                "reason", "FinanZas Pro " + (periodo == PeriodoAssinatura.ANUAL ? "anual" : "mensal"),
                "external_reference", userId,
                "payer_email", email,
                "back_url", backUrl,
                "status", "pending",
                "auto_recurring", Map.of(
                        "frequency", periodo.meses(),
                        "frequency_type", "months",
                        "transaction_amount", periodo.valor(),
                        "currency_id", "BRL"));
        try {
            return restClient.post().uri("/preapproval")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            throw erroProvedor("criar preapproval", e,
                    "Não foi possível iniciar a assinatura no Mercado Pago.");
        }
    }

    @Override
    public JsonNode buscarPreapproval(String preapprovalId) {
        try {
            return restClient.get().uri("/preapproval/{id}", preapprovalId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            throw erroProvedor("consultar preapproval", e,
                    "Não foi possível consultar a assinatura no Mercado Pago.");
        }
    }

    @Override
    public void cancelarPreapproval(String preapprovalId) {
        try {
            restClient.put().uri("/preapproval/{id}", preapprovalId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("status", "cancelled"))
                    .retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw erroProvedor("cancelar preapproval", e,
                    "Não foi possível cancelar a assinatura no Mercado Pago.");
        }
    }

    /**
     * Surfaces the provider's safe error detail (HTTP status, MP error
     * code/message) in the log and in the API response, so a failed
     * checkout is diagnosable instead of a generic toast. Never includes
     * the access token, payer e-mail or request body.
     */
    static ResponseStatusException erroProvedor(String operacao, RestClientException e, String base) {
        String detalhe = detalheSeguro(e);
        log.warn("Mercado Pago {} falhou: {}", operacao, detalhe);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                detalhe.isBlank() ? base : base + " (" + detalhe + ")");
    }

    static String detalheSeguro(RestClientException e) {
        if (!(e instanceof RestClientResponseException r)) {
            return e.getClass().getSimpleName();
        }
        String corpo = r.getResponseBodyAsString();
        String codigo = extrair(corpo, "code");
        String mensagem = extrair(corpo, "message");
        String causa = extrair(corpo, "description");
        StringBuilder sb = new StringBuilder("HTTP ").append(r.getStatusCode().value());
        if (!codigo.isBlank()) sb.append(" ").append(codigo);
        if (!mensagem.isBlank()) sb.append(": ").append(mensagem);
        if (!causa.isBlank() && !causa.equals(mensagem)) sb.append(" — ").append(causa);
        String detalhe = sb.toString().replaceAll("[\\r\\n]+", " ");
        return detalhe.length() > 300 ? detalhe.substring(0, 300) : detalhe;
    }

    private static String extrair(String json, String campo) {
        if (json == null) return "";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\"" + campo + "\"\\s*:\\s*(?:\"([^\"]*)\"|([0-9]+))")
                .matcher(json);
        if (!m.find()) return "";
        String v = m.group(1) != null ? m.group(1) : m.group(2);
        return v == null ? "" : v.trim();
    }
}
