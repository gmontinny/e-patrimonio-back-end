package br.com.gmontinny.application.integracao;

import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.MapeamentoDominioTce;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.infrastructure.audit.Auditable;
import br.com.gmontinny.infrastructure.integracao.TceExporterRegistry;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class IntegracaoTceService {

    private final IntegracaoStore store;
    private final TceExporterRegistry registry;

    public IntegracaoTceService(IntegracaoStore store, TceExporterRegistry registry) {
        this.store = store;
        this.registry = registry;
    }

    public List<TceExporterRegistry.LayoutDisponivel> listarLayouts() {
        return registry.listarLayouts();
    }

    public List<CriticaValidacao> preValidar(Long enteId, Long unidadeGestoraId,
                                              String tceCodigo, String layoutVersao,
                                              String competencia, RemessaTce.TipoCarga tipoCarga) {
        var adaptador = registry.resolve(tceCodigo, layoutVersao);
        return adaptador.preValidar(enteId, unidadeGestoraId, competencia, tipoCarga);
    }

    @Auditable(operacao = "GERAR_REMESSA", recurso = "integracao_tce")
    public RemessaTce gerarRemessa(Long enteId, Long unidadeGestoraId,
                                   String tceCodigo, String layoutVersao,
                                   String competencia, RemessaTce.TipoCarga tipoCarga) {
        var adaptador = registry.resolve(tceCodigo, layoutVersao);

        var criticas = adaptador.preValidar(enteId, unidadeGestoraId, competencia, tipoCarga);
        boolean temErro = criticas.stream()
                .anyMatch(c -> c.getSeveridade() == CriticaValidacao.Severidade.ERRO);
        if (temErro) throw new RemessaComCriticas(criticas);

        var result = adaptador.exportar(enteId, unidadeGestoraId, competencia, tipoCarga);

        String contentType = tceCodigo.contains("MT_APLIC") ? "application/zip" : "application/json";
        var remessa = new RemessaTce(enteId, unidadeGestoraId, tceCodigo,
                layoutVersao, competencia, tipoCarga);
        remessa.marcarGerada(result.hashSha256(), result.conteudo(),
                result.nomeArquivo(), contentType);
        return store.saveRemessa(remessa);
    }

    public RemessaTce findRemessa(Long id) {
        return store.findRemessa(id)
                .orElseThrow(() -> new RemessaNaoEncontrada("remessa não encontrada"));
    }

    public List<RemessaTce> listarRemessasByEnte(Long enteId) {
        return store.findRemessasByEnte(enteId);
    }

    public List<RemessaTce> listarRemessas(Long enteId, Long unidadeGestoraId) {
        var base = (enteId != null) ? store.findRemessasByEnte(enteId) : store.findAllRemessas();
        return base.stream()
                .filter(r -> unidadeGestoraId == null || unidadeGestoraId.equals(r.getUnidadeGestoraId()))
                .toList();
    }

    @Auditable(operacao = "REGISTRAR_PROTOCOLO", recurso = "integracao_tce")
    public RemessaTce registrarProtocolo(Long id, String protocolo, int version) {
        var remessa = store.findRemessa(id)
                .orElseThrow(() -> new RemessaNaoEncontrada("remessa não encontrada"));
        remessa.marcarEnviada();
        remessa.registrarProtocolo(protocolo);
        store.updateRemessa(remessa, version);
        return remessa;
    }

    public void saveMapeamento(MapeamentoDominioTce mapeamento) {
        store.saveMapeamento(mapeamento);
    }

    @Auditable(operacao = "CRIAR_MAPEAMENTO_TCE", recurso = "integracao_tce")
    public MapeamentoDominioTce criarMapeamento(String tceCodigo, String layoutVersao,
                                                String enumInterno, String codigoTce, String descricao) {
        if (store.findMapeamento(tceCodigo.trim(), layoutVersao.trim(), enumInterno.trim()).isPresent()) {
            throw new br.com.gmontinny.application.patrimonio.PatrimonioService.BemJaCadastrado(
                    "mapeamento De-Para já existe para " + tceCodigo + "/" + layoutVersao + "/" + enumInterno);
        }
        return store.createMapeamento(new MapeamentoDominioTce(
                tceCodigo, layoutVersao, enumInterno, codigoTce, descricao));
    }

    @Auditable(operacao = "ALTERAR_MAPEAMENTO_TCE", recurso = "integracao_tce")
    public MapeamentoDominioTce atualizarMapeamento(Long id, String codigoTce, String descricao, int version) {
        if (codigoTce == null || codigoTce.isBlank()) {
            throw new IllegalArgumentException("codigoTce obrigatório");
        }
        return store.updateMapeamento(id, codigoTce, descricao, version);
    }

    public List<MapeamentoDominioTce> listarMapeamentos(String tceCodigo, String layoutVersao) {
        if (tceCodigo != null && !tceCodigo.isBlank() && layoutVersao != null && !layoutVersao.isBlank()) {
            return store.findMapeamentosByLayout(tceCodigo.trim(), layoutVersao.trim());
        }
        return store.findAllMapeamentos().stream()
                .filter(m -> tceCodigo == null || tceCodigo.isBlank() || m.getTceCodigo().equalsIgnoreCase(tceCodigo.trim()))
                .filter(m -> layoutVersao == null || layoutVersao.isBlank() || m.getLayoutVersao().equalsIgnoreCase(layoutVersao.trim()))
                .toList();
    }

    // --- Exceções de domínio ---

    public static class RemessaNaoEncontrada extends RuntimeException {
        public RemessaNaoEncontrada(String msg) { super(msg); }
    }

    public static class RemessaComCriticas extends RuntimeException {
        private final List<CriticaValidacao> criticas;
        public RemessaComCriticas(List<CriticaValidacao> criticas) {
            super("remessa contém críticas de erro que impedem a geração");
            this.criticas = criticas;
        }
        public List<CriticaValidacao> getCriticas() { return criticas; }
    }
}
