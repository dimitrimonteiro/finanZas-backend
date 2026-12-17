package com.finanzas.finanzas.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Smoke test da documentacao OpenAPI, sem subir o contexto Spring
 * (que exigiria PostgreSQL e Firebase reais).
 */
class OpenApiConfigTest {

    @Test
    void defineTituloVersaoESegurancaBearer() {
        OpenAPIDefinition definition = OpenApiConfig.class.getAnnotation(OpenAPIDefinition.class);
        assertNotNull(definition);
        assertEquals("FinanZas API", definition.info().title());
        assertEquals("bearerAuth", definition.security()[0].name());

        SecurityScheme scheme = OpenApiConfig.class.getAnnotation(SecurityScheme.class);
        assertNotNull(scheme);
        assertEquals("bearerAuth", scheme.name());
        assertEquals("bearer", scheme.scheme());
        assertEquals("JWT", scheme.bearerFormat());
    }
}
