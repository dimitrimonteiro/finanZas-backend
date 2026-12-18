package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.TipoLancamento;
import com.finanzas.finanzas.service.TransacaoCsvService;
import com.finanzas.finanzas.service.TransacaoCsvService.ErroLinha;
import com.finanzas.finanzas.service.TransacaoCsvService.ResultadoAnalise;
import com.finanzas.finanzas.service.TransacaoCsvService.TransacaoCsv;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * CSV portability endpoints (web JWT only — the bot allowlist deliberately
 * excludes them):
 * <ul>
 *   <li>{@code GET /api/export/transacoes.csv} — all of the current user's
 *       income and expenses as a downloadable CSV (LGPD portability).</li>
 *   <li>{@code POST /api/import/transacoes} — multipart upload
 *       ({@code file} part) in the same format; valid rows are imported for
 *       the current user, invalid rows are skipped and reported.</li>
 * </ul>
 */
@RestController
public class TransacaoCsvController {

    private static final long TAMANHO_MAX_BYTES = 2L * 1024 * 1024;
    private static final int MAX_ERROS_REPORTADOS = 50;

    private final EntradaRepository entradaRepository;
    private final SaidaRepository saidaRepository;
    private final TransacaoCsvService csvService;

    public TransacaoCsvController(EntradaRepository entradaRepository,
                                  SaidaRepository saidaRepository,
                                  TransacaoCsvService csvService) {
        this.entradaRepository = entradaRepository;
        this.saidaRepository = saidaRepository;
        this.csvService = csvService;
    }

    public record ImportacaoResponse(int importadas, int ignoradas, List<ErroLinha> erros) {}

    @GetMapping(value = "/api/export/transacoes.csv", produces = "text/csv")
    public ResponseEntity<byte[]> exportar() {
        String userId = UsuarioAtual.uid();
        List<TransacaoCsv> transacoes = new ArrayList<>();
        entradaRepository.findByUserId(userId).forEach(e -> transacoes.add(new TransacaoCsv(
                TipoLancamento.ENTRADA, e.getDescricao(), e.getCategoria(), e.getValor(), e.getData())));
        saidaRepository.findByUserId(userId).forEach(s -> transacoes.add(new TransacaoCsv(
                TipoLancamento.SAIDA, s.getDescricao(), s.getCategoria(), s.getValor(), s.getData())));

        // BOM so Excel detects UTF-8 and renders accents correctly.
        byte[] corpo = ("\uFEFF" + csvService.gerar(transacoes)).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"finanzas-transacoes.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(corpo);
    }

    // Transactional: entradas and saidas land together or not at all, so a
    // failure mid-import cannot leave a half-imported file that a retry
    // would then duplicate.
    @Transactional
    @PostMapping(value = "/api/import/transacoes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportacaoResponse importar(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "arquivo", required = false) MultipartFile arquivo) {

        String userId = UsuarioAtual.uid();
        MultipartFile upload = file != null ? file : arquivo;
        if (upload == null || upload.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Envie o arquivo CSV no campo \"file\".");
        }
        if (upload.getSize() > TAMANHO_MAX_BYTES) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Arquivo excede o limite de 2 MB.");
        }

        ResultadoAnalise resultado;
        try {
            resultado = csvService.analisar(new String(upload.getBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não foi possível ler o arquivo.");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        List<Entrada> entradas = new ArrayList<>();
        List<Saida> saidas = new ArrayList<>();
        for (TransacaoCsv t : resultado.validas()) {
            // Ownership is always the authenticated user, never the file.
            if (t.tipo() == TipoLancamento.ENTRADA) {
                Entrada entrada = new Entrada();
                entrada.setDescricao(t.descricao());
                entrada.setCategoria(t.categoria());
                entrada.setSalario("salario".equals(t.categoria()));
                entrada.setValor(t.valor());
                entrada.setData(t.data());
                entrada.setUserId(userId);
                entradas.add(entrada);
            } else {
                Saida saida = new Saida();
                saida.setDescricao(t.descricao());
                saida.setCategoria(t.categoria());
                saida.setTipo("variável");
                saida.setValor(t.valor());
                saida.setData(t.data());
                saida.setUserId(userId);
                saidas.add(saida);
            }
        }
        entradaRepository.saveAll(entradas);
        saidaRepository.saveAll(saidas);

        List<ErroLinha> erros = resultado.erros().size() > MAX_ERROS_REPORTADOS
                ? resultado.erros().subList(0, MAX_ERROS_REPORTADOS)
                : resultado.erros();
        return new ImportacaoResponse(
                resultado.validas().size(), resultado.erros().size(), erros);
    }
}
