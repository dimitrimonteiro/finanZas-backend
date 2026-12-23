package com.finanzas.finanzas.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Basic in-memory rate limit per client IP: generous for normal API use,
 * strict on sensitive writes (checkout, account deletion, imports).
 * Single-instance deployment, so no distributed store is needed yet.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    static final int LIMITE_GERAL = 300;
    static final int LIMITE_SENSIVEL = 20;
    static final long JANELA_MS = 60_000;

    private record Janela(long inicio, AtomicInteger contagem) {}

    private final ConcurrentHashMap<String, Janela> janelas = new ConcurrentHashMap<>();

    static boolean sensivel(String metodo, String caminho) {
        if ("GET".equals(metodo) || "OPTIONS".equals(metodo)) return false;
        return caminho.startsWith("/api/assinatura/checkout")
                || caminho.startsWith("/api/conta")
                || caminho.startsWith("/api/import")
                || caminho.startsWith("/api/whatsapp/vinculo");
    }

    boolean permitir(String chave, int limite, long agoraMs) {
        Janela j = janelas.compute(chave, (k, atual) ->
                atual == null || agoraMs - atual.inicio() >= JANELA_MS
                        ? new Janela(agoraMs, new AtomicInteger(0)) : atual);
        if (janelas.size() > 10_000) {
            janelas.entrySet().removeIf(e -> agoraMs - e.getValue().inicio() >= JANELA_MS);
        }
        return j.contagem().incrementAndGet() <= limite;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String caminho = request.getRequestURI();
        if (caminho.startsWith("/api/")) {
            boolean sensivel = sensivel(request.getMethod(), caminho);
            String ip = ip(request);
            int limite = sensivel ? LIMITE_SENSIVEL : LIMITE_GERAL;
            if (!permitir((sensivel ? "s:" : "g:") + ip, limite, System.currentTimeMillis())) {
                response.setStatus(429);
                response.setContentType("application/json;charset=UTF-8");
                response.setHeader("Retry-After", "60");
                response.getWriter().write(
                        "{\"erro\":\"Muitas requisições. Aguarde um minuto e tente de novo.\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private String ip(HttpServletRequest request) {
        String forwarded = request.getHeader("Fly-Client-IP");
        if (forwarded == null || forwarded.isBlank()) {
            forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null) forwarded = forwarded.split(",")[0].trim();
        }
        return forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded;
    }
}
