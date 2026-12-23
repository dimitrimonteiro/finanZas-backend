package com.finanzas.finanzas.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finanzas.finanzas.dto.AlertasResponse;
import com.finanzas.finanzas.service.AlertasService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

class AlertasControllerTest {

    private AlertasService service;
    private AlertasController controller;

    @BeforeEach
    void setUp() {
        service = mock(AlertasService.class);
        controller = new AlertasController(service, mock(com.finanzas.finanzas.service.AssinaturaService.class));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void usaUidDoTokenNaoDeParametro() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user-42", null, List.of()));
        AlertasResponse esperado = new AlertasResponse(LocalDate.of(2026, 12, 22), List.of());
        when(service.alertasDoUsuario("user-42")).thenReturn(esperado);

        assertEquals(esperado, controller.listar());
        verify(service).alertasDoUsuario("user-42");
    }

    @Test
    void semAutenticacaoRejeita() {
        SecurityContextHolder.clearContext();
        assertThrows(ResponseStatusException.class, () -> controller.listar());
    }

    @Test
    void tokenDeBotSemUsuarioRejeita() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("bot", null,
                        List.of(new SimpleGrantedAuthority("ROLE_BOT"))));
        assertThrows(ResponseStatusException.class, () -> controller.listar());
    }
}
