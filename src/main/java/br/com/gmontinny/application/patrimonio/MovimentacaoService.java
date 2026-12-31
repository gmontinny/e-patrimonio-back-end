package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import br.com.gmontinny.application.inteligencia.GrafoSyncService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Serviço de aplicação coeso para Movimentações Patrimoniais (Transferências e Baixas).
 */
@Service
public class MovimentacaoService {

    private final BemStore bemStore;
    private final MovimentacaoStore movimentacaoStore;
    private final CatalogoStore catalogoStore;
    private final ApplicationEventPublisher eventPublisher;

    public MovimentacaoService(BemStore bemStore, MovimentacaoStore movimentacaoStore) {
        this(bemStore, movimentacaoStore, null, null);
    }

    public MovimentacaoService(BemStore bemStore,
                               MovimentacaoStore movimentacaoStore,
                               ApplicationEventPublisher eventPublisher) {
        this(bemStore, movimentacaoStore, null, eventPublisher);
    }

    @Autowired
    public MovimentacaoService(BemStore bemStore,
                               MovimentacaoStore movimentacaoStore,
                               CatalogoStore catalogoStore,
                               ApplicationEventPublisher eventPublisher) {
        this.bemStore = bemStore;
        this.movimentacaoStore = movimentacaoStore;
        this.catalogoStore = catalogoStore;
        this.eventPublisher = eventPublisher;
    }

    @Auditable(operacao = "TRANSFERIR", recurso = "bem_patrimonial")
    public Transferencia transferirBem(String bemId, Long localDestinoId,
                                       CoordenadaGeografica coordenadaDestino,
                                       LocalDate data, String usuarioId) {
        var bem = bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        BemService.resolverEValidarUgDoLocal(catalogoStore, localDestinoId, bem.getUnidadeGestoraId());
        Long localOrigemId = bem.getLocalId();
        CoordenadaGeografica coordenadaOrigem = bem.getCoordenada();
        bem.transferir(localDestinoId, coordenadaDestino);
        bemStore.updateBem(bem, bem.getVersion());
        var t = new Transferencia(null, 0, bemId, localOrigemId, localDestinoId,
                coordenadaOrigem, coordenadaDestino, data, usuarioId, null, Transferencia.Situacao.EM_TRANSITO);
        movimentacaoStore.saveTransferencia(t);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new GrafoSyncService.PatrimonioGrafoSyncEvent(
                    null,
                    new GrafoInteligenciaPort.ArestaTransferencia(
                            t.getId(), t.getBemId(), t.getLocalOrigemId(), t.getLocalDestinoId(),
                            t.getData(), t.getSituacao().name(), t.getUsuarioId()),
                    null));
        }
        return t;
    }

    @Auditable(operacao = "ACEITAR_TRANSFERENCIA", recurso = "bem_patrimonial")
    public Transferencia aceitarTransferencia(Long transferenciaId, int version) {
        var t = movimentacaoStore.findTransferenciaById(transferenciaId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("transferência não encontrada"));
        t.receber();
        movimentacaoStore.updateTransferencia(t, version);
        return t;
    }

    @Auditable(operacao = "RECUSAR_TRANSFERENCIA", recurso = "bem_patrimonial")
    public Transferencia recusarTransferencia(Long transferenciaId, int version) {
        var t = movimentacaoStore.findTransferenciaById(transferenciaId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("transferência não encontrada"));
        t.recusar();
        movimentacaoStore.updateTransferencia(t, version);
        return t;
    }

    public List<Transferencia> historicoTransferencias(String bemId) {
        bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return movimentacaoStore.findTransferenciasByBem(bemId);
    }

    @Auditable(operacao = "BAIXAR", recurso = "bem_patrimonial")
    public Baixa baixarBem(String bemId, String usuarioId,
                           Baixa.Modalidade modalidade, String processo,
                           String laudoAta, BigDecimal valorContabil) {
        if (movimentacaoStore.existsBaixaByBem(bemId))
            throw new PatrimonioService.BemJaCadastrado("bem já possui baixa registrada");
        var bem = bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        bem.baixar();
        bemStore.updateBem(bem, bem.getVersion());
        var baixa = new Baixa(null, 0, bemId, LocalDate.now(), LocalTime.now(),
                usuarioId, modalidade, processo, laudoAta, valorContabil);
        movimentacaoStore.saveBaixa(baixa);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new GrafoSyncService.PatrimonioGrafoSyncEvent(
                    null, null,
                    new GrafoInteligenciaPort.NoBaixa(
                            baixa.getId(), baixa.getBemId(), baixa.getData(),
                            baixa.getModalidade() != null ? baixa.getModalidade().name() : null,
                            baixa.getProcessoAdministrativo(), baixa.getValorContabilBaixado(), baixa.getUsuarioId())));
        }
        return baixa;
    }

    public Baixa baixarBem(String bemId, String usuarioId) {
        return baixarBem(bemId, usuarioId, null, null, null, null);
    }

    public Baixa findBaixaByBem(String bemId) {
        bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return movimentacaoStore.findBaixaByBem(bemId).orElseThrow(() ->
                new PatrimonioService.RecursoNaoEncontrado("baixa não registrada para este bem"));
    }
}
