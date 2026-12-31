package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import br.com.gmontinny.application.inteligencia.GrafoSyncService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.*;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
public class PatrimonioService {

    private final PatrimonioStore store;
    private final ApplicationEventPublisher eventPublisher;

    public PatrimonioService(PatrimonioStore store) {
        this(store, null);
    }

    @Autowired
    public PatrimonioService(PatrimonioStore store, ApplicationEventPublisher eventPublisher) {
        this.store = store;
        this.eventPublisher = eventPublisher;
    }

    private void publicarEventoGrafo(GrafoSyncService.PatrimonioGrafoSyncEvent event) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(event);
        }
    }

    public BemPatrimonial findBem(String id) {
        return store.findBem(id).orElseThrow(BemNaoEncontrado::new);
    }

    public List<BemPatrimonial> listarBens() {
        return store.findAllBens();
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
        if (store.existsBem(id)) throw new BemJaCadastrado("número de patrimônio já cadastrado");
        if (serial != null && !serial.isBlank() && store.existsSerial(serial))
            throw new BemJaCadastrado("serial já cadastrado");
        var bem = new BemPatrimonial(id, 0, serial, situacao, false, observacao, imagem,
                materialId, modeloId, fornecedorId, localId, coordenada,
                unidadeGestoraId, contaPcasp, tipoIncorporacao, dataAquisicao,
                numeroEmpenho, notaFiscal, processoAdministrativo, estadoConservacao, depreciavel);
        if (classificacaoInservibilidade != null) {
            bem.classificarInservibilidade(classificacaoInservibilidade);
        }
        store.saveBem(bem);
        publicarEventoGrafo(new GrafoSyncService.PatrimonioGrafoSyncEvent(
                new GrafoInteligenciaPort.NoBem(
                        bem.getId(), bem.getSerial(), bem.getSituacao().name(), bem.isStatusBaixa(),
                        bem.getContaPcasp(), bem.getNotaFiscal(), bem.getProcessoAdministrativo(),
                        bem.getDataAquisicao(), bem.getUnidadeGestoraId(), bem.getLocalId(),
                        bem.getFornecedorId(), null),
                null, null));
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
        var bem = store.findBem(id).orElseThrow(BemNaoEncontrado::new);
        bem.atualizar(situacao, serial, observacao, imagem);
        if (estadoConservacao != null) {
            bem.classificarConservacao(estadoConservacao);
        }
        if (classificacaoInservibilidade != null) {
            bem.classificarInservibilidade(classificacaoInservibilidade);
        }
        store.updateBem(bem, version);
    }

    public List<PatrimonioStore.BemProximo> buscarBensProximos(double lat, double lon, double raioMetros) {
        if (raioMetros <= 0 || raioMetros > 500_000) {
            throw new IllegalArgumentException("raioMetros deve estar entre 1 e 500000 metros");
        }
        new CoordenadaGeografica(lat, lon);
        return store.findBensProximos(lat, lon, raioMetros);
    }

    @Auditable(operacao = "REMOVER", recurso = "bem_patrimonial")
    public void removerBem(String id, int version) {
        var bem = store.findBem(id).orElseThrow(BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) throw new IllegalStateException("bem tombado não pode ser excluído fisicamente; registre uma baixa formal");
        if (store.existsBaixaByBem(id)) throw new IllegalStateException("bem tombado não pode ser excluído fisicamente; registre uma baixa formal");
        store.deleteBem(id, version);
    }

    @Auditable(operacao = "TRANSFERIR", recurso = "bem_patrimonial")
    public Transferencia transferirBem(String bemId, Long localDestinoId,
                                       CoordenadaGeografica coordenadaDestino,
                                       LocalDate data, String usuarioId) {
        var bem = store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        Long localOrigemId = bem.getLocalId();
        CoordenadaGeografica coordenadaOrigem = bem.getCoordenada();
        bem.transferir(localDestinoId, coordenadaDestino);
        store.updateBem(bem, bem.getVersion());
        var t = new Transferencia(null, 0, bemId, localOrigemId, localDestinoId,
                coordenadaOrigem, coordenadaDestino, data, usuarioId, null, Transferencia.Situacao.EM_TRANSITO);
        store.saveTransferencia(t);
        publicarEventoGrafo(new GrafoSyncService.PatrimonioGrafoSyncEvent(
                null,
                new GrafoInteligenciaPort.ArestaTransferencia(
                        t.getId(), t.getBemId(), t.getLocalOrigemId(), t.getLocalDestinoId(),
                        t.getData(), t.getSituacao().name(), t.getUsuarioId()),
                null));
        return t;
    }

    @Auditable(operacao = "ACEITAR_TRANSFERENCIA", recurso = "bem_patrimonial")
    public Transferencia aceitarTransferencia(Long transferenciaId, int version) {
        var t = store.findTransferenciaById(transferenciaId)
                .orElseThrow(() -> new RecursoNaoEncontrado("transferência não encontrada"));
        t.receber();
        store.updateTransferencia(t, version);
        return t;
    }

    @Auditable(operacao = "RECUSAR_TRANSFERENCIA", recurso = "bem_patrimonial")
    public Transferencia recusarTransferencia(Long transferenciaId, int version) {
        var t = store.findTransferenciaById(transferenciaId)
                .orElseThrow(() -> new RecursoNaoEncontrado("transferência não encontrada"));
        t.recusar();
        store.updateTransferencia(t, version);
        return t;
    }

    public List<Transferencia> historicoTransferencias(String bemId) {
        store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        return store.findTransferenciasByBem(bemId);
    }

    @Auditable(operacao = "BAIXAR", recurso = "bem_patrimonial")
    public Baixa baixarBem(String bemId, String usuarioId,
                           Baixa.Modalidade modalidade, String processo,
                           String laudoAta, BigDecimal valorContabil) {
        if (store.existsBaixaByBem(bemId)) throw new BemJaCadastrado("bem já possui baixa registrada");
        var bem = store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        bem.baixar();
        store.updateBem(bem, bem.getVersion());
        var baixa = new Baixa(null, 0, bemId, LocalDate.now(), LocalTime.now(),
                usuarioId, modalidade, processo, laudoAta, valorContabil);
        store.saveBaixa(baixa);
        publicarEventoGrafo(new GrafoSyncService.PatrimonioGrafoSyncEvent(
                null, null,
                new GrafoInteligenciaPort.NoBaixa(
                        baixa.getId(), baixa.getBemId(), baixa.getData(),
                        baixa.getModalidade() != null ? baixa.getModalidade().name() : null,
                        baixa.getProcessoAdministrativo(), baixa.getValorContabilBaixado(), baixa.getUsuarioId())));
        return baixa;
    }

    /** Sobrecarga legado — mantém compatibilidade com testes existentes */
    public Baixa baixarBem(String bemId, String usuarioId) {
        return baixarBem(bemId, usuarioId, null, null, null, null);
    }

    public Baixa findBaixaByBem(String bemId) {
        store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        return store.findBaixaByBem(bemId).orElseThrow(() ->
                new RecursoNaoEncontrado("baixa não registrada para este bem"));
    }

    @Auditable(operacao = "CONFIGURAR_DEPRECIACAO", recurso = "bem_patrimonial")
    public ParametroDepreciacao configurarDepreciacao(String bemId, BigDecimal valorAquisicao,
                                                      BigDecimal valorResidual, int vidaUtilMeses,
                                                      YearMonth inicioDepreciacao) {
        var bem = store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) throw new IllegalStateException("bem com baixa não pode ser configurado para depreciação");
        var param = new ParametroDepreciacao(bemId, valorAquisicao, valorResidual,
                vidaUtilMeses, inicioDepreciacao);
        store.findParametroDepreciacao(bemId).ifPresentOrElse(
                existing -> store.updateParametroDepreciacao(
                        new ParametroDepreciacao(existing.getId(), existing.getVersion(),
                                bemId, valorAquisicao, valorResidual, vidaUtilMeses, inicioDepreciacao),
                        existing.getVersion()),
                () -> store.saveParametroDepreciacao(param));
        return param;
    }

    public ParametroDepreciacao findParametroDepreciacao(String bemId) {
        store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        return store.findParametroDepreciacao(bemId).orElseThrow(() ->
                new RecursoNaoEncontrado("parâmetros de depreciação não configurados para este bem"));
    }

    @Auditable(operacao = "APURAR_DEPRECIACAO", recurso = "bem_patrimonial")
    public LancamentoDepreciacao apurarDepreciacao(String bemId, YearMonth competencia) {
        var bem = store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) throw new IllegalStateException("bem com baixa não pode ser depreciado");
        if (!bem.isDepreciavel()) throw new IllegalStateException("bem marcado como não depreciável (NBC TSP 07)");
        var param = store.findParametroDepreciacao(bemId).orElseThrow(() ->
                new RecursoNaoEncontrado("parâmetros de depreciação não configurados"));
        if (!competencia.isBefore(param.getInicioDepreciacao().plusMonths(param.getVidaUtilMeses())))
            throw new IllegalStateException("bem já totalmente depreciado");
        if (competencia.isBefore(param.getInicioDepreciacao()))
            throw new IllegalArgumentException("competência anterior ao início da depreciação");
        String competenciaStr = competencia.toString();
        if (store.existsLancamento(bemId, competenciaStr))
            throw new BemJaCadastrado("depreciação já apurada para esta competência");
        var lancamentos = store.findLancamentosByBem(bemId);
        // Recálculo prospectivo (NBC TSP 07): considera apenas lançamentos a partir do início vigente
        BigDecimal acumuladaAnterior = lancamentos.stream()
                .filter(l -> !l.getCompetencia().isBefore(param.getInicioDepreciacao()))
                .map(LancamentoDepreciacao::getDepreciacaoAcumulada)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        BigDecimal depreciavel = param.getValorAquisicao().subtract(param.getValorResidual());
        boolean ultimaParcela = !competencia.plusMonths(1)
                .isBefore(param.getInicioDepreciacao().plusMonths(param.getVidaUtilMeses()));
        BigDecimal novaAcumulada = ultimaParcela
                ? depreciavel
                : acumuladaAnterior.add(param.taxaMensal()).min(depreciavel);
        BigDecimal periodo = novaAcumulada.subtract(acumuladaAnterior);
        var lancamento = new LancamentoDepreciacao(bemId, competencia, periodo,
                novaAcumulada, param.getValorResidual(), param.getValorAquisicao());
        store.saveLancamento(lancamento);
        return lancamento;
    }

    public List<LancamentoDepreciacao> historicoDepreciacao(String bemId) {
        store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        return store.findLancamentosByBem(bemId);
    }

    public List<LancamentoDepreciacao> simularDepreciacao(String bemId) {
        var bem = store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        var param = store.findParametroDepreciacao(bemId).orElseThrow(() ->
                new RecursoNaoEncontrado("parâmetros de depreciação não configurados"));
        List<LancamentoDepreciacao> simulacao = new ArrayList<>();
        BigDecimal acumulada = BigDecimal.ZERO;
        BigDecimal depreciavel = param.getValorAquisicao().subtract(param.getValorResidual());
        int meses = param.getVidaUtilMeses();
        for (int i = 0; i < meses; i++) {
            YearMonth comp = param.getInicioDepreciacao().plusMonths(i);
            boolean ultima = (i == meses - 1);
            BigDecimal novaAcumulada = ultima
                    ? depreciavel
                    : acumulada.add(param.taxaMensal()).min(depreciavel);
            BigDecimal periodo = novaAcumulada.subtract(acumulada);
            simulacao.add(new LancamentoDepreciacao(bemId, comp, periodo,
                    novaAcumulada, param.getValorResidual(), param.getValorAquisicao()));
            acumulada = novaAcumulada;
            if (acumulada.compareTo(depreciavel) >= 0) break;
        }
        return simulacao;
    }

    // --- Ente e UnidadeGestora ---

    @Auditable(operacao = "CRIAR", recurso = "ente")
    public Ente criarEnte(String nome, String uf, String codigoIbge,
                          Ente.Esfera esfera, String cnpj) {
        return store.saveEnte(new Ente(nome, uf, codigoIbge, esfera, cnpj));
    }

    @Auditable(operacao = "ALTERAR", recurso = "ente")
    public Ente alterarEnte(Long id, String nome, String uf, String codigoIbge,
                            Ente.Esfera esfera, String cnpj, int version) {
        var ente = store.findEnte(id).orElseThrow(() -> new RecursoNaoEncontrado("ente não encontrado"));
        ente.atualizar(nome, uf, codigoIbge, esfera, cnpj);
        return store.updateEnte(ente, version);
    }

    public Ente findEnte(Long id) {
        return store.findEnte(id).orElseThrow(() -> new RecursoNaoEncontrado("ente não encontrado"));
    }

    public List<Ente> listarEntes() { return store.findAllEntes(); }

    @Auditable(operacao = "CRIAR", recurso = "unidade_gestora")
    public UnidadeGestora criarUnidadeGestora(Long enteId, String codigo, String nome) {
        store.findEnte(enteId).orElseThrow(() -> new RecursoNaoEncontrado("ente não encontrado"));
        return store.saveUnidadeGestora(new UnidadeGestora(enteId, codigo, nome));
    }

    @Auditable(operacao = "ALTERAR", recurso = "unidade_gestora")
    public UnidadeGestora alterarUnidadeGestora(Long enteId, Long ugId, String codigo, String nome, int version) {
        store.findEnte(enteId).orElseThrow(() -> new RecursoNaoEncontrado("ente não encontrado"));
        var ug = store.findUnidadeGestora(ugId)
                .orElseThrow(() -> new RecursoNaoEncontrado("unidade gestora não encontrada"));
        if (!enteId.equals(ug.getEnteId())) {
            throw new RecursoNaoEncontrado("unidade gestora não pertence ao ente informado");
        }
        ug.atualizar(codigo, nome);
        return store.updateUnidadeGestora(ug, version);
    }

    public UnidadeGestora findUnidadeGestora(Long id) {
        return store.findUnidadeGestora(id)
                .orElseThrow(() -> new RecursoNaoEncontrado("unidade gestora não encontrada"));
    }

    public List<UnidadeGestora> listarUnidadesGestoras(Long enteId) {
        return store.findUnidadesGestorasByEnte(enteId);
    }

    // --- TermoResponsabilidade ---

    @Auditable(operacao = "EMITIR_TERMO", recurso = "bem_patrimonial")
    public TermoResponsabilidade emitirTermo(String bemId, String guardiaoUserId, LocalDate dataEmissao) {
        store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        store.findTermoVigenteByBem(bemId).ifPresent(t -> {
            t.encerrar(dataEmissao.minusDays(1));
            store.updateTermoResponsabilidade(t, t.getVersion());
        });
        var termo = new TermoResponsabilidade(bemId, guardiaoUserId, dataEmissao);
        store.saveTermoResponsabilidade(termo);
        return termo;
    }

    @Auditable(operacao = "ENCERRAR_TERMO", recurso = "bem_patrimonial")
    public TermoResponsabilidade encerrarTermo(String bemId, LocalDate dataEncerramento, int version) {
        var termo = store.findTermoVigenteByBem(bemId)
                .orElseThrow(() -> new RecursoNaoEncontrado("termo vigente não encontrado"));
        termo.encerrar(dataEncerramento);
        store.updateTermoResponsabilidade(termo, version);
        return termo;
    }

    public List<TermoResponsabilidade> historicoTermos(String bemId) {
        store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        return store.findTermosByBem(bemId);
    }

    // --- InventarioAnual ---

    @Auditable(operacao = "CRIAR", recurso = "inventario")
    public InventarioAnual criarInventario(Long ugId, int exercicio,
                                           String numeroPortaria, LocalDate dataInicio) {
        store.findUnidadeGestora(ugId)
                .orElseThrow(() -> new RecursoNaoEncontrado("unidade gestora não encontrada"));
        if (store.findInventarioByUgExercicio(ugId, exercicio).isPresent())
            throw new BemJaCadastrado("inventário já existe para este exercício");
        return store.saveInventario(new InventarioAnual(ugId, exercicio, numeroPortaria, dataInicio));
    }

    public InventarioAnual findInventario(Long id) {
        return store.findInventario(id)
                .orElseThrow(() -> new RecursoNaoEncontrado("inventário não encontrado"));
    }

    public List<InventarioAnual> listarInventarios(Long unidadeGestoraId, Integer exercicio) {
        return store.findAllInventarios().stream()
                .filter(i -> unidadeGestoraId == null || unidadeGestoraId.equals(i.getUnidadeGestoraId()))
                .filter(i -> exercicio == null || exercicio.equals(i.getExercicio()))
                .toList();
    }

    @Auditable(operacao = "INICIAR_INVENTARIO", recurso = "inventario")
    public InventarioAnual iniciarInventario(Long id, int version) {
        var inv = store.findInventario(id)
                .orElseThrow(() -> new RecursoNaoEncontrado("inventário não encontrado"));
        inv.iniciar();
        store.updateInventario(inv, version);
        return inv;
    }

    @Auditable(operacao = "ENCERRAR_INVENTARIO", recurso = "inventario")
    public InventarioAnual encerrarInventario(Long id, LocalDate dataEncerramento, int version) {
        var inv = store.findInventario(id)
                .orElseThrow(() -> new RecursoNaoEncontrado("inventário não encontrado"));
        inv.encerrar(dataEncerramento);
        store.updateInventario(inv, version);
        return inv;
    }

    @Auditable(operacao = "REGISTRAR_ITEM_INVENTARIO", recurso = "inventario")
    public InventarioAnual.ItemInventario registrarItem(Long inventarioId, String bemId,
                                                        InventarioAnual.ResultadoItem resultado,
                                                        String observacao) {
        store.findInventario(inventarioId)
                .orElseThrow(() -> new RecursoNaoEncontrado("inventário não encontrado"));
        var item = new InventarioAnual.ItemInventario(null, inventarioId, bemId, resultado, observacao);
        store.saveItemInventario(item);
        return item;
    }

    public List<InventarioAnual.ItemInventario> itensInventario(Long inventarioId) {
        store.findInventario(inventarioId)
                .orElseThrow(() -> new RecursoNaoEncontrado("inventário não encontrado"));
        return store.findItensByInventario(inventarioId);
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
