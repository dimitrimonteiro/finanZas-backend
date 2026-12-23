package com.finanzas.finanzas.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finanzas.finanzas.model.PeriodoAssinatura;
import org.junit.jupiter.api.Test;

class CheckoutRequestTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void aceitaPeriodoMinusculoEnviadoPeloFrontend() throws Exception {
        CheckoutRequest mensal = objectMapper.readValue(
                "{\"periodo\":\"mensal\"}", CheckoutRequest.class);
        CheckoutRequest anual = objectMapper.readValue(
                "{\"periodo\":\"anual\"}", CheckoutRequest.class);

        assertThat(mensal.periodo()).isEqualTo(PeriodoAssinatura.MENSAL);
        assertThat(anual.periodo()).isEqualTo(PeriodoAssinatura.ANUAL);
    }

    @Test
    void aceitaPeriodoMaiusculo() throws Exception {
        CheckoutRequest request = objectMapper.readValue(
                "{\"periodo\":\"MENSAL\"}", CheckoutRequest.class);

        assertThat(request.periodo()).isEqualTo(PeriodoAssinatura.MENSAL);
    }
}
