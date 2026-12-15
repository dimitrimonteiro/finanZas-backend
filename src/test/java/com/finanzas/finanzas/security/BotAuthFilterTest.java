package com.finanzas.finanzas.security;

import com.finanzas.finanzas.model.VinculoWhatsapp;
import com.finanzas.finanzas.repository.VinculoWhatsappRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BotAuthFilterTest {

    private static final String CHAVE = "chave-de-teste";
    private static final String NUMERO = "5561999999999@c.us";

    private VinculoWhatsappRepository vinculos;
    private BotAuthFilter filtro;

    @BeforeEach
    void setUp() {
        vinculos = mock(VinculoWhatsappRepository.class);
        VinculoWhatsapp vinculo = new VinculoWhatsapp();
        vinculo.setWhatsappId(NUMERO);
        vinculo.setUserId("user-1");
        when(vinculos.findByWhatsappId(NUMERO)).thenReturn(Optional.of(vinculo));
        when(vinculos.findByWhatsappId("5561888888888")).thenReturn(Optional.empty());
        filtro = new BotAuthFilter(CHAVE, vinculos);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private record Resultado(MockHttpServletResponse response, MockFilterChain chain) {
        boolean passou() {
            return chain.getRequest() != null;
        }
    }

    private Resultado executar(String metodo, String caminho) throws Exception {
        return executar(metodo, caminho, CHAVE, NUMERO);
    }

    private Resultado executar(String metodo, String caminho, String chave, String whatsappId)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(metodo, caminho);
        if (chave != null) {
            request.addHeader("X-Bot-Key", chave);
        }
        if (whatsappId != null) {
            request.addHeader("X-Whatsapp-Id", whatsappId);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filtro.doFilter(request, response, chain);
        return new Resultado(response, chain);
    }

    // ------------------------------------------------------------- web traffic

    @Test
    void semChaveDoBotPassaParaAutenticacaoWeb() throws Exception {
        Resultado r = executar("DELETE", "/api/entradas/1", null, null);
        assertTrue(r.passou());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void chaveInvalidaEhRecusada() throws Exception {
        Resultado r = executar("GET", "/api/entradas", "errada", NUMERO);
        assertEquals(401, r.response().getStatus());
        assertTrue(r.response().getContentAsString().contains("bot_key_invalida"));
    }

    @Test
    void chaveNaoConfiguradaFalhaFechado() throws Exception {
        filtro = new BotAuthFilter("", vinculos);
        Resultado r = executar("GET", "/api/entradas", "", NUMERO);
        assertEquals(401, r.response().getStatus());
    }

    // ------------------------------------------------------------ whatsapp id

    @Test
    void whatsappIdAusenteEhRecusado() throws Exception {
        Resultado r = executar("GET", "/api/entradas", CHAVE, null);
        assertEquals(401, r.response().getStatus());
        assertTrue(r.response().getContentAsString().contains("whatsapp_id_ausente"));
    }

    @Test
    void whatsappIdMalformadoEhRecusado() throws Exception {
        for (String invalido : new String[]{
                "abc", "+5561999999999", "55 61 99999-9999", "123",
                "5561999999999@evil.example", "5".repeat(64), "5561999999999@c.us "}) {
            Resultado r = executar("GET", "/api/entradas", CHAVE, invalido);
            assertEquals(400, r.response().getStatus(), "deveria recusar: " + invalido);
            assertTrue(r.response().getContentAsString().contains("whatsapp_id_invalido"));
        }
    }

    @Test
    void whatsappIdValidoComOuSemDominio() {
        assertTrue(BotRoutePolicy.whatsappIdValido("5561999999999"));
        assertTrue(BotRoutePolicy.whatsappIdValido("5561999999999@c.us"));
        assertTrue(BotRoutePolicy.whatsappIdValido("5561999999999@s.whatsapp.net"));
    }

    // ----------------------------------------------------------------- allowed

    @Test
    void rotasPermitidasAutenticamComoUsuarioVinculado() throws Exception {
        String[][] permitidas = {
                {"GET", "/api/entradas"}, {"GET", "/api/entradas/total"},
                {"POST", "/api/entradas"},
                {"GET", "/api/saidas"}, {"GET", "/api/saidas/total"},
                {"POST", "/api/saidas"},
                {"GET", "/api/orcamentos"},
                {"GET", "/api/metas"}, {"GET", "/api/metas/3/aportes"},
                {"GET", "/api/whatsapp/status"},
                {"DELETE", "/api/whatsapp/vinculo"},
                {"POST", "/api/lancamentos/rapido"},
                {"POST", "/api/lancamentos/desfazer-ultimo"},
                {"GET", "/api/insights/resumo"},
        };
        for (String[] rota : permitidas) {
            SecurityContextHolder.clearContext();
            Resultado r = executar(rota[0], rota[1]);
            assertTrue(r.passou(), "deveria permitir " + rota[0] + " " + rota[1]);
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            assertNotNull(auth);
            assertEquals("user-1", auth.getName());
            assertTrue(auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_BOT_USER".equals(a.getAuthority())));
        }
    }

    @Test
    void barraFinalNaoQuebraAllowlist() throws Exception {
        assertTrue(executar("GET", "/api/entradas/").passou());
    }

    @Test
    void vincularAutenticaComoBotSemUsuario() throws Exception {
        Resultado r = executar("POST", "/api/whatsapp/vincular", CHAVE, "5561888888888");
        assertTrue(r.passou());
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertEquals("bot", auth.getName());
        assertTrue(auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_BOT".equals(a.getAuthority())));
    }

    @Test
    void numeroNaoVinculadoEhRecusado() throws Exception {
        Resultado r = executar("GET", "/api/entradas", CHAVE, "5561888888888");
        assertEquals(401, r.response().getStatus());
        assertTrue(r.response().getContentAsString().contains("nao_vinculado"));
    }

    // ------------------------------------------------------------------ denied

    @Test
    void rotasForaDaAllowlistSaoBloqueadas() throws Exception {
        String[][] bloqueadas = {
                {"PUT", "/api/entradas/1"}, {"DELETE", "/api/entradas/1"},
                {"GET", "/api/entradas/1"},
                {"PUT", "/api/saidas/1"}, {"DELETE", "/api/saidas/1"},
                {"GET", "/api/saidas/1"},
                {"PUT", "/api/orcamentos/moradia"}, {"DELETE", "/api/orcamentos/moradia"},
                {"POST", "/api/metas"}, {"PUT", "/api/metas/1"}, {"DELETE", "/api/metas/1"},
                {"POST", "/api/metas/1/aportes"}, {"DELETE", "/api/metas/1/aportes/2"},
                {"GET", "/api/recorrentes"}, {"POST", "/api/recorrentes"},
                {"PUT", "/api/recorrentes/1"}, {"DELETE", "/api/recorrentes/1"},
                {"POST", "/api/recorrentes/gerar"},
                {"POST", "/api/whatsapp/codigo"},
                {"GET", "/api/whatsapp/vinculos"}, {"DELETE", "/api/whatsapp/vinculos"},
                {"GET", "/api/export/transacoes.csv"},
                {"POST", "/api/import/transacoes"},
                {"GET", "/api/whatsapp/vincular"},
                {"DELETE", "/api/lancamentos/desfazer-ultimo"},
                {"POST", "/api/lancamentos/desfazer-ultimo/1"},
        };
        for (String[] rota : bloqueadas) {
            Resultado r = executar(rota[0], rota[1]);
            assertEquals(403, r.response().getStatus(),
                    "deveria bloquear " + rota[0] + " " + rota[1]);
            assertTrue(r.response().getContentAsString().contains("bot_sem_permissao"));
            assertTrue(!r.passou(), "chain não deveria rodar para " + rota[0] + " " + rota[1]);
        }
    }
}
