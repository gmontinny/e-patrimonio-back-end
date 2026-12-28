package br.com.gmontinny.infrastructure.relatorio;

import br.com.gmontinny.application.relatorio.FormatoRelatorio;
import br.com.gmontinny.application.relatorio.RelatorioRendererPort;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.engine.xml.JRXmlTemplateLoader;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.export.SimpleXlsxReportConfiguration;
import net.sf.jasperreports.pdf.JRPdfExporter;
import net.sf.jasperreports.pdf.SimplePdfExporterConfiguration;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JasperRelatorioRenderer implements RelatorioRendererPort {

    private static final String REPORTS_BASE_PATH = "/reports/";
    private static final String BRASAO_PATH = "/reports/assets/brasao.png";
    private static final String STYLE_TEMPLATE_PATH = "/reports/estilo-mt.jrtx";

    private final Map<String, JasperReport> cache = new ConcurrentHashMap<>();
    private final BufferedImage brasaoImage;
    private final JRTemplate styleTemplate;

    public JasperRelatorioRenderer() {
        this.brasaoImage = loadBrasao();
        this.styleTemplate = loadStyleTemplate();
    }

    @Override
    public byte[] render(String templateName, Map<String, Object> parameters,
                         Collection<?> rows, FormatoRelatorio formato) {
        try {
            JasperReport report = cache.computeIfAbsent(templateName, this::compileTemplate);

            Map<String, Object> fullParams = new HashMap<>();
            if (parameters != null) {
                fullParams.putAll(parameters);
            }
            fullParams.put(JRParameter.REPORT_LOCALE, Locale.of("pt", "BR"));
            if (brasaoImage != null) {
                fullParams.put("BRASAO_IMG", brasaoImage);
            }
            if (styleTemplate != null) {
                fullParams.put(JRParameter.REPORT_TEMPLATES, List.of(styleTemplate));
            }

            Collection<?> safeRows = (rows != null) ? rows : List.of();
            JRBeanCollectionDataSource dataSource = new JRBeanCollectionDataSource(safeRows);
            JasperPrint print = JasperFillManager.fillReport(report, fullParams, dataSource);

            return switch (formato) {
                case PDF -> exportPdf(print);
                case XLSX -> exportXlsx(print);
            };
        } catch (JRException e) {
            throw new IllegalStateException("Falha ao renderizar relatório '" + templateName + "': " + e.getMessage(), e);
        }
    }

    private JasperReport compileTemplate(String templateName) {
        String resourcePath = REPORTS_BASE_PATH + templateName + ".jrxml";
        try (InputStream is = getClass().getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IllegalArgumentException("Template de relatório não encontrado: " + resourcePath);
            }
            return JasperCompileManager.compileReport(is);
        } catch (IOException | JRException e) {
            throw new IllegalStateException("Falha ao compilar template JasperReports 7 '" + resourcePath + "': " + e.getMessage(), e);
        }
    }

    private byte[] exportPdf(JasperPrint print) throws JRException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        JRPdfExporter exporter = new JRPdfExporter();
        exporter.setExporterInput(new SimpleExporterInput(print));
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(out));
        SimplePdfExporterConfiguration config = new SimplePdfExporterConfiguration();
        config.setMetadataAuthor("e-Patrimônio — Governo do Estado de Mato Grosso");
        config.setMetadataCreator("e-Patrimônio API (JasperReports 7)");
        exporter.setConfiguration(config);
        exporter.exportReport();
        return out.toByteArray();
    }

    private byte[] exportXlsx(JasperPrint print) throws JRException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        JRXlsxExporter exporter = new JRXlsxExporter();
        exporter.setExporterInput(new SimpleExporterInput(print));
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(out));
        SimpleXlsxReportConfiguration config = new SimpleXlsxReportConfiguration();
        config.setOnePagePerSheet(false);
        config.setDetectCellType(true);
        config.setRemoveEmptySpaceBetweenRows(true);
        config.setWhitePageBackground(false);
        exporter.setConfiguration(config);
        exporter.exportReport();
        return out.toByteArray();
    }

    private BufferedImage loadBrasao() {
        try (InputStream is = getClass().getResourceAsStream(BRASAO_PATH)) {
            return is != null ? ImageIO.read(is) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private JRTemplate loadStyleTemplate() {
        try (InputStream is = getClass().getResourceAsStream(STYLE_TEMPLATE_PATH)) {
            return is != null ? JRXmlTemplateLoader.load(is) : null;
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao carregar folha de estilos " + STYLE_TEMPLATE_PATH, e);
        }
    }
}
