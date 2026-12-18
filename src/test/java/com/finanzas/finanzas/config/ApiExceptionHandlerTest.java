package com.finanzas.finanzas.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    private void assertErro(ResponseEntity<Map<String, Object>> resposta,
                            HttpStatus status, String trecho) {
        assertEquals(status, resposta.getStatusCode());
        assertEquals(status.value(), resposta.getBody().get("status"));
        assertTrue(String.valueOf(resposta.getBody().get("erro")).contains(trecho),
                String.valueOf(resposta.getBody()));
    }

    @Test
    void parametroComTipoInvalidoVira400EmPortugues() {
        // e.g. GET /api/entradas/abc — used to fall through to Spring's
        // default English error body.
        assertErro(handler.parametroInvalido(new MethodArgumentTypeMismatchException(
                        "abc", Long.class, "id", null, new NumberFormatException())),
                HttpStatus.BAD_REQUEST, "Parâmetro inválido: id");
    }

    @Test
    void rotaDesconhecidaEMetodoErrado() {
        assertErro(handler.naoEncontrado(new NoResourceFoundException(HttpMethod.GET, "/api/x")),
                HttpStatus.NOT_FOUND, "não encontrado");
        assertErro(handler.metodoNaoSuportado(new HttpRequestMethodNotSupportedException("PATCH")),
                HttpStatus.METHOD_NOT_ALLOWED, "Método não permitido");
    }

    @Test
    void uploadAcimaDoLimiteVira413() {
        assertErro(handler.arquivoMuitoGrande(new MaxUploadSizeExceededException(2_097_152)),
                HttpStatus.PAYLOAD_TOO_LARGE, "2 MB");
    }

    @Test
    void erroInesperadoNaoVazaDetalhe() {
        ResponseEntity<Map<String, Object>> r =
                handler.inesperado(new RuntimeException("segredo interno"));
        assertErro(r, HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno");
        assertTrue(!String.valueOf(r.getBody()).contains("segredo"));
    }

    @Test
    void responseStatusMantemMensagemEAdicionaStatus() {
        assertErro(handler.status(new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Entrada não encontrada.")),
                HttpStatus.NOT_FOUND, "Entrada não encontrada.");
    }
}
