package br.com.gmontinny.it;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.application.storage.ArquivoStoragePort;
import br.com.gmontinny.application.storage.MidiaService;
import br.com.gmontinny.application.storage.MidiaValidator;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.infrastructure.storage.SiloS3StorageAdapter;
import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class SiloStorageIT extends AbstractIntegrationTest {

    static final GenericContainer<?> SILO = new GenericContainer<>("docker.io/pgsty/silo:latest")
            .withCommand("server", "/data", "--console-address", ":9001")
            .withEnv("MINIO_ROOT_USER", "silo_it")
            .withEnv("MINIO_ROOT_PASSWORD", "silo_it_password_2026")
            .withExposedPorts(9000)
            .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofSeconds(60)));

    static {
        SILO.start();
    }

    @DynamicPropertySource
    static void registerSiloProperties(DynamicPropertyRegistry registry) {
        registry.add("storage.silo.enabled", () -> "true");
        registry.add("storage.silo.endpoint",
                () -> "http://" + SILO.getHost() + ":" + SILO.getMappedPort(9000));
        registry.add("storage.silo.bucket", () -> "epatrimonio-it");
        registry.add("storage.silo.access-key", () -> "silo_it");
        registry.add("storage.silo.secret-key", () -> "silo_it_password_2026");
    }

    @Autowired
    ArquivoStoragePort storage;

    @Autowired
    MidiaService midiaService;

    @Autowired
    PatrimonioService patrimonioService;

    @Test
    @DisplayName("Upload, download fiel (SHA-256), substituição, Dossiê PDF Unificado não-destrutivo e remoção no Silo real")
    void cicloCompletoNoSiloReal() throws Exception {
        assertInstanceOf(SiloS3StorageAdapter.class, storage, "Deve usar SiloS3StorageAdapter conectado ao pgsty/silo");

        String bemId = "PAT-SILO-001";
        patrimonioService.cadastrarBem(bemId, "SN-SILO-001", BemPatrimonial.Situacao.ATIVO,
                "Bem para teste de integração com Silo", null,
                materialId, modeloId, fornecedorId, localId);

        // 1. Upload e download fiel da foto do bem
        byte[] png1 = criarPng(Color.BLUE);
        var upload1 = midiaService.atualizarFotoBem(bemId, png1, "foto1.png");
        assertTrue(storage.exists(upload1.objectKey()));
        var baixado1 = midiaService.obterFotoBem(bemId);
        assertEquals(MidiaValidator.sha256Hex(png1), MidiaValidator.sha256Hex(baixado1.content()));

        // 2. Substituição da foto remove objeto anterior no Silo
        byte[] png2 = criarPng(Color.GREEN);
        var upload2 = midiaService.atualizarFotoBem(bemId, png2, "foto2.png");
        assertTrue(storage.exists(upload2.objectKey()));
        assertFalse(storage.exists(upload1.objectKey()), "Foto anterior deve ser apagada do Silo");

        // 3. Upload de anexos PDF (NOTA_FISCAL, LAUDO_BAIXA e OUTRO)
        byte[] nfPdf = criarPdf("Nota Fiscal 45920 - Bem " + bemId);
        byte[] laudoPdf = criarPdf("Laudo Tecnico Oficial - Bem " + bemId);
        byte[] outroPdf = criarPdf("Documento Complementar Removivel");

        BemAnexo anexoNf = midiaService.adicionarAnexo(bemId, BemAnexo.TipoAnexo.NOTA_FISCAL,
                "NF-e 45920", nfPdf, "nf-45920.pdf", "user-it-uuid");
        BemAnexo anexoLaudo = midiaService.adicionarAnexo(bemId, BemAnexo.TipoAnexo.LAUDO_BAIXA,
                "Laudo Técnico", laudoPdf, "laudo.pdf", "user-it-uuid");
        BemAnexo anexoOutro = midiaService.adicionarAnexo(bemId, BemAnexo.TipoAnexo.OUTRO,
                "Manual", outroPdf, "manual.pdf", "user-it-uuid");

        var dlNf = midiaService.obterAnexoParaDownload(bemId, anexoNf.getId());
        assertEquals(anexoNf.getSha256(), MidiaValidator.sha256Hex(dlNf.object().content()));

        // 4. Geração do Dossiê PDF Unificado (não-destrutivo)
        var dossie = midiaService.gerarDossiePdf(bemId, "user-it-uuid");
        assertEquals("%PDF-", new String(dossie.conteudo(), 0, 5, StandardCharsets.US_ASCII));
        try (PdfReader reader = new PdfReader(dossie.conteudo())) {
            assertTrue(reader.getNumberOfPages() >= 4,
                    "Dossiê deve conter ficha JasperReports + os 3 PDFs anexados; páginas=" + reader.getNumberOfPages());
        }
        // Originais permanecem intactos no Silo
        assertTrue(storage.exists(anexoNf.getObjectKey()));
        assertTrue(storage.exists(anexoLaudo.getObjectKey()));
        assertTrue(storage.exists(anexoOutro.getObjectKey()));

        // 5. Bloqueio de remoção de anexo probatório e remoção permitida de OUTRO
        assertThrows(IllegalStateException.class,
                () -> midiaService.removerAnexo(bemId, anexoLaudo.getId(), anexoLaudo.getVersion()));
        assertTrue(storage.exists(anexoLaudo.getObjectKey()));

        midiaService.removerAnexo(bemId, anexoOutro.getId(), anexoOutro.getVersion());
        assertFalse(storage.exists(anexoOutro.getObjectKey()), "Anexo removido deve ser apagado no Silo");
    }

    private static byte[] criarPng(Color color) throws Exception {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 32, 32);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static byte[] criarPdf(String texto) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter.getInstance(doc, out);
        doc.open();
        doc.add(new Paragraph(texto));
        doc.close();
        return out.toByteArray();
    }
}
