package br.com.gmontinny.relatorio;

import br.com.gmontinny.application.relatorio.FormatoRelatorio;
import br.com.gmontinny.application.relatorio.RelatorioDtos.*;
import br.com.gmontinny.infrastructure.relatorio.JasperRelatorioRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class RelatorioJasperTests {

    private static JasperRelatorioRenderer renderer;

    @BeforeAll
    static void setUp() {
        System.setProperty("java.awt.headless", "true");
        renderer = new JasperRelatorioRenderer();
    }

    private static Map<String, Object> baseParams(String titulo) {
        Map<String, Object> p = new HashMap<>();
        p.put("ENTE_NOME", "GOVERNO DO ESTADO DE MATO GROSSO (MT)");
        p.put("UG_NOME", "UG 101001 — Secretaria de Estado de Planejamento e Gestão");
        p.put("SECRETARIA_NOME", "Secretaria de Estado de Planejamento e Gestão (SEPLAG)");
        p.put("TITULO_RELATORIO", titulo);
        p.put("SUBTITULO_RELATORIO", "Teste automatizado de renderização JasperReports 7.1.1 no Java 25");
        p.put("FILTROS_RESUMO", "UG=1 | Exercício=2026");
        p.put("USUARIO_EMISSOR", "Administrador Padrão (CPF: 00000000000)");
        p.put("DATA_HORA_EMISSAO", "28/12/2026 16:00:00");
        p.put("CODIGO_VERIFICACAO", "A1B2C3D4E5F6");
        return p;
    }

    private static void assertValidPdf(byte[] bytes, String template) {
        assertNotNull(bytes, "PDF nulo para " + template);
        assertTrue(bytes.length > 1000, "PDF muito pequeno para " + template + ": " + bytes.length + " bytes");
        String magic = new String(bytes, 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", magic, "Assinatura PDF inválida para " + template);
    }

    private static void assertValidXlsx(byte[] bytes, String template) {
        assertNotNull(bytes, "XLSX nulo para " + template);
        assertTrue(bytes.length > 1000, "XLSX muito pequeno para " + template + ": " + bytes.length + " bytes");
        assertEquals('P', (char) bytes[0], "Assinatura ZIP/XLSX inválida para " + template);
        assertEquals('K', (char) bytes[1], "Assinatura ZIP/XLSX inválida para " + template);
    }

    @Test
    @DisplayName("Renderiza todos os 11 templates em PDF e XLSX com dados preenchidos")
    void renderTodosOsTemplatesComDados() {
        var patRows = List.of(
                new PatrimonioRow("PAT-2026-0001", "SN-001", "ATIVO", "ATIVO", "1.2.3.1.1.01.02",
                        "Notebook Corporativo 14\"", "Microcomputadores", "Equipamentos de TI",
                        "Dell", "Latitude 5450", "Fornecedor Exemplo LTDA",
                        "SEPLAG", "Coordenadoria de TI", "Sala 101", "BOM",
                        new BigDecimal("6500.00"), "Em uso regular"),
                new PatrimonioRow("PAT-2026-0002", "SN-002", "EM_MANUTENCAO", "ATIVO", "1.2.3.1.1.01.02",
                        "Monitor LED 24\"", "Periféricos", "Equipamentos de TI",
                        "LG", "24MK430H", "Fornecedor Exemplo LTDA",
                        "SEPLAG", "Coordenadoria de TI", "Sala 102", "REGULAR",
                        new BigDecimal("980.50"), "Aguardando fonte")
        );
        assertBoth("patrimonio-analitico", baseParams("Patrimônio Analítico"), patRows);
        assertBoth("patrimonio-simplificado", baseParams("Patrimônio Simplificado"), patRows);

        var patSint = List.of(
                new PatrimonioSinteticoRow("SEPLAG / Coordenadoria de TI", 12, 1, 13, new BigDecimal("48500.00")),
                new PatrimonioSinteticoRow("SEFAZ / Protocolo", 8, 0, 8, new BigDecimal("19200.00"))
        );
        assertBoth("patrimonio-sintetico", baseParams("Patrimônio Sintético"), patSint);

        var transfRows = List.of(
                new TransferenciaRow(10L, "PAT-2026-0001", "Notebook Corporativo 14\"",
                        "Sala 101", "Sala 205", "28/12/2026", "RECEBIDA",
                        "Remanejamento de equipe", "Administrador", "-15.56920, -56.07310")
        );
        assertBoth("transferencia-analitico", baseParams("Transferências Analítico"), transfRows);

        var termoTransfParams = baseParams("Termo de Transferência");
        termoTransfParams.put("SETOR_ORIGEM", "Coordenadoria de TI");
        termoTransfParams.put("SETOR_DESTINO", "Gerência de Contratos");
        termoTransfParams.put("SERIAL_BEM", "SN-001");
        assertBoth("termo-transferencia", termoTransfParams, transfRows);

        var transfSint = List.of(
                new TransferenciaSinteticoRow("Sala 205", 1, 4, 0, 5),
                new TransferenciaSinteticoRow("Almoxarifado Central", 0, 2, 1, 3)
        );
        assertBoth("transferencia-sintetico", baseParams("Transferências Sintético"), transfSint);

        var baixaRows = List.of(
                new BaixaRow(5L, "PAT-2020-0099", "Impressora Laser Antiga", "20/12/2026", "14:30",
                        "INUTILIZACAO", "PROC-2026/00912", "Ata Comissão nº 12/2026",
                        new BigDecimal("150.00"), "Administrador")
        );
        assertBoth("baixa-analitico", baseParams("Baixas Analítico"), baixaRows);

        var baixaSint = List.of(
                new BaixaSinteticoRow("INUTILIZACAO", 3, new BigDecimal("450.00")),
                new BaixaSinteticoRow("DOACAO", 2, new BigDecimal("1200.00"))
        );
        assertBoth("baixa-sintetico", baseParams("Baixas Sintético"), baixaSint);

        var termoRespRows = List.of(
                new TermoResponsabilidadeRow("PAT-2026-0001", "SN-001", "Notebook Corporativo 14\"",
                        "Dell / Latitude 5450", "Sala 101", "Coordenadoria de TI", "SEPLAG",
                        "BOM", new BigDecimal("6500.00"), "João da Silva", "12345678901",
                        "28/12/2026", "ATIVO")
        );
        assertBoth("termo-responsabilidade", baseParams("Termo de Responsabilidade"), termoRespRows);

        var depRows = List.of(
                new DepreciacaoPcaspRow("1.2.3.1.1.01.02", 25,
                        new BigDecimal("125000.00"), new BigDecimal("2083.33"),
                        new BigDecimal("25000.00"), new BigDecimal("100000.00")),
                new DepreciacaoPcaspRow("1.2.3.1.1.03.03", 40,
                        new BigDecimal("80000.00"), new BigDecimal("666.67"),
                        new BigDecimal("16000.00"), new BigDecimal("64000.00"))
        );
        var depParams = baseParams("Demonstrativo de Depreciação PCASP");
        depParams.put("COMPETENCIA_REF", "2026-12");
        assertBoth("depreciacao-pcasp", depParams, depRows);

        var invRows = List.of(
                new InventarioItemRow("PAT-2026-0001", "Notebook Corporativo 14\"", "Sala 101",
                        "ATIVO", "ENCONTRADO", "Conferido via etiqueta"),
                new InventarioItemRow("PAT-2026-0002", "Monitor LED 24\"", "Sala 102",
                        "EM_MANUTENCAO", "NAO_LOCALIZADO", "Em assistência técnica externa")
        );
        var invParams = baseParams("Relatório Conclusivo de Inventário");
        invParams.put("INV_PORTARIA", "Portaria SEPLAG nº 42/2026");
        invParams.put("INV_EXERCICIO", "2026");
        invParams.put("INV_SITUACAO", "CONCLUIDO");
        invParams.put("INV_PERIODO", "01/11/2026 a 20/12/2026");
        invParams.put("INV_TOTAL", 2);
        invParams.put("INV_ENCONTRADOS", 1);
        invParams.put("INV_NAO_LOCALIZADOS", 1);
        invParams.put("INV_DIVERGENCIAS", 0);
        assertBoth("inventario-conclusivo", invParams, invRows);

        var imovelRows = List.of(
                new ImovelRow("IMV-2026-0001", "TERRENO", "MAT-45.890", "Cuiabá/MT",
                        "REGULARIZADO", "Av. Historiador Rubens de Mendonça, CPA, Cuiabá-MT",
                        new BigDecimal("4500.00"), BigDecimal.ZERO,
                        new BigDecimal("4512.35"), new BigDecimal("1850000.00"))
        );
        assertBoth("imoveis-analitico", baseParams("Bens Imóveis Analítico"), imovelRows);
    }

    @ParameterizedTest(name = "Template {0} com coleção vazia gera PDF e XLSX sem NPE")
    @ValueSource(strings = {
            "patrimonio-analitico",
            "patrimonio-sintetico",
            "patrimonio-simplificado",
            "transferencia-analitico",
            "transferencia-sintetico",
            "termo-transferencia",
            "baixa-analitico",
            "baixa-sintetico",
            "termo-responsabilidade",
            "depreciacao-pcasp",
            "inventario-conclusivo",
            "imoveis-analitico"
    })
    void renderTodosOsTemplatesComListaVazia(String template) {
        Map<String, Object> params = baseParams("Relatório Vazio — " + template);
        assertBoth(template, params, List.of());
    }

    @Test
    @DisplayName("FormatoRelatorio valida valores suportados")
    void formatoRelatorioValidacao() {
        assertEquals(FormatoRelatorio.PDF, FormatoRelatorio.fromString(null));
        assertEquals(FormatoRelatorio.PDF, FormatoRelatorio.fromString("pdf"));
        assertEquals(FormatoRelatorio.XLSX, FormatoRelatorio.fromString("xlsx"));
        assertThrows(IllegalArgumentException.class, () -> FormatoRelatorio.fromString("docx"));
    }

    private void assertBoth(String template, Map<String, Object> params, Collection<?> rows) {
        byte[] pdf = renderer.render(template, params, rows, FormatoRelatorio.PDF);
        assertValidPdf(pdf, template);

        byte[] xlsx = renderer.render(template, params, rows, FormatoRelatorio.XLSX);
        assertValidXlsx(xlsx, template);
    }
}
