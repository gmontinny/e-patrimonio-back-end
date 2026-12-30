package br.com.gmontinny.storage;

import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.integracao.IntegracaoStore;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.application.storage.DossiePdfService;
import br.com.gmontinny.application.storage.MidiaService;
import br.com.gmontinny.application.storage.MidiaValidator;
import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.MapeamentoDominioTce;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.infrastructure.integracao.mt.AplicMtExporter;
import br.com.gmontinny.infrastructure.storage.InMemoryArquivoStorageAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class MidiaStorageTests {

    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    private static final byte[] VALID_WEBP = "RIFF\u0024\u0000\u0000\u0000WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] VALID_PDF = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    private PatrimonioStore patrimonioStore;
    private IdentityStore identityStore;
    private InMemoryArquivoStorageAdapter storage;
    private MidiaService midiaService;

    @BeforeEach
    void setUp() {
        patrimonioStore = mock(PatrimonioStore.class);
        identityStore = mock(IdentityStore.class);
        storage = new InMemoryArquivoStorageAdapter();
        DossiePdfService dossiePdfService = mock(DossiePdfService.class);
        midiaService = new MidiaService(patrimonioStore, identityStore, storage, dossiePdfService);
    }

    @Test
    @DisplayName("Valida magic bytes reais de JPEG, PNG, WEBP e PDF")
    void validaMagicBytesSuportados() {
        assertEquals("image/jpeg", MidiaValidator.validarFoto(VALID_JPEG).contentType());
        assertEquals("image/png", MidiaValidator.validarFoto(VALID_PNG).contentType());
        assertEquals("image/webp", MidiaValidator.validarFoto(VALID_WEBP).contentType());
        assertEquals("application/pdf", MidiaValidator.validarAnexo(VALID_PDF).contentType());
        assertEquals("image/png", MidiaValidator.validarAnexo(VALID_PNG).contentType());
    }

    @Test
    @DisplayName("Rejeita executável, SVG, texto disfarçado e PDF enviado como foto")
    void rejeitaArquivosAdulterados() {
        byte[] exe = "MZ\u0090\u0000fake-executable".getBytes(StandardCharsets.ISO_8859_1);
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
        byte[] txt = "nao sou uma imagem".getBytes(StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarFoto(exe));
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarFoto(svg));
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarFoto(txt));
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarFoto(VALID_PDF));
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarAnexo(exe));
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarAnexo(svg));
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarAnexo(new byte[0]));
    }

    @Test
    @DisplayName("Respeita limites de 2 MB para foto e 10 MB para anexo")
    void rejeitaArquivosAcimaDoLimite() {
        byte[] fotoGrande = new byte[(int) MidiaValidator.MAX_FOTO_BYTES + 1];
        System.arraycopy(VALID_JPEG, 0, fotoGrande, 0, VALID_JPEG.length);
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarFoto(fotoGrande));

        byte[] anexoGrande = new byte[(int) MidiaValidator.MAX_ANEXO_BYTES + 1];
        System.arraycopy(VALID_PDF, 0, anexoGrande, 0, VALID_PDF.length);
        assertThrows(IllegalArgumentException.class, () -> MidiaValidator.validarAnexo(anexoGrande));
    }

    @Test
    @DisplayName("Sanitiza nomes de arquivo removendo Path Traversal")
    void sanitizaPathTraversal() {
        assertEquals("passwd", MidiaValidator.sanitizarNomeArquivo("../../etc/passwd", "pdf"));
        assertEquals("nota.pdf", MidiaValidator.sanitizarNomeArquivo("C:\\temp\\..\\nota.pdf", "pdf"));
    }

    @Test
    @DisplayName("Substituir foto do bem remove objeto anterior evitando arquivos órfãos")
    void substituirFotoRemoveObjetoAntigo() {
        String oldKey = "bens/PAT-01/foto-old.jpg";
        storage.putObject(oldKey, VALID_JPEG, "image/jpeg");

        var bemAntigo = bemAtivo("PAT-01", oldKey);
        when(patrimonioStore.findBem("PAT-01")).thenReturn(Optional.of(bemAntigo));

        var result = midiaService.atualizarFotoBem("PAT-01", VALID_PNG, "nova.png");

        assertTrue(result.objectKey().startsWith("bens/PAT-01/foto-"));
        assertTrue(result.objectKey().endsWith(".png"));
        assertTrue(storage.exists(result.objectKey()));
        assertFalse(storage.exists(oldKey), "objeto anterior deve ser removido do storage");
        verify(patrimonioStore).updateBemImagem("PAT-01", result.objectKey());
    }

    @Test
    @DisplayName("Imutabilidade probatória bloqueia DELETE de LAUDO_BAIXA, BOLETIM_OCORRENCIA e TERMO_ASSINADO")
    void bloqueiaDeleteDeDocumentosProbatorios() {
        var bem = bemAtivo("PAT-02", null);
        when(patrimonioStore.findBem("PAT-02")).thenReturn(Optional.of(bem));

        for (BemAnexo.TipoAnexo tipo : List.of(
                BemAnexo.TipoAnexo.LAUDO_BAIXA,
                BemAnexo.TipoAnexo.BOLETIM_OCORRENCIA,
                BemAnexo.TipoAnexo.TERMO_ASSINADO)) {
            var anexo = new BemAnexo(10L, 0, "PAT-02", tipo, "Doc oficial",
                    "bens/PAT-02/anexos/doc.pdf", "doc.pdf", "application/pdf",
                    100L, "a".repeat(64), "user-1", Instant.now());
            when(patrimonioStore.findAnexo(10L)).thenReturn(Optional.of(anexo));

            assertThrows(IllegalStateException.class,
                    () -> midiaService.removerAnexo("PAT-02", 10L, 0),
                    "Deveria bloquear exclusão de " + tipo);
        }
        verify(patrimonioStore, never()).deleteAnexo(anyLong(), anyInt());
    }

    @Test
    @DisplayName("Bem baixado aceita novos anexos complementares mas bloqueia qualquer DELETE")
    void bemBaixadoAceitaUploadMasBloqueiaDelete() {
        var bemBaixado = new BemPatrimonial("PAT-03", 1, "SN-3", BemPatrimonial.Situacao.INATIVO,
                true, null, null, 1L, 1L, 1L, 1L, null);
        when(patrimonioStore.findBem("PAT-03")).thenReturn(Optional.of(bemBaixado));
        when(patrimonioStore.saveAnexo(any())).thenAnswer(inv -> {
            BemAnexo a = inv.getArgument(0);
            return new BemAnexo(20L, 0, a.getBemId(), a.getTipoAnexo(), a.getDescricao(),
                    a.getObjectKey(), a.getNomeOriginal(), a.getContentType(),
                    a.getTamanhoBytes(), a.getSha256(), a.getUploadedBy(), a.getUploadedAt());
        });

        BemAnexo salvo = midiaService.adicionarAnexo("PAT-03", BemAnexo.TipoAnexo.LAUDO_BAIXA,
                "Laudo complementar", VALID_PDF, "laudo.pdf", "user-uuid");
        assertEquals(20L, salvo.getId());
        assertTrue(storage.exists(salvo.getObjectKey()));

        var anexoOutro = new BemAnexo(21L, 0, "PAT-03", BemAnexo.TipoAnexo.OUTRO, "Outro",
                "bens/PAT-03/anexos/outro.pdf", "outro.pdf", "application/pdf",
                100L, "b".repeat(64), "user-uuid", Instant.now());
        when(patrimonioStore.findAnexo(21L)).thenReturn(Optional.of(anexoOutro));

        assertThrows(IllegalStateException.class, () -> midiaService.removerAnexo("PAT-03", 21L, 0));
    }

    @Test
    @DisplayName("AplicMtPreValidador emite AVISO documental com linkCorrecao quando faltam NF, BO ou Laudo")
    void preValidadorMtEmiteAvisosDocumentais() {
        var integracaoStore = mock(IntegracaoStore.class);
        var bemCompra = new BemPatrimonial("PAT-MT-1", 0, "SN-MT", BemPatrimonial.Situacao.ATIVO,
                false, null, null, 1L, 1L, 1L, 1L, null,
                10L, "1.2.3.1.1.01.02", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.of(2026, 1, 10), "EMP-1", "NF-1", "PROC-1",
                BemPatrimonial.EstadoConservacao.BOM, true);
        var baixaFurto = new Baixa(1L, 0, "PAT-MT-1", LocalDate.of(2026, 2, 1), LocalTime.NOON,
                "user-1", Baixa.Modalidade.EXTRAVIO_FURTO, "PROC-2", "ATA-1", BigDecimal.TEN);

        when(patrimonioStore.findBensByUg(10L)).thenReturn(List.of(bemCompra));
        when(patrimonioStore.findBaixasByUg(10L)).thenReturn(List.of(baixaFurto));
        when(integracaoStore.findMapeamento(eq("MT_APLIC"), eq("2025"), eq("Baixa.Modalidade.EXTRAVIO_FURTO")))
                .thenReturn(Optional.of(new MapeamentoDominioTce("MT_APLIC", "2025",
                        "Baixa.Modalidade.EXTRAVIO_FURTO", "05", "Extravio/Furto")));
        when(patrimonioStore.existsAnexoByBemAndTipo(eq("PAT-MT-1"), any())).thenReturn(false);

        var preValidador = new br.com.gmontinny.infrastructure.integracao.mt.AplicMtPreValidador(
                patrimonioStore, integracaoStore);
        var exporter = new AplicMtExporter(patrimonioStore, integracaoStore, preValidador, null);

        List<CriticaValidacao> criticas = exporter.preValidar(1L, 10L, "2026-02", RemessaTce.TipoCarga.MENSAL);

        assertTrue(criticas.stream().anyMatch(c ->
                "anexoNotaFiscal".equals(c.getCampo())
                        && c.getSeveridade() == CriticaValidacao.Severidade.AVISO
                        && "/api/v1/patrimonio/bens/PAT-MT-1/anexos".equals(c.getLinkCorrecao())));
        assertTrue(criticas.stream().anyMatch(c ->
                "anexoBoletimOcorrencia".equals(c.getCampo())
                        && c.getSeveridade() == CriticaValidacao.Severidade.AVISO));
        assertTrue(criticas.stream().anyMatch(c ->
                "anexoLaudoBaixa".equals(c.getCampo())
                        && c.getSeveridade() == CriticaValidacao.Severidade.AVISO));
    }

    private static BemPatrimonial bemAtivo(String id, String imagem) {
        return new BemPatrimonial(id, 0, "SN-" + id, BemPatrimonial.Situacao.ATIVO,
                false, null, imagem, 1L, 1L, 1L, 1L, null);
    }
}
