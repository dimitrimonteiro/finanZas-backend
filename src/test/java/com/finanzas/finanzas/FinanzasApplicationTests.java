package com.finanzas.finanzas;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Smoke test that runs without infrastructure.
 *
 * <p>The generated {@code @SpringBootTest contextLoads} was removed: it
 * required a real PostgreSQL datasource (DATABASE_URL/USERNAME/PASSWORD)
 * and Firebase configuration, so the suite could not run on a clean clone
 * or in CI. Behaviour is covered by unit tests under
 * {@code security/}, {@code service/} and {@code controller/}; a full
 * context/integration test belongs in a Testcontainers-backed suite.
 */
class FinanzasApplicationTests {

    @Test
    void aplicacaoEhSpringBootApplication() {
        assertNotNull(FinanzasApplication.class.getAnnotation(SpringBootApplication.class));
    }
}
