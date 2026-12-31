package br.com.gmontinny.inteligencia;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.ia.AgentePatrimonialService;
import br.com.gmontinny.application.ia.AiProviderPort;
import br.com.gmontinny.application.ia.NormativoRagService;
import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import br.com.gmontinny.application.inteligencia.RadarAnomaliasService;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.application.storage.ArquivoStoragePort;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.catalogo.Fornecedor;
import br.com.gmontinny.domain.catalogo.Local;
import br.com.gmontinny.domain.catalogo.Material;
import br.com.gmontinny.domain.patrimonio.*;
import br.com.gmontinny.infrastructure.audit.AiAuditEvent;
import br.com.gmontinny.infrastructure.audit.AiAuditRepository;
import br.com.gmontinny.infrastructure.ia.AiProviderRegistry;
import br.com.gmontinny.infrastructure.ia.DisabledAiAdapter;
import br.com.gmontinny.infrastructure.integracao.mt.AplicMtPreValidador;
import br.com.gmontinny.infrastructure.inteligencia.NoOpGrafoAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class Fase18InteligenciaTests {

    @Test
    @DisplayName("AiProviderRegistry seleciona corretamente ollama, gemini ou disabled")
    void selecaoDeProvedorPlugavel() {
        var ollama = mock(AiProviderPort.class);
        var gemini = mock(AiProviderPort.class);
        var disabled = new DisabledAiAdapter();
        when(ollama.providerName()).thenReturn("ollama");
        when(gemini.providerName()).thenReturn("gemini");

        assertEquals("ollama", new AiProviderRegistry("ollama", ollama, gemini, disabled).activeProvider().providerName());
        assertEquals("gemini", new AiProviderRegistry("GEMINI", ollama, gemini, disabled).activeProvider().providerName());
        assertEquals("disabled", new AiProviderRegistry("disabled", ollama, gemini, disabled).activeProvider().providerName());
        assertEquals("disabled", new AiProviderRegistry("", ollama, gemini, disabled).activeProvider().providerName());
    }

    @Test
    @DisplayName("Mascaramento LGPD sanitiza CPFs antes de enviar prompts ao provedor de IA")
    void mascaraCpfAntesDoLlm() {
        String entrada = "Verificar termos do servidor CPF 123.456.789-01 e 98765432100 na SEPLAG.";
        String mascarado = AgentePatrimonialService.mascararPii(entrada);
        assertFalse(mascarado.contains("123.456.789-01"));
        assertFalse(mascarado.contains("98765432100"));
        assertTrue(mascarado.contains("***.456.789-**"));
        assertTrue(mascarado.contains("***.654.321-**"));
    }

    @Test
    @DisplayName("RadarAnomaliasService detecta baixa precoce, ciclo de transferência, trânsito expirado, GPS > 500m, outlier e inventário")
    void radarCgeDetectaTrilhasDeterministicas() {
        var patStore = mock(PatrimonioStore.class);
        var catStore = mock(CatalogoStore.class);
        var idStore = mock(IdentityStore.class);

        var coordLocal = new CoordenadaGeografica(-15.5989, -56.0949); // Cuiabá
        var coordBemLonge = new CoordenadaGeografica(-15.6200, -56.1100); // > 2 km distante

        var bem1 = new BemPatrimonial("PAT-001", 0, "SN1", BemPatrimonial.Situacao.ATIVO, true, null, null,
                10L, 1L, 100L, 1L, coordBemLonge, 1L, "1.2.3.1.1.02.01",
                BemPatrimonial.TipoIncorporacao.COMPRA, LocalDate.now().minusDays(30),
                "NE-1", "NF-1", "PROC-1", BemPatrimonial.EstadoConservacao.BOM, true);
        var bem2 = new BemPatrimonial("PAT-002", 0, "SN2", BemPatrimonial.Situacao.ATIVO, false, null, null,
                10L, 1L, 100L, 1L, coordLocal, 1L, "1.2.3.1.1.02.01",
                BemPatrimonial.TipoIncorporacao.COMPRA, LocalDate.now().minusDays(200),
                "NE-2", "NF-2", "PROC-2", BemPatrimonial.EstadoConservacao.OTIMO, true);
        var bem3 = new BemPatrimonial("PAT-003", 0, "SN3", BemPatrimonial.Situacao.ATIVO, false, null, null,
                10L, 1L, 100L, 1L, coordLocal, 1L, "1.2.3.1.1.02.01",
                BemPatrimonial.TipoIncorporacao.COMPRA, LocalDate.now().minusDays(200),
                "NE-3", "NF-3", "PROC-3", BemPatrimonial.EstadoConservacao.OTIMO, true);

        when(patStore.findAllBens()).thenReturn(List.of(bem1, bem2, bem3));
        when(catStore.findAllLocais()).thenReturn(List.of(
                new Local(1L, 0, "Sede SEPLAG", 1L, coordLocal),
                new Local(2L, 0, "Almoxarifado", 1L, coordLocal),
                new Local(3L, 0, "Anexo II", 1L, coordLocal)
        ));
        when(catStore.findAllFornecedores()).thenReturn(List.of(
                new Fornecedor(100L, 0, "Fornecedor Alpha Ltda", "Alpha", "11222333000181",
                        "a@b.com", null, null, null, "Rua A", "Centro")));
        when(catStore.findAllMateriais()).thenReturn(List.of(new Material(10L, 0, "Notebook Corporativo", 1L)));
        when(idStore.findAllUsers()).thenReturn(List.of());

        // Parâmetros: bem1 = R$ 30.000 (outlier > 2x média ~12.666), bem2 = R$ 4.000, bem3 = R$ 4.000
        when(patStore.findAllParametrosDepreciacao()).thenReturn(List.of(
                new ParametroDepreciacao(1L, 0, "PAT-001", new BigDecimal("30000.00"), new BigDecimal("3000.00"), 60, YearMonth.now()),
                new ParametroDepreciacao(2L, 0, "PAT-002", new BigDecimal("4000.00"), new BigDecimal("400.00"), 60, YearMonth.now()),
                new ParametroDepreciacao(3L, 0, "PAT-003", new BigDecimal("4000.00"), new BigDecimal("400.00"), 60, YearMonth.now())
        ));

        // Baixa precoce do PAT-001 (30 dias de uso)
        when(patStore.findAllBaixas()).thenReturn(List.of(
                new Baixa(1L, 0, "PAT-001", LocalDate.now(), LocalTime.NOON, "u-1",
                        Baixa.Modalidade.INUTILIZACAO, "PROC-BX", "LAUDO-1", new BigDecimal("29500.00"))
        ));

        // Ciclo 1 -> 2 -> 3 -> 1 para PAT-002 + transferência EM_TRANSITO > 30 dias
        when(patStore.findAllTransferencias()).thenReturn(List.of(
                new Transferencia(1L, 0, "PAT-002", 1L, 2L, null, null, LocalDate.now().minusDays(50), "u-1", null, Transferencia.Situacao.RECEBIDA),
                new Transferencia(2L, 0, "PAT-002", 2L, 3L, null, null, LocalDate.now().minusDays(45), "u-1", null, Transferencia.Situacao.RECEBIDA),
                new Transferencia(3L, 0, "PAT-002", 3L, 1L, null, null, LocalDate.now().minusDays(40), "u-1", null, Transferencia.Situacao.EM_TRANSITO)
        ));

        // Imóvel com divergência área > 10%
        when(patStore.findAllImoveis()).thenReturn(List.of(
                new BemImovel("PAT-003", 0, BemImovel.TipoImovel.EDIFICACAO, "MAT-1", "1º Ofício", "Cuiabá",
                        null, null, null, BemImovel.SituacaoFundiaria.REGULARIZADO, "Av. Historiador", "5103403",
                        new BigDecimal("1000.00"), new BigDecimal("400.00"), new BigDecimal("700.00"), null)
        ));
        when(patStore.findSobreposicoesImovel("PAT-003")).thenReturn(List.of());

        // Inventários recorrentemente NAO_LOCALIZADO em 2025 e 2026
        var inv1 = new InventarioAnual(1L, 0, 1L, 2025, "PORT-2025", InventarioAnual.Situacao.ENCERRADO, LocalDate.of(2025, 11, 1), LocalDate.of(2025, 12, 1));
        var inv2 = new InventarioAnual(2L, 0, 1L, 2026, "PORT-2026", InventarioAnual.Situacao.EM_ANDAMENTO, LocalDate.of(2026, 11, 1), null);
        when(patStore.findAllInventarios()).thenReturn(List.of(inv1, inv2));
        when(patStore.findItensByInventario(1L)).thenReturn(List.of(
                new InventarioAnual.ItemInventario(1L, 1L, "PAT-003", InventarioAnual.ResultadoItem.NAO_LOCALIZADO, "Ausente")));
        when(patStore.findItensByInventario(2L)).thenReturn(List.of(
                new InventarioAnual.ItemInventario(2L, 2L, "PAT-003", InventarioAnual.ResultadoItem.NAO_LOCALIZADO, "Ainda ausente")));

        var radar = new RadarAnomaliasService(patStore, catStore, idStore, new NoOpGrafoAdapter());
        var alertas = radar.detectarAlertas(null, null, null);

        var ids = alertas.stream().map(RadarAnomaliasService.AlertaAnomalia::id).toList();
        assertTrue(ids.contains("BAIXA-PRECOCE-PAT-001"), "Deve detectar baixa precoce");
        assertTrue(ids.contains("CICLO-TRANSF-PAT-002"), "Deve detectar ciclo de transferências");
        assertTrue(ids.contains("TRANSITO-EXPIRADO-3"), "Deve detectar transferência EM_TRANSITO > 30 dias");
        assertTrue(ids.contains("GEO-DIVERGENCIA-PAT-001"), "Deve detectar divergência espacial > 500m");
        assertTrue(ids.contains("PRECO-OUTLIER-PAT-001"), "Deve detectar outlier de preço > 2x média");
        assertTrue(ids.contains("IMOVEL-AREA-DIV-PAT-003"), "Deve detectar divergência de área > 10%");
        assertTrue(ids.contains("INV-NAO-LOCALIZADO-PAT-003"), "Deve detectar bem recorrentemente não localizado");
    }

    @Test
    @DisplayName("AgentePatrimonialService respeita Human-in-the-Loop, audita em ai_audit_events, classifica PCASP e extrai NF do Silo")
    void agenteHumanInTheLoopAuditoriaEExtracao() {
        var aiMock = mock(AiProviderPort.class);
        when(aiMock.providerName()).thenReturn("gemini");
        when(aiMock.modelName()).thenReturn("gemini-2.5-pro");
        when(aiMock.isAvailable()).thenReturn(true);
        when(aiMock.chat(any())).thenReturn(new AiProviderPort.AiChatResponse("gemini", "gemini-2.5-pro", "Resposta fundamentada NBC TSP 07.", 120, false));
        when(aiMock.extractDocument(any(), any(), any(), any())).thenReturn(
                new AiProviderPort.AiChatResponse("gemini", "gemini-2.5-flash", "{\"numeroNotaFiscal\":\"NF-9988\"}", 80, false));

        var registry = new AiProviderRegistry("gemini", aiMock, aiMock, new DisabledAiAdapter());
        var patStore = mock(PatrimonioStore.class);
        var radar = mock(RadarAnomaliasService.class);
        var grafo = new NoOpGrafoAdapter();
        var aplic = mock(AplicMtPreValidador.class);
        var rag = new NormativoRagService();
        var storage = mock(ArquivoStoragePort.class);
        var auditRepo = mock(AiAuditRepository.class);

        when(patStore.findAllBens()).thenReturn(List.of());
        when(radar.detectarAlertas(any(), any(), any())).thenReturn(List.of());

        var service = new AgentePatrimonialService(registry, patStore, radar, grafo, aplic, rag, storage, auditRepo, null, 5);

        // 1. Chat com CPF deve mascarar antes do LLM e gravar auditoria sem nenhuma mutação em PatrimonioStore
        var chatRes = service.chat("Analise a depreciação do servidor 123.456.789-01 segundo NBC TSP 07", null, null, "user-1");
        assertEquals("gemini", chatRes.provider());
        assertTrue(chatRes.avisoGovernanca().contains("REVISÃO"));
        assertFalse(chatRes.referenciasNormativas().isEmpty());

        ArgumentCaptor<AiProviderPort.AiChatRequest> reqCaptor = ArgumentCaptor.forClass(AiProviderPort.AiChatRequest.class);
        verify(aiMock).chat(reqCaptor.capture());
        assertFalse(reqCaptor.getValue().userPrompt().contains("123.456.789-01"), "CPF não pode vazar para o LLM");
        assertTrue(reqCaptor.getValue().userPrompt().contains("***.456.789-**"));

        // Garante Human-in-the-Loop: zero chamadas de escrita no PatrimonioStore
        verify(patStore, never()).saveBem(any());
        verify(patStore, never()).saveBaixa(any());
        verify(patStore, never()).saveTransferencia(any());
        verify(auditRepo, times(1)).save(any(AiAuditEvent.class));

        // 2. Classificação PCASP
        var pcasp = service.classificarPcasp("Notebook Dell Latitude 5440 i7", "Bens Móveis", "user-1");
        assertEquals("1.2.3.1.1.02.01", pcasp.contaPcaspSugerida());
        assertEquals(60, pcasp.vidaUtilMesesSugerida());
        assertTrue(pcasp.depreciavel());

        var terreno = service.classificarPcasp("Terreno urbano sem edificações", "Imóvel", "user-1");
        assertEquals("1.2.3.2.1.01.02", terreno.contaPcaspSugerida());
        assertFalse(terreno.depreciavel());

        // 3. Extração NF-e a partir de anexo no Silo
        var anexo = new BemAnexo(77L, 0, "PAT-001", BemAnexo.TipoAnexo.NOTA_FISCAL, "Nota fiscal compra",
                "bens/PAT-001/nf.pdf", "nf.pdf", "application/pdf", 500L, "a".repeat(64), "user-1", Instant.now());
        when(patStore.findAnexo(77L)).thenReturn(Optional.of(anexo));
        when(storage.getObject("bens/PAT-001/nf.pdf")).thenReturn(Optional.of(
                new ArquivoStoragePort.StoredObject("PDF-MOCK".getBytes(), "application/pdf", 8L, "etag-1")));
        var nf = service.extrairNotaFiscal(null, null, 77L, "user-1");
        assertTrue(nf.dadosExtraidosJson().contains("NF-9988"));
        assertEquals(77L, nf.anexoId());

        // 4. Minuta formal
        var minuta = service.gerarMinuta(AgentePatrimonialService.TipoMinuta.PARECER_BAIXA, "PAT-001", "Equipamento irrecuperável", "user-1");
        assertEquals("PARECER_BAIXA", minuta.tipo());
        assertTrue(minuta.avisoGovernanca().contains("REVISÃO"));

        // 5. Rate Limit dedicado de IA (limite=5; já foram 5 chamadas para user-1 -> 6ª deve lançar 429)
        assertThrows(AgentePatrimonialService.AiRateLimitExceededException.class,
                () -> service.chat("6ª chamada excede cota", null, null, "user-1"));
    }
}
