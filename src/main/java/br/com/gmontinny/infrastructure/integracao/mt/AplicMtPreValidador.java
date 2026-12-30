package br.com.gmontinny.infrastructure.integracao.mt;

import br.com.gmontinny.application.integracao.IntegracaoStore;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.CriticaValidacao.Severidade;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class AplicMtPreValidador {

    private final PatrimonioStore patrimonioStore;
    private final IntegracaoStore integracaoStore;

    public AplicMtPreValidador(PatrimonioStore patrimonioStore, IntegracaoStore integracaoStore) {
        this.patrimonioStore = patrimonioStore;
        this.integracaoStore = integracaoStore;
    }

    public List<CriticaValidacao> validar(Long enteId, Long unidadeGestoraId,
                                          String competencia, RemessaTce.TipoCarga tipoCarga) {
        List<CriticaValidacao> criticas = new ArrayList<>();

        if (unidadeGestoraId == null) {
            criticas.add(erro("unidadeGestoraId",
                    "unidade gestora obrigatória para exportação MT_APLIC", null));
            return criticas;
        }

        var bens = patrimonioStore.findBensByUg(unidadeGestoraId);

        if (bens.isEmpty()) {
            criticas.add(aviso("unidadeGestoraId",
                    "nenhum bem patrimonial encontrado para a unidade gestora", null));
            return criticas;
        }

        // Bens sem conta PCASP
        bens.stream()
                .filter(b -> b.getContaPcasp() == null || b.getContaPcasp().isBlank())
                .forEach(b -> criticas.add(erro("contaPcasp",
                        "bem %s sem conta PCASP — obrigatório no leiaute APLIC".formatted(b.getId()),
                        "/api/v1/patrimonio/bens/" + b.getId())));

        // Bens sem tipo de incorporação
        bens.stream()
                .filter(b -> b.getTipoIncorporacao() == null)
                .forEach(b -> criticas.add(erro("tipoIncorporacao",
                        "bem %s sem tipo de incorporação".formatted(b.getId()),
                        "/api/v1/patrimonio/bens/" + b.getId())));

        // Bens sem data de aquisição
        bens.stream()
                .filter(b -> b.getDataAquisicao() == null)
                .forEach(b -> criticas.add(aviso("dataAquisicao",
                        "bem %s sem data de aquisição".formatted(b.getId()),
                        "/api/v1/patrimonio/bens/" + b.getId())));

        // Fase 14 — Avisos documentais (anexos probatórios no Silo)
        bens.stream()
                .filter(b -> b.getTipoIncorporacao() == BemPatrimonial.TipoIncorporacao.COMPRA)
                .filter(b -> !patrimonioStore.existsAnexoByBemAndTipo(b.getId(), BemAnexo.TipoAnexo.NOTA_FISCAL))
                .forEach(b -> criticas.add(aviso("anexoNotaFiscal",
                        "bem %s incorporado por COMPRA sem anexo NOTA_FISCAL".formatted(b.getId()),
                        "/api/v1/patrimonio/bens/" + b.getId() + "/anexos")));

        // Verifica De-Para para modalidades de baixa e documentação probatória
        var baixas = patrimonioStore.findBaixasByUg(unidadeGestoraId);
        baixas.stream()
                .filter(bx -> bx.getModalidade() != null)
                .forEach(bx -> {
                    String enumInterno = "Baixa.Modalidade." + bx.getModalidade().name();
                    var mapeamento = integracaoStore.findMapeamento(
                            AplicMtExporter.TCE_CODIGO, AplicMtExporter.LAYOUT_VERSAO, enumInterno);
                    if (mapeamento.isEmpty()) {
                        criticas.add(erro("modalidadeBaixa",
                                "sem De-Para para modalidade %s no leiaute %s/%s"
                                        .formatted(bx.getModalidade().name(),
                                                AplicMtExporter.TCE_CODIGO,
                                                AplicMtExporter.LAYOUT_VERSAO),
                                "/api/v1/patrimonio/bens/" + bx.getBemId() + "/baixa"));
                    }
                    if ((bx.getModalidade() == Baixa.Modalidade.EXTRAVIO_FURTO
                            || bx.getModalidade() == Baixa.Modalidade.SINISTRO)
                            && !patrimonioStore.existsAnexoByBemAndTipo(bx.getBemId(), BemAnexo.TipoAnexo.BOLETIM_OCORRENCIA)) {
                        criticas.add(aviso("anexoBoletimOcorrencia",
                                "baixa do bem %s por %s sem anexo BOLETIM_OCORRENCIA"
                                        .formatted(bx.getBemId(), bx.getModalidade().name()),
                                "/api/v1/patrimonio/bens/" + bx.getBemId() + "/anexos"));
                    }
                    if (!patrimonioStore.existsAnexoByBemAndTipo(bx.getBemId(), BemAnexo.TipoAnexo.LAUDO_BAIXA)) {
                        criticas.add(aviso("anexoLaudoBaixa",
                                "baixa formal do bem %s sem anexo LAUDO_BAIXA".formatted(bx.getBemId()),
                                "/api/v1/patrimonio/bens/" + bx.getBemId() + "/anexos"));
                    }
                });

        return criticas;
    }

    private static CriticaValidacao erro(String campo, String msg, String link) {
        return new CriticaValidacao(campo, msg, Severidade.ERRO, link);
    }

    private static CriticaValidacao aviso(String campo, String msg, String link) {
        return new CriticaValidacao(campo, msg, Severidade.AVISO, link);
    }
}
