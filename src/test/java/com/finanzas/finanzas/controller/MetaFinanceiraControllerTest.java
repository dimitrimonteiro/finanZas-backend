package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.controller.MetaFinanceiraController.AporteRequest;
import com.finanzas.finanzas.model.MetaFinanceira;
import com.finanzas.finanzas.repository.MetaFinanceiraRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.service.EspacoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MetaFinanceiraControllerTest {

    private final MetaFinanceiraRepository metaRepository = mock(MetaFinanceiraRepository.class);
    private final EspacoService espacos = mock(EspacoService.class);
    private final MetaFinanceiraController controller = new MetaFinanceiraController(
            metaRepository, mock(SaidaRepository.class), espacos,
            Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneId.of("America/Sao_Paulo")));

    @BeforeEach
    void autenticar() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user-1", null, List.of()));
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private MetaFinanceira meta(String objetivo, String atual) {
        MetaFinanceira meta = new MetaFinanceira();
        meta.setId(7L);
        meta.setNomeMeta("Viagem");
        meta.setValorObjetivo(new BigDecimal(objetivo));
        meta.setValorAtual(new BigDecimal(atual));
        meta.setUserId("user-1");
        when(metaRepository.findById(7L)).thenReturn(Optional.of(meta));
        when(espacos.podeAcessar("user-1", "user-1", null)).thenReturn(true);
        return meta;
    }

    @Test
    @SuppressWarnings("unchecked")
    void aporteMaiorQueORestanteRetornaErroPadraoEmPortugues() {
        meta("100.00", "90.00");
        ResponseEntity<?> r = controller.criarAporte(7L,
                new AporteRequest(new BigDecimal("20.00"), null, null));

        // Same {"erro": ...} contract as the rest of the API (this used to
        // return a bare string), with the remaining amount in pt-BR format.
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        Map<String, Object> corpo = (Map<String, Object>) r.getBody();
        assertEquals(400, corpo.get("status"));
        assertTrue(String.valueOf(corpo.get("erro")).contains("10,00"),
                String.valueOf(corpo));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aporteEmMetaAlcancadaRetornaErroPadrao() {
        meta("100.00", "100.00");
        ResponseEntity<?> r = controller.criarAporte(7L,
                new AporteRequest(new BigDecimal("1.00"), null, null));

        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        Map<String, Object> corpo = (Map<String, Object>) r.getBody();
        assertTrue(String.valueOf(corpo.get("erro")).contains("já foi alcançada"));
    }
}
