package com.finanzas.finanzas.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finanzas.finanzas.dto.DashboardLayoutRequest;
import com.finanzas.finanzas.model.PreferenciaDashboard;
import com.finanzas.finanzas.repository.PreferenciaDashboardRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

class PreferenciaDashboardControllerTest {
    private PreferenciaDashboardRepository repository;
    private PreferenciaDashboardController controller;

    @BeforeEach
    void setUp() {
        repository = mock(PreferenciaDashboardRepository.class);
        controller = new PreferenciaDashboardController(repository, new ObjectMapper(), mock(com.finanzas.finanzas.service.AssinaturaService.class));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user-1", null, List.of()));
    }

    @AfterEach
    void tearDown() { SecurityContextHolder.clearContext(); }

    @Test
    void salvaLayoutDoUsuarioAutenticado() {
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());
        var result = controller.put(new DashboardLayoutRequest("[{\"id\":\"saldo\"}]"));
        assertEquals("[{\"id\":\"saldo\"}]", result.get("layoutJson"));
        verify(repository).save(any(PreferenciaDashboard.class));
    }

    @Test
    void rejeitaLayoutQueNaoEhArray() {
        assertThrows(ResponseStatusException.class,
                () -> controller.put(new DashboardLayoutRequest("{\"id\":\"saldo\"}")));
    }
}
