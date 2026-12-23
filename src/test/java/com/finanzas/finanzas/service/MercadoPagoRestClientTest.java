package com.finanzas.finanzas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientResponseException;

class MercadoPagoRestClientTest {

    @Test
    void detalheSeguroExpoeStatusCodigoEMensagemDoProvedor() {
        var e = new RestClientResponseException(
                "400 Bad Request", HttpStatus.BAD_REQUEST, "Bad Request",
                HttpHeaders.EMPTY,
                ("{\"message\":\"Invalid request\",\"code\":\"rejected_by_regulations\","
                        + "\"cause\":[{\"description\":\"collector not compliant\"}]}")
                        .getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        String detalhe = MercadoPagoRestClient.detalheSeguro(e);
        assertTrue(detalhe.contains("HTTP 400"));
        assertTrue(detalhe.contains("rejected_by_regulations"));
        assertTrue(detalhe.contains("Invalid request"));
        assertTrue(detalhe.contains("collector not compliant"));
    }

    @Test
    void erroProvedorMantem502ComDetalhe() {
        var e = new RestClientResponseException(
                "401", HttpStatus.UNAUTHORIZED, "Unauthorized", HttpHeaders.EMPTY,
                "{\"message\":\"invalid access token\"}".getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        var ex = MercadoPagoRestClient.erroProvedor("criar preapproval", e, "Falhou.");
        assertEquals(502, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("HTTP 401"));
        assertTrue(ex.getReason().contains("invalid access token"));
    }
}
