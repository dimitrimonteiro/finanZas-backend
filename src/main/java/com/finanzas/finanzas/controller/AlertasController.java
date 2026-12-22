package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.AlertasResponse;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.AlertasService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Proactive alerts for the notification bell: {@code GET /api/alertas}.
 * The user id comes from the authenticated token ({@link UsuarioAtual}),
 * never from a request parameter, and the alerts are computed on the fly —
 * see {@code AlertasCalculator} for the rules.
 */
@RestController
@RequestMapping("/api/alertas")
public class AlertasController {

    private final AlertasService alertasService;

    public AlertasController(AlertasService alertasService) {
        this.alertasService = alertasService;
    }

    @GetMapping
    public AlertasResponse listar() {
        return alertasService.alertasDoUsuario(UsuarioAtual.uid());
    }
}
