package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Fachada de compatibilidade do Bounded Context de Patrimônio.
 * A lógica de negócio reside integralmente nos 6 serviços coesos por subdomínio DDD:
 * {@link BemService}, {@link MovimentacaoService}, {@link DepreciacaoService},
 * {@link EnteService}, {@link TermoResponsabilidadeService} e {@link InventarioService}.
 */
@Service
public class PatrimonioService {

    private final BemService bemService;
    private final MovimentacaoService movimentacaoService;
    private final DepreciacaoService depreciacaoService;
    private final EnteService enteService;
    private final TermoResponsabilidadeService termoService;
    private final InventarioService inventarioService;

    @Autowired
    public PatrimonioService(BemService bemService,
                             MovimentacaoService movimentacaoService,
                             DepreciacaoService depreciacaoService,
                             EnteService enteService,
                             TermoResponsabilidadeService termoService,
                             InventarioService inventarioService) {
        this.bemService = bemService;
        this.movimentacaoService = movimentacaoService;
        this.depreciacaoService = depreciacaoService;
        this.enteService = enteService;
        this.termoService = termoService;
        this.inventarioService = inventarioService;
    }

    /** Construtor de compatibilidade para testes unitários que mockam {@link PatrimonioStore}. */
    public PatrimonioService(PatrimonioStore store) {
        this(store, null);
    }

    public PatrimonioService(PatrimonioStore store, ApplicationEventPublisher eventPublisher) {
        this(new BemService(store, store, eventPublisher),
                new MovimentacaoService(store, store, eventPublisher),
                new DepreciacaoService(store, store),
                new EnteService(store),
                new TermoResponsabilidadeService(store, store),
                new InventarioService(store, store));
    }

    // --- Bens ---
    public BemPatrimonial findBem(String id) { return bemService.findBem(id); }
    public List<BemPatrimonial> listarBens() { return bemService.listarBens(); }
    public BemStore.PaginaBens listarBensPaginado(BemStore.FiltrosBem filtros, int page, int size, String sort) {
        return bemService.listarBensPaginado(filtros, page, size, sort);
    }
    public void cadastrarBem(String id, String serial, BemPatrimonial.Situacao situacao,
                             String observacao, String imagem,
                             Long materialId, Long modeloId,
                             Long fornecedorId, Long localId) {
        bemService.cadastrarBem(id, serial, situacao, observacao, imagem, materialId, modeloId, fornecedorId, localId);
    }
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
        bemService.cadastrarBemCompleto(id, serial, situacao, observacao, imagem,
                materialId, modeloId, fornecedorId, localId, coordenada,
                unidadeGestoraId, contaPcasp, tipoIncorporacao, dataAquisicao,
                numeroEmpenho, notaFiscal, processoAdministrativo, estadoConservacao,
                classificacaoInservibilidade, depreciavel);
    }
    public void alterarBem(String id, BemPatrimonial.Situacao situacao,
                           String serial, String observacao, String imagem, int version) {
        bemService.alterarBem(id, situacao, serial, observacao, imagem, version);
    }
    public void alterarBemCompleto(String id, BemPatrimonial.Situacao situacao,
                                   String serial, String observacao, String imagem,
                                   BemPatrimonial.EstadoConservacao estadoConservacao,
                                   BemPatrimonial.ClassificacaoInservibilidade classificacaoInservibilidade,
                                   int version) {
        bemService.alterarBemCompleto(id, situacao, serial, observacao, imagem, estadoConservacao, classificacaoInservibilidade, version);
    }
    public List<BemStore.BemProximo> buscarBensProximos(double lat, double lon, double raioMetros) {
        return bemService.buscarBensProximos(lat, lon, raioMetros);
    }
    public void removerBem(String id, int version) { bemService.removerBem(id, version); }

    // --- Movimentações (Transferências e Baixas) ---
    public Transferencia transferirBem(String bemId, Long localDestinoId,
                                       CoordenadaGeografica coordenadaDestino,
                                       LocalDate data, String usuarioId) {
        return movimentacaoService.transferirBem(bemId, localDestinoId, coordenadaDestino, data, usuarioId);
    }
    public Transferencia aceitarTransferencia(Long transferenciaId, int version) {
        return movimentacaoService.aceitarTransferencia(transferenciaId, version);
    }
    public Transferencia recusarTransferencia(Long transferenciaId, int version) {
        return movimentacaoService.recusarTransferencia(transferenciaId, version);
    }
    public List<Transferencia> historicoTransferencias(String bemId) {
        return movimentacaoService.historicoTransferencias(bemId);
    }
    public Baixa baixarBem(String bemId, String usuarioId,
                           Baixa.Modalidade modalidade, String processo,
                           String laudoAta, BigDecimal valorContabil) {
        return movimentacaoService.baixarBem(bemId, usuarioId, modalidade, processo, laudoAta, valorContabil);
    }
    public Baixa baixarBem(String bemId, String usuarioId) {
        return movimentacaoService.baixarBem(bemId, usuarioId);
    }
    public Baixa findBaixaByBem(String bemId) { return movimentacaoService.findBaixaByBem(bemId); }

    // --- Depreciação ---
    public ParametroDepreciacao configurarDepreciacao(String bemId, BigDecimal valorAquisicao,
                                                      BigDecimal valorResidual, int vidaUtilMeses,
                                                      YearMonth inicioDepreciacao) {
        return depreciacaoService.configurarDepreciacao(bemId, valorAquisicao, valorResidual, vidaUtilMeses, inicioDepreciacao);
    }
    public ParametroDepreciacao findParametroDepreciacao(String bemId) {
        return depreciacaoService.findParametroDepreciacao(bemId);
    }
    public LancamentoDepreciacao apurarDepreciacao(String bemId, YearMonth competencia) {
        return depreciacaoService.apurarDepreciacao(bemId, competencia);
    }
    public List<LancamentoDepreciacao> historicoDepreciacao(String bemId) {
        return depreciacaoService.historicoDepreciacao(bemId);
    }
    public List<LancamentoDepreciacao> simularDepreciacao(String bemId) {
        return depreciacaoService.simularDepreciacao(bemId);
    }

    // --- Entes e UGs ---
    public Ente criarEnte(String nome, String uf, String codigoIbge, Ente.Esfera esfera, String cnpj) {
        return enteService.criarEnte(nome, uf, codigoIbge, esfera, cnpj);
    }
    public Ente alterarEnte(Long id, String nome, String uf, String codigoIbge, Ente.Esfera esfera, String cnpj, int version) {
        return enteService.alterarEnte(id, nome, uf, codigoIbge, esfera, cnpj, version);
    }
    public Ente findEnte(Long id) { return enteService.findEnte(id); }
    public List<Ente> listarEntes() { return enteService.listarEntes(); }
    public UnidadeGestora criarUnidadeGestora(Long enteId, String codigo, String nome) {
        return enteService.criarUnidadeGestora(enteId, codigo, nome);
    }
    public UnidadeGestora alterarUnidadeGestora(Long enteId, Long ugId, String codigo, String nome, int version) {
        return enteService.alterarUnidadeGestora(enteId, ugId, codigo, nome, version);
    }
    public UnidadeGestora findUnidadeGestora(Long id) { return enteService.findUnidadeGestora(id); }
    public List<UnidadeGestora> listarUnidadesGestoras(Long enteId) { return enteService.listarUnidadesGestoras(enteId); }

    // --- Termos ---
    public TermoResponsabilidade emitirTermo(String bemId, String guardiaoUserId, LocalDate dataEmissao) {
        return termoService.emitirTermo(bemId, guardiaoUserId, dataEmissao);
    }
    public TermoResponsabilidade encerrarTermo(String bemId, LocalDate dataEncerramento, int version) {
        return termoService.encerrarTermo(bemId, dataEncerramento, version);
    }
    public List<TermoResponsabilidade> historicoTermos(String bemId) {
        return termoService.historicoTermos(bemId);
    }

    // --- Inventário ---
    public InventarioAnual criarInventario(Long ugId, int exercicio, String numeroPortaria, LocalDate dataInicio) {
        return inventarioService.criarInventario(ugId, exercicio, numeroPortaria, dataInicio);
    }
    public InventarioAnual findInventario(Long id) { return inventarioService.findInventario(id); }
    public List<InventarioAnual> listarInventarios(Long unidadeGestoraId, Integer exercicio) {
        return inventarioService.listarInventarios(unidadeGestoraId, exercicio);
    }
    public InventarioAnual iniciarInventario(Long id, int version) { return inventarioService.iniciarInventario(id, version); }
    public InventarioAnual encerrarInventario(Long id, LocalDate dataEncerramento, int version) {
        return inventarioService.encerrarInventario(id, dataEncerramento, version);
    }
    public InventarioAnual.ItemInventario registrarItem(Long inventarioId, String bemId,
                                                        InventarioAnual.ResultadoItem resultado, String observacao) {
        return inventarioService.registrarItem(inventarioId, bemId, resultado, observacao);
    }
    public List<InventarioAnual.ItemInventario> itensInventario(Long inventarioId) {
        return inventarioService.itensInventario(inventarioId);
    }

    public static class BemNaoEncontrado extends RuntimeException {
        public BemNaoEncontrado() { super("bem patrimonial não encontrado"); }
    }

    public static class BemJaCadastrado extends RuntimeException {
        public BemJaCadastrado(String msg) { super(msg); }
    }

    public static class RecursoNaoEncontrado extends RuntimeException {
        public RecursoNaoEncontrado(String msg) { super(msg); }
    }
}
