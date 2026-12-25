package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.domain.patrimonio.Transferencia;

import java.util.List;
import java.util.Optional;

public interface PatrimonioStore {

    Optional<BemPatrimonial> findBem(String id);
    List<BemPatrimonial> findAllBens();
    boolean existsBem(String id);
    boolean existsSerial(String serial);
    void saveBem(BemPatrimonial bem);
    void updateBem(BemPatrimonial bem, int expectedVersion);
    void deleteBem(String id, int expectedVersion);

    void saveTransferencia(Transferencia t);
    List<Transferencia> findTransferenciasByBem(String bemId);

    void saveBaixa(Baixa baixa);
    boolean existsBaixaByBem(String bemId);
    Optional<Baixa> findBaixaByBem(String bemId);

    void saveParametroDepreciacao(ParametroDepreciacao p);
    void updateParametroDepreciacao(ParametroDepreciacao p, int expectedVersion);
    Optional<ParametroDepreciacao> findParametroDepreciacao(String bemId);
    void saveLancamento(LancamentoDepreciacao l);
    boolean existsLancamento(String bemId, String competencia);
    List<LancamentoDepreciacao> findLancamentosByBem(String bemId);
}
