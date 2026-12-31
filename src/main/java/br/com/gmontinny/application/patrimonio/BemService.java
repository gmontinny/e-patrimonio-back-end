package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import br.com.gmontinny.application.inteligencia.GrafoSyncService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.catalogo.Local;
import br.com.gmontinny.domain.catalogo.Secretaria;
import br.com.gmontinny.domain.catalogo.Setor;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * Serviço de aplicação coeso para o agregado {@link BemPatrimonial}:
 * tombamento, consulta paginada/espacial, manutenção cadastral e remoção controlada.
 */
@Service
public class BemService {

    private final BemStore bemStore;
    private final MovimentacaoStore movimentacaoStore;
    private final CatalogoStore catalogoStore;
    private final ApplicationEventPublisher eventPublisher;

    public BemService(BemStore bemStore, MovimentacaoStore movimentacaoStore) {
        this(bemStore, movimentacaoStore, null, null);
    }

    public BemService(BemStore bemStore,
                      MovimentacaoStore movimentacaoStore,
                      ApplicationEventPublisher eventPublisher) {
        this(bemStore, movimentacaoStore, null, eventPublisher);
    }

    @Autowired
    public BemService(BemStore bemStore,
                      MovimentacaoStore movimentacaoStore,
                      CatalogoStore catalogoStore,
                      ApplicationEventPublisher eventPublisher) {
        this.bemStore = bemStore;
        this.movimentacaoStore = movimentacaoStore;
        this.catalogoStore = catalogoStore;
        this.eventPublisher = eventPublisher;
    }

    public BemPatrimonial findBem(String id) {
        return bemStore.findBem(id).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
    }

    public List<BemPatrimonial> listarBens() {
        return bemStore.findAllBens();
    }

    public BemStore.PaginaBens listarBensPaginado(BemStore.FiltrosBem filtros, int page, int size, String sort) {
        return bemStore.findBensPaginado(filtros, page, size, sort);
    }

    @Auditable(operacao = "CRIAR", recurso = "bem_patrimonial")
    public void cadastrarBem(String id, String serial, BemPatrimonial.Situacao situacao,
                             String observacao, String imagem,
                             Long materialId, Long modeloId,
                             Long fornecedorId, Long localId) {
        cadastrarBemCompleto(id, serial, situacao, observacao, imagem,
                materialId, modeloId, fornecedorId, localId,
                null, null, null, null, null, null, null, null, null, null, true);
    }

    @Auditable(operacao = "CRIAR", recurso = "bem_patrimonial")
    public void cadastrarBemCompleto(String id, String serial, BemPatrimonial.Situacao situacao,
                                     String observacao, String imagem,
                                     Long materialId, Long modeloId,
                                     Long fornecedorId, Long localId,
                                     CoordenadaGeografica coordenada,
                                     Long unidadeGestoraId, String contaPcasp,
                                     BemPatrimonial.TipoIncorporacao tipoIncorporacao,
                                     LocalDate dataAquisicao, String numeroEmpenho,
                                     String notaFiscal, String processoAdministrativo,
                                     BemPatrimonial.EstadoConservacao estadoConservacao,
                                     BemPatrimonial.ClassificacaoInservibilidade classificacaoInservibilidade,
                                     boolean depreciavel) {
        if (bemStore.existsBem(id)) throw new PatrimonioService.BemJaCadastrado("número de patrimônio já cadastrado");
        if (serial != null && !serial.isBlank() && bemStore.existsSerial(serial))
            throw new PatrimonioService.BemJaCadastrado("serial já cadastrado");
        Long ugResolvida = resolverEValidarUgDoLocal(catalogoStore, localId, unidadeGestoraId);
        var bem = new BemPatrimonial(id, 0, serial, situacao, false, observacao, imagem,
                materialId, modeloId, fornecedorId, localId, coordenada,
                ugResolvida, contaPcasp, tipoIncorporacao, dataAquisicao,
                numeroEmpenho, notaFiscal, processoAdministrativo, estadoConservacao, depreciavel);
        if (classificacaoInservibilidade != null) {
            bem.classificarInservibilidade(classificacaoInservibilidade);
        }
        bemStore.saveBem(bem);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new GrafoSyncService.PatrimonioGrafoSyncEvent(
                    new GrafoInteligenciaPort.NoBem(
                            bem.getId(), bem.getSerial(), bem.getSituacao().name(), bem.isStatusBaixa(),
                            bem.getContaPcasp(), bem.getNotaFiscal(), bem.getProcessoAdministrativo(),
                            bem.getDataAquisicao(), bem.getUnidadeGestoraId(), bem.getLocalId(),
                            bem.getFornecedorId(), null),
                    null, null));
        }
    }

    @Auditable(operacao = "ALTERAR", recurso = "bem_patrimonial")
    public void alterarBem(String id, BemPatrimonial.Situacao situacao,
                           String serial, String observacao, String imagem, int version) {
        alterarBemCompleto(id, situacao, serial, observacao, imagem, null, null, version);
    }

    @Auditable(operacao = "ALTERAR", recurso = "bem_patrimonial")
    public void alterarBemCompleto(String id, BemPatrimonial.Situacao situacao,
                                   String serial, String observacao, String imagem,
                                   BemPatrimonial.EstadoConservacao estadoConservacao,
                                   BemPatrimonial.ClassificacaoInservibilidade classificacaoInservibilidade,
                                   int version) {
        var bem = bemStore.findBem(id).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        bem.atualizar(situacao, serial, observacao, imagem);
        if (estadoConservacao != null) {
            bem.classificarConservacao(estadoConservacao);
        }
        if (classificacaoInservibilidade != null) {
            bem.classificarInservibilidade(classificacaoInservibilidade);
        }
        bemStore.updateBem(bem, version);
    }

    public List<BemStore.BemProximo> buscarBensProximos(double lat, double lon, double raioMetros) {
        if (raioMetros <= 0 || raioMetros > 500_000) {
            throw new IllegalArgumentException("raioMetros deve estar entre 1 e 500000 metros");
        }
        new CoordenadaGeografica(lat, lon);
        return bemStore.findBensProximos(lat, lon, raioMetros);
    }

    @Auditable(operacao = "REMOVER", recurso = "bem_patrimonial")
    public void removerBem(String id, int version) {
        var bem = bemStore.findBem(id).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) throw new IllegalStateException("bem tombado não pode ser excluído fisicamente; registre uma baixa formal");
        if (movimentacaoStore.existsBaixaByBem(id)) throw new IllegalStateException("bem tombado não pode ser excluído fisicamente; registre uma baixa formal");
        bemStore.deleteBem(id, version);
    }

    /**
     * Valida a consistência hierárquica {@code Local → Setor → Secretaria → UnidadeGestora}.
     * Quando o local pertence a uma secretaria vinculada a uma UG:
     * - se {@code ugInformada} for informada e divergir, lança {@link IllegalArgumentException} (HTTP 422);
     * - se {@code ugInformada} for omitida, preenche automaticamente com a UG da hierarquia do local.
     */
    static Long resolverEValidarUgDoLocal(CatalogoStore catalogoStore, Long localId, Long ugInformada) {
        if (catalogoStore == null || localId == null) {
            return ugInformada;
        }
        Long ugDaHierarquia = catalogoStore.findLocal(localId)
                .map(Local::getSetorId)
                .flatMap(catalogoStore::findSetor)
                .map(Setor::getSecretariaId)
                .flatMap(catalogoStore::findSecretaria)
                .map(Secretaria::getUnidadeGestoraId)
                .orElse(null);

        if (ugDaHierarquia != null) {
            if (ugInformada != null && !ugDaHierarquia.equals(ugInformada)) {
                throw new IllegalArgumentException(
                        "Unidade Gestora informada (" + ugInformada + ") diverge da Unidade Gestora ("
                                + ugDaHierarquia + ") vinculada à secretaria do local " + localId);
            }
            return ugDaHierarquia;
        }
        return ugInformada;
    }
}
