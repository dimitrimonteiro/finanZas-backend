package com.finanzas.finanzas.service;

import com.finanzas.finanzas.service.TransacaoCsvService.ResultadoAnalise;
import com.finanzas.finanzas.service.TransacaoCsvService.TransacaoCsv;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransacaoCsvServiceTest {

    private final TransacaoCsvService csv = new TransacaoCsvService();

    @Test
    void gerarComCabecalhoOrdenacaoEEscape() {
        String conteudo = csv.gerar(List.of(
                new TransacaoCsv(TipoLancamento.SAIDA, "Mercado, feira", "alimentacao",
                        new BigDecimal("50.9"), LocalDate.of(2026, 12, 15)),
                new TransacaoCsv(TipoLancamento.ENTRADA, "Salário \"dezembro\"", "salario",
                        new BigDecimal("5000"), LocalDate.of(2026, 12, 5))));

        assertEquals("tipo,descricao,categoria,valor,data\n"
                + "entrada,\"Salário \"\"dezembro\"\"\",salario,5000.00,2026-12-05\n"
                + "saida,\"Mercado, feira\",alimentacao,50.90,2026-12-15\n", conteudo);
    }

    @Test
    void gerarNeutralizaFormulaDePlanilha() {
        String conteudo = csv.gerar(List.of(
                new TransacaoCsv(TipoLancamento.SAIDA, "=2+2", "outros",
                        new BigDecimal("10"), LocalDate.of(2026, 12, 15))));
        assertTrue(conteudo.contains("'=2+2"));
    }

    @Test
    void roundTripExportImport() {
        List<TransacaoCsv> originais = List.of(
                new TransacaoCsv(TipoLancamento.ENTRADA, "Salário", "salario",
                        new BigDecimal("5000.00"), LocalDate.of(2026, 12, 5)),
                new TransacaoCsv(TipoLancamento.SAIDA, "=perigoso, com vírgula", "outros",
                        new BigDecimal("10.50"), LocalDate.of(2026, 12, 15)));
        ResultadoAnalise resultado = csv.analisar(csv.gerar(originais));
        assertEquals(List.of(), resultado.erros());
        assertEquals(originais.stream()
                        .sorted(java.util.Comparator.comparing(TransacaoCsv::data)).toList(),
                resultado.validas());
    }

    @Test
    void importarFormatoBrasileiroComPontoEVirgula() {
        ResultadoAnalise r = csv.analisar("""
                tipo;descricao;categoria;valor;data
                saida;Mercado;alimentacao;1.234,56;15/12/2026
                entrada;Freela;freelance;200,00;01/12/2026
                """);
        assertEquals(List.of(), r.erros());
        assertEquals(new BigDecimal("1234.56"), r.validas().get(0).valor());
        assertEquals(LocalDate.of(2026, 12, 15), r.validas().get(0).data());
        assertEquals(TipoLancamento.ENTRADA, r.validas().get(1).tipo());
    }

    @Test
    void linhasInvalidasSaoReportadasSemAbortar() {
        ResultadoAnalise r = csv.analisar("""
                tipo,descricao,categoria,valor,data
                saida,Mercado,alimentacao,50.00,2026-12-15
                saida,Quebrado,alimentacao,abc,2026-12-15
                transferencia,X,outros,10,2026-12-15
                saida,Meta,metas,10,2026-12-15
                entrada,Salario,alimentacao,10,2026-12-15
                saida,Data ruim,outros,10,2026-13-40
                saida,Negativo,outros,-5,2026-12-15
                """);
        // The "metas" row is valid (imports as outros); the rest are errors.
        assertEquals(2, r.validas().size());
        assertEquals(5, r.erros().size());
        assertEquals(3, r.erros().get(0).linha());
        assertTrue(r.erros().stream().anyMatch(e -> e.motivo().contains("categoria")));
    }

    @Test
    void categoriaVaziaViraOutrosEColunasReordenadas() {
        ResultadoAnalise r = csv.analisar("""
                data,valor,tipo
                2026-12-15,42.00,saida
                """);
        assertEquals(List.of(), r.erros());
        assertEquals("outros", r.validas().get(0).categoria());
    }

    @Test
    void dataInexistenteEhErroENaoEhAjustada() {
        // Regression: 31/02/2026 used to import silently as 2026-02-28.
        ResultadoAnalise r = csv.analisar("""
                tipo,descricao,categoria,valor,data
                saida,Mercado,alimentacao,50.90,31/02/2026
                saida,Mercado,alimentacao,50.90,5/1/26
                """);
        assertEquals(0, r.validas().size());
        assertEquals(2, r.erros().size());
    }

    @Test
    void valorEstritoSemArredondamento() {
        ResultadoAnalise r = csv.analisar("""
                tipo;descricao;categoria;valor;data
                saida;Mercado;alimentacao;1.200;2026-12-01
                saida;Mercado;alimentacao;50,999;2026-12-01
                saida;Mercado;alimentacao;1e3;2026-12-01
                """);
        // pt-BR thousands: 1.200 = 1200; 50,999 is rejected, not rounded to 51.
        assertEquals(1, r.validas().size());
        assertEquals(new BigDecimal("1200.00"), r.validas().get(0).valor());
        assertEquals(2, r.erros().size());
    }

    @Test
    void aporteExportadoReimportaComoOutros() {
        // Export writes categoria=metas for goal contributions; importing
        // that file back must preserve the amount instead of skipping it.
        String exportado = csv.gerar(List.of(new TransacaoCsv(
                TipoLancamento.SAIDA, "Aporte: Viagem", "metas",
                new BigDecimal("500.00"), LocalDate.of(2026, 12, 1))));
        ResultadoAnalise r = csv.analisar(exportado);
        assertEquals(List.of(), r.erros());
        assertEquals("outros", r.validas().get(0).categoria());
        assertEquals(new BigDecimal("500.00"), r.validas().get(0).valor());
    }

    @Test
    void formulaComEspacosELiteralComAspaRoundTrip() {
        List<TransacaoCsv> originais = List.of(
                new TransacaoCsv(TipoLancamento.SAIDA, " =2+5", "outros",
                        new BigDecimal("10.00"), LocalDate.of(2026, 12, 1)),
                new TransacaoCsv(TipoLancamento.SAIDA, "'=literal", "outros",
                        new BigDecimal("10.00"), LocalDate.of(2026, 12, 2)));
        String conteudo = csv.gerar(originais);
        assertTrue(conteudo.contains("' =2+5"));
        ResultadoAnalise r = csv.analisar(conteudo);
        assertEquals(List.of(), r.erros());
        assertEquals(originais, r.validas());
    }

    @Test
    void arquivoVazioOuSemCabecalho() {
        assertThrows(IllegalArgumentException.class, () -> csv.analisar(""));
        assertThrows(IllegalArgumentException.class, () -> csv.analisar("a,b,c\n1,2,3\n"));
    }

    @Test
    void aspasNaoFechadas() {
        assertThrows(IllegalArgumentException.class, () -> csv.analisar(
                "tipo,descricao,categoria,valor,data\nsaida,\"aberto,outros,10,2026-12-15\n"));
    }
}
