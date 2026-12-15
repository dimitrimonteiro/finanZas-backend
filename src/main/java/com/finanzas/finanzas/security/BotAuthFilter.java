package com.finanzas.finanzas.security;

import com.finanzas.finanzas.model.VinculoWhatsapp;
import com.finanzas.finanzas.repository.VinculoWhatsappRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;

/**
 * Authenticates the WhatsApp bot via the shared {@code X-Bot-Key} header.
 *
 * <p>Requests without the header pass through untouched (web traffic is
 * authenticated later by the Firebase JWT resource server). Bot requests
 * must also carry a well-formed {@code X-Whatsapp-Id} and may only reach
 * the routes in {@link BotRoutePolicy}: the bot impersonates the linked
 * user, so a leaked key must not grant full account access. On
 * {@code POST /api/whatsapp/vincular} the bot authenticates as
 * {@code ROLE_BOT} (no user yet); everywhere else the number must already
 * be linked and the bot acts as that user ({@code ROLE_BOT_USER}).
 */
public class BotAuthFilter extends OncePerRequestFilter {

    private final String botApiKey;
    private final VinculoWhatsappRepository vinculoRepository;

    public BotAuthFilter(String botApiKey, VinculoWhatsappRepository vinculoRepository) {
        this.botApiKey = botApiKey;
        this.vinculoRepository = vinculoRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String chave = request.getHeader("X-Bot-Key");
        if (chave == null) {
            chain.doFilter(request, response);
            return;
        }

        boolean chaveValida = !botApiKey.isBlank() && MessageDigest.isEqual(
                chave.getBytes(StandardCharsets.UTF_8), botApiKey.getBytes(StandardCharsets.UTF_8));
        if (!chaveValida) {
            recusar(response, HttpServletResponse.SC_UNAUTHORIZED, "bot_key_invalida");
            return;
        }

        String whatsappId = request.getHeader("X-Whatsapp-Id");
        if (whatsappId == null || whatsappId.isBlank()) {
            recusar(response, HttpServletResponse.SC_UNAUTHORIZED, "whatsapp_id_ausente");
            return;
        }
        if (!BotRoutePolicy.whatsappIdValido(whatsappId)) {
            recusar(response, HttpServletResponse.SC_BAD_REQUEST, "whatsapp_id_invalido");
            return;
        }

        String caminho = caminhoSemContexto(request);
        if (!BotRoutePolicy.permitido(request.getMethod(), caminho)) {
            recusar(response, HttpServletResponse.SC_FORBIDDEN, "bot_sem_permissao");
            return;
        }

        if ("/api/whatsapp/vincular".equals(BotRoutePolicy.normalizar(caminho))) {
            autenticar("bot", "ROLE_BOT");
        } else {
            Optional<VinculoWhatsapp> vinculo = vinculoRepository.findByWhatsappId(whatsappId);
            if (vinculo.isEmpty()) {
                recusar(response, HttpServletResponse.SC_UNAUTHORIZED, "nao_vinculado");
                return;
            }
            autenticar(vinculo.get().getUserId(), "ROLE_BOT_USER");
        }

        chain.doFilter(request, response);
    }

    /** Request path without the servlet context path, so routing checks survive a context-path. */
    private String caminhoSemContexto(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contexto = request.getContextPath();
        if (contexto != null && !contexto.isEmpty() && uri.startsWith(contexto)) {
            return uri.substring(contexto.length());
        }
        return uri;
    }

    private void autenticar(String nome, String role) {
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new UsernamePasswordAuthenticationToken(
                nome, null, List.of(new SimpleGrantedAuthority(role))));
        SecurityContextHolder.setContext(contexto);
    }

    private void recusar(HttpServletResponse response, int status, String codigo) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"erro\":\"" + codigo + "\"}");
    }
}
