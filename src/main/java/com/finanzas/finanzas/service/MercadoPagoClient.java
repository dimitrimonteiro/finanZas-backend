package com.finanzas.finanzas.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.finanzas.finanzas.model.PeriodoAssinatura;

/** Mercado Pago Subscriptions (preapproval) API. Mocked in tests. */
public interface MercadoPagoClient {
    JsonNode criarPreapproval(String userId, String email, PeriodoAssinatura periodo);
    JsonNode buscarPreapproval(String preapprovalId);
    void cancelarPreapproval(String preapprovalId);
}
