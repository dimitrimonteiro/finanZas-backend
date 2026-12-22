package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.LancamentoRapidoRequest;
import com.finanzas.finanzas.dto.LancamentoRapidoResponse;
import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.service.EspacoService;
import com.finanzas.finanzas.service.InterpretadorLancamentoPorRegras;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LancamentoRapidoControllerTest {

    private EntradaRepository entradas;
    private SaidaRepository saidas;
    private LancamentoRapidoController controller;

    @BeforeEach
    void setUp() {
        entradas = mock(EntradaRepository.class);
        saidas = mock(SaidaRepository.class);
        Clock clock = Clock.fixed(
                LocalDate.of(2026, 12, 15).atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant(),
                ZoneId.of("America/Sao_Paulo"));
        controller = new LancamentoRapidoController(
                new InterpretadorLancamentoPorRegras(clock), entradas, saidas, mock(EspacoService.class));

        var auth = new UsernamePasswordAuthenticationToken(
                "user-1", null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void semConfirmacaoRetornaRascunhoENaoPersiste() {
        LancamentoRapidoResponse r = controller.rapido(
                new LancamentoRapidoRequest("gastei 50 no mercado", false));
        assertEquals(false, r.confirmado());
        assertNull(r.id());
        assertEquals("saida", r.tipo());
        assertEquals(new BigDecimal("50.00"), r.valor());
        assertEquals("alimentacao", r.categoria());
        verify(saidas, never()).save(any());
        verify(entradas, never()).save(any());
    }

    @Test
    void comConfirmacaoPersisteSaidaDoUsuarioAtual() {
        when(saidas.save(any(Saida.class))).thenAnswer(inv -> {
            Saida s = inv.getArgument(0);
            s.setId(7L);
            return s;
        });
        LancamentoRapidoResponse r = controller.rapido(
                new LancamentoRapidoRequest("gastei 50 no mercado", true));
        assertEquals(true, r.confirmado());
        assertEquals(7L, r.id());

        ArgumentCaptor<Saida> captor = ArgumentCaptor.forClass(Saida.class);
        verify(saidas).save(captor.capture());
        assertEquals("user-1", captor.getValue().getUserId());
        assertEquals("variável", captor.getValue().getTipo());
        assertNull(captor.getValue().getMetaId());
    }

    @Test
    void comConfirmacaoPersisteEntradaDeSalario() {
        when(entradas.save(any(Entrada.class))).thenAnswer(inv -> inv.getArgument(0));
        controller.rapido(new LancamentoRapidoRequest("recebi 3000 de salário", true));
        ArgumentCaptor<Entrada> captor = ArgumentCaptor.forClass(Entrada.class);
        verify(entradas).save(captor.capture());
        assertEquals("user-1", captor.getValue().getUserId());
        assertEquals(true, captor.getValue().isSalario());
    }

    @Test
    void textoInvalidoVira400ComMensagemClara() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> controller.rapido(new LancamentoRapidoRequest("oi tudo bem", true)));
        assertEquals(400, e.getStatusCode().value());
    }
}
