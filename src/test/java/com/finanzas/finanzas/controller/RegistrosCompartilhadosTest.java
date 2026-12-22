package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.MetaFinanceira;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.MetaFinanceiraRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.service.EspacoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Record-level isolation: a shared record is readable/editable by space
 * members (not only its creator), a personal record stays private, and
 * creating into a space the caller does not belong to is rejected.
 * Membership itself is covered by {@code EspacoServiceTest}; here
 * {@link EspacoService} is stubbed to the membership outcome.
 */
class RegistrosCompartilhadosTest {

    private static final Long ESPACO = 5L;

    private EntradaRepository entradas;
    private SaidaRepository saidas;
    private MetaFinanceiraRepository metas;
    private EspacoService espacos;
    private EntradaController entradaController;
    private SaidaController saidaController;
    private MetaFinanceiraController metaController;

    @BeforeEach
    void setUp() {
        entradas = mock(EntradaRepository.class);
        saidas = mock(SaidaRepository.class);
        metas = mock(MetaFinanceiraRepository.class);
        espacos = mock(EspacoService.class);
        entradaController = new EntradaController(entradas, espacos);
        saidaController = new SaidaController(saidas, espacos);
        metaController = new MetaFinanceiraController(metas, saidas, espacos,
                Clock.fixed(Instant.parse("2026-12-22T15:00:00Z"), ZoneId.of("America/Sao_Paulo")));
        autenticar("parceira");
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private void autenticar(String userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userId, null, List.of()));
    }

    private Entrada entradaCompartilhada() {
        Entrada e = new Entrada();
        e.setId(1L);
        e.setDescricao("Salário");
        e.setValor(new BigDecimal("1000.00"));
        e.setData(LocalDate.of(2026, 12, 1));
        e.setCategoria("salario");
        e.setUserId("dono");
        e.setEspacoId(ESPACO);
        when(entradas.findById(1L)).thenReturn(Optional.of(e));
        return e;
    }

    @Test
    void membroLeEEditaRegistroCompartilhadoDoParceiro() {
        Entrada e = entradaCompartilhada();
        when(espacos.podeAcessar("parceira", "dono", ESPACO)).thenReturn(true);
        when(entradas.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(1L, entradaController.getEntradaById(1L).getId());

        Entrada detalhes = new Entrada();
        detalhes.setDescricao("Salário (ajustado)");
        detalhes.setValor(new BigDecimal("1100.00"));
        detalhes.setData(LocalDate.of(2026, 12, 1));
        detalhes.setCategoria("salario");
        detalhes.setEspacoId(ESPACO);
        Entrada atualizada = entradaController.updateEntrada(1L, detalhes);
        assertEquals(new BigDecimal("1100.00"), atualizada.getValor());
        assertEquals("dono", atualizada.getUserId()); // creator is preserved
        assertEquals(ESPACO, atualizada.getEspacoId());
        assertEquals(e.getId(), atualizada.getId());
    }

    @Test
    void estranhoNaoVeRegistroCompartilhadoNemPessoal() {
        entradaCompartilhada();
        when(espacos.podeAcessar("estranho", "dono", ESPACO)).thenReturn(false);
        autenticar("estranho");
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> entradaController.getEntradaById(1L));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void criarEmEspacoAlheioEhRejeitado() {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Espaço não encontrado."))
                .when(espacos).validarEspacoOpcional("parceira", 999L);
        Saida saida = new Saida();
        saida.setDescricao("Mercado");
        saida.setValor(new BigDecimal("50.00"));
        saida.setData(LocalDate.of(2026, 12, 22));
        saida.setEspacoId(999L);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> saidaController.createSaida(saida));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void aporteEmMetaCompartilhadaHerdaEspaco() {
        MetaFinanceira meta = new MetaFinanceira();
        meta.setId(7L);
        meta.setNomeMeta("Viagem do casal");
        meta.setValorObjetivo(new BigDecimal("5000.00"));
        meta.setValorAtual(BigDecimal.ZERO);
        meta.setDataLimite(LocalDate.of(2027, 12, 1));
        meta.setUserId("dono");
        meta.setEspacoId(ESPACO);
        when(metas.findById(7L)).thenReturn(Optional.of(meta));
        when(espacos.podeAcessar("parceira", "dono", ESPACO)).thenReturn(true);
        when(metas.save(any())).thenAnswer(inv -> inv.getArgument(0));

        metaController.criarAporte(7L, new MetaFinanceiraController.AporteRequest(
                new BigDecimal("200.00"), null, null));

        ArgumentCaptor<Saida> captor = ArgumentCaptor.forClass(Saida.class);
        verify(saidas).save(captor.capture());
        assertEquals(ESPACO, captor.getValue().getEspacoId());
        assertEquals("parceira", captor.getValue().getUserId());
        assertEquals(7L, captor.getValue().getMetaId());
        assertEquals(new BigDecimal("200.00"), meta.getValorAtual());
    }

    @Test
    void listarUsaConsultaDeEscopoResolvida() {
        EspacoService.Consulta consulta = new EspacoService.Consulta(
                com.finanzas.finanzas.service.EscopoVisao.COMPARTILHADO, List.of(ESPACO), false);
        when(espacos.resolverConsulta("parceira", "compartilhado", null)).thenReturn(consulta);
        when(saidas.findNoEscopo("parceira", false, List.of(ESPACO))).thenReturn(List.of());
        assertEquals(List.of(), saidaController.getAllSaidas("compartilhado", null));
        verify(saidas).findNoEscopo("parceira", false, List.of(ESPACO));
    }
}
