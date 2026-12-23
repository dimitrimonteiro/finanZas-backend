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
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Real Mercado Pago preapproval client. The access token comes only from
 * the environment (MP_ACCESS_TOKEN); it is never logged or returned.
 * Creates a pending subscription (no card on our side): the buyer
 * authorizes payment at the returned init_point checkout.
 */
@Component
public class MercadoPagoRestClient implements MercadoPagoClient {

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
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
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
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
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
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Não foi possível cancelar a assinatura no Mercado Pago.");
        }
    }
}
