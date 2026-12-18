package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.repository.VinculoWhatsappRepository;
import com.finanzas.finanzas.service.CodigoVinculoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class WhatsappControllerTest {

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void vincularComCorpoNuloEhCodigoInvalidoENao500() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("bot", null,
                        List.of(new SimpleGrantedAuthority("ROLE_BOT"))));
        WhatsappController controller = new WhatsappController(
                mock(VinculoWhatsappRepository.class), new CodigoVinculoService());

        ResponseEntity<?> r = controller.vincular("5561999999999@c.us", null);
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
    }
}
