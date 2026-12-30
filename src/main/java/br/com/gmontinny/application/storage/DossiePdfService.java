package br.com.gmontinny.application.storage;

import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.application.relatorio.FormatoRelatorio;
import br.com.gmontinny.application.relatorio.RelatorioGerado;
import br.com.gmontinny.application.relatorio.RelatorioService;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import com.lowagie.text.Document;
import com.lowagie.text.pdf.PdfCopy;
import com.lowagie.text.pdf.PdfReader;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Gera sob demanda o Dossiê PDF Unificado (não-destrutivo) de um bem patrimonial,
 * combinando a ficha oficial gerada pelo JasperReports + todos os anexos PDF do bem
 * armazenados no Silo em ordem cronológica, preservando 100% dos arquivos originais.
 */
@Service
public class DossiePdfService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final RelatorioService relatorioService;
    private final PatrimonioStore patrimonioStore;
    private final ArquivoStoragePort storage;

    public DossiePdfService(RelatorioService relatorioService,
                            PatrimonioStore patrimonioStore,
                            ArquivoStoragePort storage) {
        this.relatorioService = relatorioService;
        this.patrimonioStore = patrimonioStore;
        this.storage = storage;
    }

    public RelatorioGerado gerarDossieUnificado(String bemId, String usuarioId) {
        RelatorioGerado ficha = relatorioService.gerarTermoResponsabilidade(bemId, FormatoRelatorio.PDF, usuarioId);
        List<BemAnexo> pdfAnexos = patrimonioStore.findAnexosByBem(bemId).stream()
                .filter(BemAnexo::isPdf)
                .toList();

        byte[] merged;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document();
            PdfCopy copy = new PdfCopy(doc, out);
            doc.open();

            appendPdf(copy, ficha.conteudo());
            for (BemAnexo anexo : pdfAnexos) {
                storage.getObject(anexo.getObjectKey())
                        .ifPresent(obj -> appendPdf(copy, obj.content()));
            }

            doc.close();
            merged = out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao compor dossiê PDF do bem '" + bemId + "': " + e.getMessage(), e);
        }

        String nomeArquivo = "dossie-" + MidiaValidator.sanitizarSegmentoChave(bemId)
                + "-" + LocalDateTime.now().format(TS) + ".pdf";
        return new RelatorioGerado(merged, nomeArquivo, FormatoRelatorio.PDF, ficha.codigoVerificacao());
    }

    private static void appendPdf(PdfCopy copy, byte[] pdfBytes) {
        PdfReader reader = null;
        try {
            reader = new PdfReader(pdfBytes);
            int pages = reader.getNumberOfPages();
            for (int page = 1; page <= pages; page++) {
                copy.addPage(copy.getImportedPage(reader, page));
            }
            copy.freeReader(reader);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao anexar páginas PDF no dossiê: " + e.getMessage(), e);
        } finally {
            if (reader != null) {
                reader.close();
            }
        }
    }
}
