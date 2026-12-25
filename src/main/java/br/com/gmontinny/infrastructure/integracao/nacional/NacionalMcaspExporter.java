package br.com.gmontinny.infrastructure.integracao.nacional;

import br.com.gmontinny.application.integracao.ExportadorTcePort;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Component
public class NacionalMcaspExporter implements ExportadorTcePort {

    static final String TCE_CODIGO = "NACIONAL_MCASP";
    static final String LAYOUT_VERSAO = "2025";

    private final PatrimonioStore patrimonioStore;

    public NacionalMcaspExporter(PatrimonioStore patrimonioStore) {
        this.patrimonioStore = patrimonioStore;
    }

    @Override
    public String tceCodigo() { return TCE_CODIGO; }

    @Override
    public String layoutVersao() { return LAYOUT_VERSAO; }

    @Override
    public List<CriticaValidacao> preValidar(Long enteId, Long unidadeGestoraId,
                                              String competencia, RemessaTce.TipoCarga tipoCarga) {
        List<CriticaValidacao> criticas = new ArrayList<>();

        if (unidadeGestoraId == null) {
            criticas.add(new CriticaValidacao("unidadeGestoraId",
                    "unidade gestora obrigatória para exportação NACIONAL_MCASP",
                    CriticaValidacao.Severidade.ERRO, null));
            return criticas;
        }

        var bens = patrimonioStore.findBensByUg(unidadeGestoraId);
        if (bens.isEmpty()) {
            criticas.add(new CriticaValidacao("unidadeGestoraId",
                    "nenhum bem patrimonial encontrado para a unidade gestora",
                    CriticaValidacao.Severidade.AVISO, null));
        }

        long semContaPcasp = bens.stream()
                .filter(b -> b.getContaPcasp() == null || b.getContaPcasp().isBlank())
                .count();
        if (semContaPcasp > 0) {
            criticas.add(new CriticaValidacao("contaPcasp",
                    "%d bem(ns) sem conta PCASP — necessário para consolidação contábil"
                            .formatted(semContaPcasp),
                    CriticaValidacao.Severidade.ERRO,
                    "/api/v1/patrimonio/bens?ugId=" + unidadeGestoraId));
        }

        return criticas;
    }

    @Override
    public ExportResult exportar(Long enteId, Long unidadeGestoraId,
                                  String competencia, RemessaTce.TipoCarga tipoCarga) {
        var bens = patrimonioStore.findBensByUg(unidadeGestoraId);
        var lancamentos = patrimonioStore.findLancamentosByUgCompetencia(unidadeGestoraId, competencia);
        var baixas = patrimonioStore.findBaixasByUg(unidadeGestoraId);

        var payload = buildPayload(enteId, unidadeGestoraId, competencia, bens, lancamentos, baixas);

        try {
            byte[] conteudo = toJson(payload);
            String hash = sha256Hex(conteudo);
            String nomeArquivo = "MCASP_%d_%s_%s.json"
                    .formatted(unidadeGestoraId, competencia, tipoCarga.name());
            return new ExportResult(conteudo, hash, nomeArquivo);
        } catch (Exception e) {
            throw new IllegalStateException("erro ao serializar exportação NACIONAL_MCASP", e);
        }
    }

    // --- helpers ---

    private Map<String, Object> buildPayload(Long enteId, Long ugId, String competencia,
                                              List<BemPatrimonial> bens,
                                              List<LancamentoDepreciacao> lancamentos,
                                              List<Baixa> baixas) {
        Map<String, BigDecimal> saldosPorConta = new TreeMap<>();
        for (var b : bens) {
            if (b.getContaPcasp() != null && !b.isStatusBaixa()) {
                saldosPorConta.merge(b.getContaPcasp(), BigDecimal.ONE, BigDecimal::add);
            }
        }
        return Map.of(
                "layout", TCE_CODIGO + "_" + LAYOUT_VERSAO,
                "enteId", enteId,
                "unidadeGestoraId", ugId,
                "competencia", competencia,
                "totalBens", bens.size(),
                "totalBaixas", baixas.size(),
                "saldosPorContaPcasp", saldosPorConta,
                "lancamentosDepreciacao", lancamentos,
                "baixas", baixas
        );
    }

    private byte[] toJson(Map<String, Object> payload) {
        var sb = new StringBuilder("{");
        payload.forEach((k, v) -> {
            sb.append('"').append(k).append('"').append(':');
            if (v instanceof String s) sb.append('"').append(s).append('"');
            else sb.append(v);
            sb.append(',');
        });
        if (sb.charAt(sb.length() - 1) == ',') sb.deleteCharAt(sb.length() - 1);
        sb.append('}');
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String sha256Hex(byte[] data) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}
