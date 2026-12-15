package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.DesfazerUltimoResponse;
import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DesfazerUltimoLancamentoServiceTest {

    private static final String USER = "user-1";
    private static final LocalDateTime T1 = LocalDateTime.of(2026, 12, 15, 10, 0);
    private static final LocalDateTime T2 = LocalDateTime.of(2026, 12, 15, 11, 0);

    private EntradaRepository entradas;
    private SaidaRepository saidas;
    private DesfazerUltimoLancamentoService service;

    @BeforeEach
    void setUp() {
        entradas = mock(EntradaRepository.class);
        saidas = mock(SaidaRepository.class);
        service = new DesfazerUltimoLancamentoService(entradas, saidas);
        when(entradas.findByUserId(eq(USER), any(Pageable.class))).thenReturn(List.of());
        when(saidas.findByUserId(eq(USER), any(Pageable.class))).thenReturn(List.of());
    }

    private Entrada entrada(long id, LocalDate data, LocalDateTime criadoEm) {
        Entrada e = new Entrada();
        e.setId(id);
        e.setDescricao("Salário");
        e.setValor(new BigDecimal("2000.00"));
        e.setCategoria("salario");
        e.setData(data);
        e.setUserId(USER);
        e.setCriadoEm(criadoEm);
        return e;
    }

    private Saida saida(long id, LocalDate data, LocalDateTime criadoEm) {
        Saida s = new Saida();
        s.setId(id);
        s.setDescricao("Uber");
        s.setValor(new BigDecimal("45.00"));
        s.setCategoria("transporte");
        s.setTipo("variável");
        s.setData(data);
        s.setUserId(USER);
        s.setCriadoEm(criadoEm);
        return s;
    }

    private void comEntrada(Entrada e) {
        when(entradas.findByUserId(eq(USER), any(Pageable.class))).thenReturn(List.of(e));
    }

    private void comSaida(Saida s) {
        when(saidas.findByUserId(eq(USER), any(Pageable.class))).thenReturn(List.of(s));
    }

    @Test
    void desfazSaidaMaisRecenteMesmoComDataRetroativa() {
        // Salary dated today but created first; backdated expense created
        // after it. Undo must remove the expense, not the salary.
        comEntrada(entrada(1, LocalDate.of(2026, 12, 15), T1));
        Saida uber = saida(2, LocalDate.of(2026, 12, 14), T2);
        comSaida(uber);

        DesfazerUltimoResponse r = service.desfazerUltimo(USER);

        assertEquals(2L, r.id());
        assertEquals("saida", r.tipo());
        assertEquals("Uber", r.descricao());
        assertEquals(new BigDecimal("45.00"), r.valor());
        verify(saidas).delete(uber);
        verify(entradas, never()).delete(any());
    }

    @Test
    void desfazEntradaMaisRecente() {
        Entrada salario = entrada(3, LocalDate.of(2026, 12, 15), T2);
        comEntrada(salario);
        comSaida(saida(2, LocalDate.of(2026, 12, 15), T1));

        DesfazerUltimoResponse r = service.desfazerUltimo(USER);

        assertEquals(3L, r.id());
        assertEquals("entrada", r.tipo());
        verify(entradas).delete(salario);
        verify(saidas, never()).delete(any());
    }

    @Test
    void registroLegadoSemCriadoEmEhOMaisAntigo() {
        // Pre-criadoEm rows (null) lose to any timestamped row, even with a
        // newer transaction date.
        comEntrada(entrada(9, LocalDate.of(2026, 12, 15), null));
        Saida uber = saida(2, LocalDate.of(2026, 12, 10), T1);
        comSaida(uber);

        assertEquals(2L, service.desfazerUltimo(USER).id());
        verify(saidas).delete(uber);
    }

    @Test
    void ambosLegadosDesempatamPelaData() {
        assertFalse(DesfazerUltimoLancamentoService.entradaEhMaisRecente(
                entrada(1, LocalDate.of(2026, 12, 1), null),
                saida(2, LocalDate.of(2026, 12, 10), null)));
        assertTrue(DesfazerUltimoLancamentoService.entradaEhMaisRecente(
                entrada(1, LocalDate.of(2026, 12, 10), null),
                saida(2, LocalDate.of(2026, 12, 1), null)));
    }

    @Test
    void aporteMaisRecenteEhRecusadoSemApagarNada() {
        comEntrada(entrada(1, LocalDate.of(2026, 12, 15), T1));
        Saida aporte = saida(2, LocalDate.of(2026, 12, 15), T2);
        aporte.setTipo("aporte");
        aporte.setCategoria("metas");
        aporte.setMetaId(7L);
        comSaida(aporte);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.desfazerUltimo(USER));

        assertEquals(409, e.getStatusCode().value());
        verify(saidas, never()).delete(any());
        verify(entradas, never()).delete(any());
    }

    @Test
    void aporteAntigoNaoBloqueiaDesfazerEntradaRecente() {
        Saida aporte = saida(2, LocalDate.of(2026, 12, 14), T1);
        aporte.setTipo("aporte");
        aporte.setMetaId(7L);
        comSaida(aporte);
        Entrada salario = entrada(3, LocalDate.of(2026, 12, 15), T2);
        comEntrada(salario);

        assertEquals(3L, service.desfazerUltimo(USER).id());
        verify(entradas).delete(salario);
    }

    @Test
    void semLancamentosRetorna404() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.desfazerUltimo(USER));
        assertEquals(404, e.getStatusCode().value());
        verify(entradas, never()).delete(any());
        verify(saidas, never()).delete(any());
    }

    @Test
    void buscaSempreEscopadaAoUsuarioComLimiteUm() {
        comSaida(saida(2, LocalDate.of(2026, 12, 15), T1));
        service.desfazerUltimo(USER);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(saidas).findByUserId(eq(USER), captor.capture());
        assertEquals(1, captor.getValue().getPageSize());
        // criadoEm DESC with nulls last, so legacy rows never win in Postgres.
        var ordem = captor.getValue().getSort().getOrderFor("criadoEm");
        assertTrue(ordem != null && ordem.isDescending()
                && ordem.getNullHandling() == org.springframework.data.domain.Sort.NullHandling.NULLS_LAST);
    }
}
