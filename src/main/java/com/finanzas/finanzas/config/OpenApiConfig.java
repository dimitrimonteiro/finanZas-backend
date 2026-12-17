package com.finanzas.finanzas.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * Documentacao OpenAPI da API do FinanZas (Swagger UI em /swagger-ui.html,
 * especificacao em /v3/api-docs). A autenticacao usa o ID token do Firebase
 * como Bearer token: no Swagger UI, clique em "Authorize" e cole o token.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "FinanZas API",
                version = "v1",
                description = "API REST do FinanZas, gerenciador de financas pessoais: "
                        + "entradas, saidas, lancamento rapido, insights, orcamentos, metas, "
                        + "recorrencias, exportacao/importacao CSV e vinculo com WhatsApp. "
                        + "Todas as rotas /api/** exigem um ID token do Firebase como Bearer token.",
                contact = @Contact(name = "Dimitri Monteiro", url = "https://github.com/dimitrimonteiro/finanZas-backend"),
                license = @License(name = "MIT")),
        servers = @Server(url = "/", description = "Servidor atual"),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "ID token do Firebase (Authorization: Bearer <token>)")
public class OpenApiConfig {
}
