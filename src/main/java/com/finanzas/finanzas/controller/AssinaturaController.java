package com.finanzas.finanzas.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.finanzas.finanzas.dto.AssinaturaResponse;
import com.finanzas.finanzas.dto.CheckoutRequest;
import com.finanzas.finanzas.model.PeriodoAssinatura;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.AssinaturaService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pro plan endpoints. {@code /webhook} is the only public one (Mercado
 * Pago cannot send a Firebase token); it is protected by HMAC signature
 * validation in the service instead. Everything else needs auth.
 */
@RestController
@RequestMapping("/api/assinatura")
public class AssinaturaController {

    private final AssinaturaService service;

    public AssinaturaController(AssinaturaService service) {
        this.service = service;
    }

    @GetMapping
    public AssinaturaResponse obter() {
        return service.obter(UsuarioAtual.uid(), UsuarioAtual.email());
    }

    @PostMapping("/checkout")
    public ResponseEntity<Map<String, Object>> checkout(
            @RequestBody(required = false) CheckoutRequest request) {
        var resultado = service.checkout(
                UsuarioAtual.uid(),
                UsuarioAtual.email(),
                request != null ? request.periodoOuPadrao()
                        : PeriodoAssinatura.MENSAL);
        return ResponseEntity.status(resultado.status()).body(resultado.corpo());
    }

    @PostMapping("/cancelar")
    public AssinaturaResponse cancelar() {
        return service.cancelar(UsuarioAtual.uid(), UsuarioAtual.email());
    }

    @PostMapping("/webhook")
    public Map<String, Object> webhook(
            @RequestHeader(value = "x-signature", required = false) String xSignature,
            @RequestHeader(value = "x-request-id", required = false) String xRequestId,
            @RequestBody(required = false) JsonNode payload) {
        return service.webhook(xSignature, xRequestId, payload);
    }
}
