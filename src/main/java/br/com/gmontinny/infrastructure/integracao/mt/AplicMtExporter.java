package br.com.gmontinny.infrastructure.integracao.mt;

import br.com.gmontinny.application.integracao.ExportadorTcePort;
import br.com.gmontinny.application.integracao.IntegracaoStore;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Component
public class AplicMtExporter implements ExportadorTcePort {

    static final String TCE_CODIGO = "MT_APLIC";
    static final String LAYOUT_VERSAO = "2025";

    private final PatrimonioStore patrimonioStore;
    private final IntegracaoStore integracaoStore;
    private final AplicMtPreValidador preValidador;
    private final AplicMtXsdValidator xsdValidator;

    public AplicMtExporter(PatrimonioStore patrimonioStore,
                            IntegracaoStore integracaoStore,
                            AplicMtPreValidador preValidador,
                            AplicMtXsdValidator xsdValidator) {
        this.patrimonioStore = patrimonioStore;
        this.integracaoStore = integracaoStore;
        this.preValidador = preValidador;
        this.xsdValidator = xsdValidator;
    }

    @Override
    public String tceCodigo() { return TCE_CODIGO; }

    @Override
    public String layoutVersao() { return LAYOUT_VERSAO; }

    @Override
    public List<CriticaValidacao> preValidar(Long enteId, Long unidadeGestoraId,
                                              String competencia, RemessaTce.TipoCarga tipoCarga) {
        return preValidador.validar(enteId, unidadeGestoraId, competencia, tipoCarga);
    }

    @Override
    public ExportResult exportar(Long enteId, Long unidadeGestoraId,
                                  String competencia, RemessaTce.TipoCarga tipoCarga) {
        var bens = patrimonioStore.findBensByUg(unidadeGestoraId);
        var lancamentos = patrimonioStore.findLancamentosByUgCompetencia(unidadeGestoraId, competencia);
        var baixas = patrimonioStore.findBaixasByUg(unidadeGestoraId);

        byte[] xmlBytes = gerarXml(enteId, unidadeGestoraId, competencia, tipoCarga,
                bens, lancamentos, baixas);

        xsdValidator.validar(xmlBytes);

        byte[] zipBytes = empacotar(xmlBytes, competencia, tipoCarga);
        String hash = sha256Hex(zipBytes);
        String nomeArquivo = "APLIC_MT_%d_%s_%s.zip"
                .formatted(unidadeGestoraId, competencia, tipoCarga.name());

        return new ExportResult(zipBytes, hash, nomeArquivo);
    }

    // --- XML ---

    private byte[] gerarXml(Long enteId, Long ugId, String competencia,
                             RemessaTce.TipoCarga tipoCarga,
                             List<BemPatrimonial> bens,
                             List<LancamentoDepreciacao> lancamentos,
                             List<Baixa> baixas) {
        try {
            var doc = DocumentBuilderFactory.newInstance()
                    .newDocumentBuilder().newDocument();

            var root = doc.createElement("CargaPatrimonial");
            root.setAttribute("xmlns", "http://www.tce.mt.gov.br/aplic/patrimonio/2025");
            root.setAttribute("layout", LAYOUT_VERSAO);
            root.setAttribute("tipoCarga", tipoCarga.name());
            doc.appendChild(root);

            var cabecalho = doc.createElement("Cabecalho");
            addEl(doc, cabecalho, "EnteId", String.valueOf(enteId));
            addEl(doc, cabecalho, "UnidadeGestoraId", String.valueOf(ugId));
            addEl(doc, cabecalho, "Competencia", competencia);
            root.appendChild(cabecalho);

            var listaBens = doc.createElement("Bens");
            for (var b : bens) {
                var el = doc.createElement("Bem");
                addEl(doc, el, "Id", b.getId());
                addEl(doc, el, "ContaPcasp", b.getContaPcasp());
                addEl(doc, el, "TipoIncorporacao",
                        b.getTipoIncorporacao() != null ? b.getTipoIncorporacao().name() : "");
                addEl(doc, el, "DataAquisicao",
                        b.getDataAquisicao() != null ? b.getDataAquisicao().toString() : "");
                addEl(doc, el, "Situacao", b.getSituacao().name());
                addEl(doc, el, "Depreciavel", String.valueOf(b.isDepreciavel()));
                listaBens.appendChild(el);
            }
            root.appendChild(listaBens);

            var listaLanc = doc.createElement("LancamentosDepreciacao");
            for (var l : lancamentos) {
                var el = doc.createElement("Lancamento");
                addEl(doc, el, "BemId", l.getBemId());
                addEl(doc, el, "Competencia", l.getCompetencia().toString());
                addEl(doc, el, "ValorDepreciadoPeriodo", l.getValorDepreciadoPeriodo().toPlainString());
                addEl(doc, el, "DepreciacaoAcumulada", l.getDepreciacaoAcumulada().toPlainString());
                addEl(doc, el, "ValorContabilLiquido", l.getValorContabilLiquido().toPlainString());
                listaLanc.appendChild(el);
            }
            root.appendChild(listaLanc);

            var listaBaixas = doc.createElement("Baixas");
            for (var bx : baixas) {
                var el = doc.createElement("Baixa");
                addEl(doc, el, "BemId", bx.getBemId());
                addEl(doc, el, "Data", bx.getData().toString());
                addEl(doc, el, "CodigoTce", resolverCodigoTce(bx));
                addEl(doc, el, "ValorContabilBaixado",
                        bx.getValorContabilBaixado() != null
                                ? bx.getValorContabilBaixado().toPlainString() : "0.00");
                listaBaixas.appendChild(el);
            }
            root.appendChild(listaBaixas);

            var bemIdsUg = bens.stream().map(BemPatrimonial::getId).collect(java.util.stream.Collectors.toSet());
            var ajustesUg = patrimonioStore.findAllAjustesValor().stream()
                    .filter(a -> bemIdsUg.contains(a.getBemId()))
                    .toList();
            if (!ajustesUg.isEmpty()) {
                var listaAjustes = doc.createElement("AjustesValor");
                for (var aj : ajustesUg) {
                    var el = doc.createElement("Ajuste");
                    addEl(doc, el, "BemId", aj.getBemId());
                    addEl(doc, el, "Tipo", aj.getTipo().name());
                    addEl(doc, el, "DataEvento", aj.getDataEvento().toString());
                    addEl(doc, el, "ValorAnterior", aj.getValorContabilAnterior().toPlainString());
                    addEl(doc, el, "ValorNovo", aj.getValorNovo().toPlainString());
                    addEl(doc, el, "Diferenca", aj.getDiferenca().toPlainString());
                    addEl(doc, el, "ProcessoAdministrativo", aj.getProcessoAdministrativo());
                    listaAjustes.appendChild(el);
                }
                root.appendChild(listaAjustes);
            }

            return toBytes(doc);
        } catch (Exception e) {
            throw new IllegalStateException("erro ao gerar XML APLIC MT", e);
        }
    }

    private String resolverCodigoTce(Baixa bx) {
        if (bx.getModalidade() == null) return "";
        String enumInterno = "Baixa.Modalidade." + bx.getModalidade().name();
        return integracaoStore
                .findMapeamento(TCE_CODIGO, LAYOUT_VERSAO, enumInterno)
                .map(m -> m.getCodigoTce())
                .orElse(bx.getModalidade().name());
    }

    private static void addEl(Document doc, Element parent, String tag, String value) {
        var el = doc.createElement(tag);
        el.setTextContent(value != null ? value : "");
        parent.appendChild(el);
    }

    private static byte[] toBytes(Document doc) throws Exception {
        var out = new ByteArrayOutputStream();
        var transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.transform(new DOMSource(doc), new StreamResult(out));
        return out.toByteArray();
    }

    // --- ZIP ---

    private static byte[] empacotar(byte[] xmlBytes, String competencia,
                                     RemessaTce.TipoCarga tipoCarga) {
        try {
            var out = new ByteArrayOutputStream();
            try (var zip = new ZipOutputStream(out)) {
                zip.putNextEntry(new ZipEntry(
                        "APLIC_MT_%s_%s.xml".formatted(competencia, tipoCarga.name())));
                zip.write(xmlBytes);
                zip.closeEntry();
            }
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("erro ao empacotar ZIP APLIC MT", e);
        }
    }

    // --- Hash ---

    private static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}
