package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
public class PatrimonioService {

    private final PatrimonioStore store;

    public PatrimonioService(PatrimonioStore store) { this.store = store; }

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
        if (store.existsBem(id)) throw new BemJaCadastrado("número de patrimônio já cadastrado");
        if (serial != null && !serial.isBlank() && store.existsSerial(serial))
            throw new BemJaCadastrado("serial já cadastrado");
        store.saveBem(new BemPatrimonial(id, serial, situacao, observacao, imagem,
                materialId, modeloId, fornecedorId, localId));
    }

    @Auditable(operacao = "ALTERAR", recurso = "bem_patrimonial")
    public void alterarBem(String id, BemPatrimonial.Situacao situacao,
                           String serial, String observacao, String imagem, int version) {
        var bem = store.findBem(id).orElseThrow(BemNaoEncontrado::new);
        bem.atualizar(situacao, serial, observacao, imagem);
        store.updateBem(bem, version);
    }

    @Auditable(operacao = "REMOVER", recurso = "bem_patrimonial")
    public void removerBem(String id, int version) {
        store.findBem(id).orElseThrow(BemNaoEncontrado::new);
        store.deleteBem(id, version);
    }

    @Auditable(operacao = "TRANSFERIR", recurso = "bem_patrimonial")
    public Transferencia transferirBem(String bemId, Long localDestinoId,
                                       CoordenadaGeografica coordenadaDestino,
                                       LocalDate data, Long usuarioId) {
        var bem = store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        Long localOrigemId = bem.getLocalId();
        CoordenadaGeografica coordenadaOrigem = bem.getCoordenada();
        bem.transferir(localDestinoId, coordenadaDestino);
        store.updateBem(bem, bem.getVersion());
        var t = new Transferencia(bemId, localOrigemId, localDestinoId,
                coordenadaOrigem, coordenadaDestino, data, usuarioId);
        store.saveTransferencia(t);
        return t;
    }

    public List<Transferencia> historicoTransferencias(String bemId) {
        store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        return store.findTransferenciasByBem(bemId);
    }

    @Auditable(operacao = "BAIXAR", recurso = "bem_patrimonial")
    public Baixa baixarBem(String bemId, Long usuarioId) {
        if (store.existsBaixaByBem(bemId)) throw new BemJaCadastrado("bem já possui baixa registrada");
        var bem = store.findBem(bemId).orElseThrow(BemNaoEncontrado::new);
        bem.baixar();
        store.updateBem(bem, bem.getVersion());
        var baixa = new Baixa(bemId, LocalDate.now(), LocalTime.now(), usuarioId);
        store.saveBaixa(baixa);
        return baixa;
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
        BigDecimal acumuladaAnterior = lancamentos.stream()
                .map(LancamentoDepreciacao::getDepreciacaoAcumulada)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        BigDecimal taxaMensal = param.taxaMensal();
        BigDecimal novaAcumulada = acumuladaAnterior.add(taxaMensal);
        BigDecimal depreciavel = param.getValorAquisicao().subtract(param.getValorResidual());
        if (novaAcumulada.compareTo(depreciavel) > 0) novaAcumulada = depreciavel;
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
        BigDecimal taxaMensal = param.taxaMensal();
        BigDecimal depreciavel = param.getValorAquisicao().subtract(param.getValorResidual());
        for (int i = 0; i < param.getVidaUtilMeses(); i++) {
            YearMonth comp = param.getInicioDepreciacao().plusMonths(i);
            BigDecimal novaAcumulada = acumulada.add(taxaMensal);
            if (novaAcumulada.compareTo(depreciavel) > 0) novaAcumulada = depreciavel;
            BigDecimal periodo = novaAcumulada.subtract(acumulada);
            simulacao.add(new LancamentoDepreciacao(bemId, comp, periodo,
                    novaAcumulada, param.getValorResidual(), param.getValorAquisicao()));
            acumulada = novaAcumulada;
            if (acumulada.compareTo(depreciavel) >= 0) break;
        }
        return simulacao;
    }

    // --- Exceções ---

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
