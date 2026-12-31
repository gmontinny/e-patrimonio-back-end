package br.com.gmontinny.application.inteligencia;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort.*;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Serviço de sincronização CQRS entre o PostgreSQL (fonte da verdade) e o Neo4j (projeção analítica).
 * Garante ressincronização completa sob demanda e atualização assíncrona pós-commit sem nunca bloquear transações.
 */
@Service
public class GrafoSyncService {

    private static final Logger log = LoggerFactory.getLogger(GrafoSyncService.class);

    private final GrafoInteligenciaPort grafo;
    private final PatrimonioStore patrimonioStore;
    private final CatalogoStore catalogoStore;
    private final IdentityStore identityStore;

    public GrafoSyncService(GrafoInteligenciaPort grafo,
                            PatrimonioStore patrimonioStore,
                            CatalogoStore catalogoStore,
                            IdentityStore identityStore) {
        this.grafo = grafo;
        this.patrimonioStore = patrimonioStore;
        this.catalogoStore = catalogoStore;
        this.identityStore = identityStore;
    }

    @Auditable(operacao = "RESSINCRONIZAR_GRAFO", recurso = "inteligencia")
    public GrafoSyncResumo ressincronizarTudo() {
        if (!grafo.isAtivo()) {
            return new GrafoSyncResumo(false, 0, 0,
                    "Neo4j inativo ou desabilitado. Ative NEO4J_ENABLED=true com o profile 'inteligencia'.");
        }
        return grafo.ressincronizarTudo(montarSnapshot());
    }

    public GrafoSnapshot montarSnapshot() {
        Map<String, BigDecimal> valoresAquisicao = patrimonioStore.findAllParametrosDepreciacao().stream()
                .collect(Collectors.toMap(ParametroDepreciacao::getBemId, ParametroDepreciacao::getValorAquisicao, (a, b) -> b));

        var entes = patrimonioStore.findAllEntes().stream()
                .map(e -> new NoEnte(e.getId(), e.getNome(), e.getUf(), e.getCodigoIbge(), e.getEsfera().name()))
                .toList();
        var ugs = patrimonioStore.findAllUnidadesGestoras().stream()
                .map(u -> new NoUg(u.getId(), u.getEnteId(), u.getCodigo(), u.getNome()))
                .toList();
        var secretarias = catalogoStore.findAllSecretarias().stream()
                .map(s -> new NoSecretaria(s.getId(), s.getDescricao(), s.getSigla(), s.getUnidadeGestoraId()))
                .toList();
        var setores = catalogoStore.findAllSetores().stream()
                .map(s -> new NoSetor(s.getId(), s.getSecretariaId(), s.getDescricao()))
                .toList();
        var locais = catalogoStore.findAllLocais().stream()
                .map(l -> new NoLocal(l.getId(), l.getSetorId(), l.getDescricao()))
                .toList();
        var fornecedores = catalogoStore.findAllFornecedores().stream()
                .map(f -> new NoFornecedor(f.getId(), f.getRazaoSocial(), f.getCnpj()))
                .toList();
        var servidores = identityStore.findAllUsers().stream()
                .map(u -> new NoServidor(u.id(), u.nome()))
                .toList();

        var bensDominio = patrimonioStore.findAllBens();
        var bens = bensDominio.stream()
                .map(b -> new NoBem(
                        b.getId(), b.getSerial(), b.getSituacao().name(), b.isStatusBaixa(),
                        b.getContaPcasp(), b.getNotaFiscal(), b.getProcessoAdministrativo(),
                        b.getDataAquisicao(), b.getUnidadeGestoraId(), b.getLocalId(),
                        b.getFornecedorId(), valoresAquisicao.get(b.getId())))
                .toList();

        var transferencias = patrimonioStore.findAllTransferencias().stream()
                .map(t -> new ArestaTransferencia(
                        t.getId(), t.getBemId(), t.getLocalOrigemId(), t.getLocalDestinoId(),
                        t.getData(), t.getSituacao().name(), t.getUsuarioId()))
                .toList();

        var baixas = patrimonioStore.findAllBaixas().stream()
                .map(bx -> new NoBaixa(
                        bx.getId(), bx.getBemId(), bx.getData(),
                        bx.getModalidade() != null ? bx.getModalidade().name() : null,
                        bx.getProcessoAdministrativo(), bx.getValorContabilBaixado(), bx.getUsuarioId()))
                .toList();

        List<ArestaGuarda> guardas = new ArrayList<>();
        for (var b : bensDominio) {
            for (var termo : patrimonioStore.findTermosByBem(b.getId())) {
                guardas.add(new ArestaGuarda(
                        termo.getId(), termo.getBemId(), termo.getGuardiaoUserId(),
                        termo.getDataEmissao(), termo.getSituacao().name()));
            }
        }

        return new GrafoSnapshot(entes, ugs, secretarias, setores, locais, fornecedores,
                servidores, bens, transferencias, baixas, guardas);
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSyncEvent(PatrimonioGrafoSyncEvent event) {
        if (!grafo.isAtivo()) return;
        try {
            if (event.bem() != null) grafo.sincronizarBem(event.bem());
            if (event.transferencia() != null) grafo.sincronizarTransferencia(event.transferencia());
            if (event.baixa() != null) grafo.sincronizarBaixa(event.baixa());
        } catch (Exception e) {
            log.warn("Falha assíncrona no listener CQRS Neo4j (ignorado para não impactar transação): {}", e.getMessage());
        }
    }

    public record PatrimonioGrafoSyncEvent(NoBem bem, ArestaTransferencia transferencia, NoBaixa baixa) {}
}
