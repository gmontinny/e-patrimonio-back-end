package br.com.gmontinny.it;

import br.com.gmontinny.application.patrimonio.AjusteValorContabilService;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.application.relatorio.FormatoRelatorio;
import br.com.gmontinny.application.relatorio.RelatorioService;
import br.com.gmontinny.domain.patrimonio.AjusteValorContabil;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.Ente;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

class AjusteValorContabilIT extends AbstractIntegrationTest {

    @Autowired
    PatrimonioService patrimonioService;

    @Autowired
    AjusteValorContabilService ajusteService;

    @Autowired
    RelatorioService relatorioService;

    @Test
    @DisplayName("Impairment e Reavaliação aplicam recálculo prospectivo (NBC TSP 07) preservando histórico passado")
    void recalculoProspectivoPreservaHistoricoPassado() {
        var ente = patrimonioService.criarEnte("Estado MT Ajuste", "MT", "5103404",
                Ente.Esfera.ESTADUAL, "03.507.415/0002-25");
        var ug = patrimonioService.criarUnidadeGestora(ente.getId(), "UG-AJ-01", "UG Ajuste");

        String bemId = "PAT-AJUSTE-001";
        patrimonioService.cadastrarBemCompleto(bemId, "SN-AJ-001", BemPatrimonial.Situacao.ATIVO,
                "Equipamento sujeito a impairment", null,
                materialId, modeloId, fornecedorId, localId, null,
                ug.getId(), "1.2.3.1.1.01.02", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.of(2026, 1, 1), "2026NE100", "NF-100", "PROC-100",
                BemPatrimonial.EstadoConservacao.BOM, null, true);

        // Aquisição 10.000, residual 0, 10 meses -> 1.000/mês
        patrimonioService.configurarDepreciacao(bemId,
                new BigDecimal("10000.00"), BigDecimal.ZERO, 10, YearMonth.of(2026, 1));
        var lJan = patrimonioService.apurarDepreciacao(bemId, YearMonth.of(2026, 1));
        var lFev = patrimonioService.apurarDepreciacao(bemId, YearMonth.of(2026, 2));
        assertEquals(0, new BigDecimal("8000.00").compareTo(lFev.getValorContabilLiquido()));

        // Impairment em 2026-03-01 reduz valor líquido de 8.000 para 4.000 (8 meses restantes -> 500/mês)
        var imp = ajusteService.registrarAjuste(bemId, AjusteValorContabil.Tipo.IMPAIRMENT,
                LocalDate.of(2026, 3, 1), new BigDecimal("4000.00"),
                null, null, "PROC-IMP-01", "Laudo Impairment 01/2026",
                "Eng. Maria — CREA-MT 9999", "user-uuid");
        assertEquals(0, new BigDecimal("8000.00").compareTo(imp.getValorContabilAnterior()));
        assertEquals(0, new BigDecimal("-4000.00").compareTo(imp.getDiferenca()));

        // Apuração de Março usa a nova cota prospectiva (4.000 / 8 = 500,00)
        var lMar = patrimonioService.apurarDepreciacao(bemId, YearMonth.of(2026, 3));
        assertEquals(0, new BigDecimal("500.00").compareTo(lMar.getValorDepreciadoPeriodo()));
        assertEquals(0, new BigDecimal("3500.00").compareTo(lMar.getValorContabilLiquido()));

        // Histórico passado (Jan e Fev) permanece 100% intacto!
        var hist = patrimonioService.historicoDepreciacao(bemId);
        assertEquals(3, hist.size());
        assertEquals(0, lJan.getValorDepreciadoPeriodo().compareTo(hist.get(0).getValorDepreciadoPeriodo()));
        assertEquals(0, lFev.getValorContabilLiquido().compareTo(hist.get(1).getValorContabilLiquido()));

        // Demonstrativo PCASP em PDF renderiza incluindo coluna de Reavaliação/Impairment
        var pdf = relatorioService.gerarDepreciacaoPcasp(ug.getId(), "2026-03", FormatoRelatorio.PDF, "user-uuid");
        assertEquals("%PDF-", new String(pdf.conteudo(), 0, 5, StandardCharsets.US_ASCII));
    }
}
