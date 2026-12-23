package com.finanzas.finanzas.security;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RateLimitFilterTest {
    @Test
    void bloqueiaAposLimiteEResetaNaJanela() {
        var f = new RateLimitFilter();
        assertTrue(f.permitir("g:1.2.3.4", 2, 0));
        assertTrue(f.permitir("g:1.2.3.4", 2, 1000));
        assertFalse(f.permitir("g:1.2.3.4", 2, 2000));
        assertTrue(f.permitir("g:1.2.3.4", 2, 61_000));
    }

    @Test
    void sensivelSoEscritaCritica() {
        assertTrue(RateLimitFilter.sensivel("DELETE", "/api/conta"));
        assertTrue(RateLimitFilter.sensivel("POST", "/api/assinatura/checkout"));
        assertFalse(RateLimitFilter.sensivel("GET", "/api/conta"));
        assertFalse(RateLimitFilter.sensivel("POST", "/api/assinatura/webhook"));
    }
}
