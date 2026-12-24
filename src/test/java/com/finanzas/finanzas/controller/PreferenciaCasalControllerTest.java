package com.finanzas.finanzas.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finanzas.finanzas.dto.CasalPreferenciaRequest;
import com.finanzas.finanzas.model.PreferenciaDashboard;
import com.finanzas.finanzas.repository.PreferenciaDashboardRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class PreferenciaCasalControllerTest {
    private PreferenciaDashboardRepository repository;
    private PreferenciaCasalController controller;

    @BeforeEach
    void setUp() {
        repository = mock(PreferenciaDashboardRepository.class);
        controller = new PreferenciaCasalController(repository);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user-1", null, List.of()));
    }

    @AfterEach
    void tearDown() { SecurityContextHolder.clearContext(); }

    @Test
    void padraoEhLigadoSemPreferenciaSalva() {
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());
        assertEquals(true, controller.get().get("ativo"));
    }

    @Test
    void linhaAntigaSemValorEhLigado() {
        PreferenciaDashboard antiga = new PreferenciaDashboard();
        antiga.setUserId("user-1");
        antiga.setLayoutJson("[{\"id\":\"saldo\"}]");
        when(repository.findByUserId("user-1")).thenReturn(Optional.of(antiga));
        assertEquals(true, controller.get().get("ativo"));
    }

    @Test
    void desligaEPersisteSemApagarLayout() {
        PreferenciaDashboard existente = new PreferenciaDashboard();
        existente.setUserId("user-1");
        existente.setLayoutJson("[{\"id\":\"saldo\"}]");
        when(repository.findByUserId("user-1")).thenReturn(Optional.of(existente));

        assertEquals(false, controller.put(new CasalPreferenciaRequest(false)).get("ativo"));

        ArgumentCaptor<PreferenciaDashboard> captor = ArgumentCaptor.forClass(PreferenciaDashboard.class);
        verify(repository).save(captor.capture());
        assertEquals(false, captor.getValue().isCasalAtivo());
        assertEquals("[{\"id\":\"saldo\"}]", captor.getValue().getLayoutJson());
    }

    @Test
    void desligaSemPreferenciaPrevia() {
        when(repository.findByUserId("user-1")).thenReturn(Optional.empty());
        assertEquals(false, controller.put(new CasalPreferenciaRequest(false)).get("ativo"));
        verify(repository).save(any(PreferenciaDashboard.class));
    }
}
