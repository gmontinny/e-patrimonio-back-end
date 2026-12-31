package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.Transferencia;

import java.util.List;
import java.util.Optional;

/**
 * Porta de persistência do subdomínio de Movimentações Patrimoniais (Transferências e Baixas).
 */
public interface MovimentacaoStore {

    void saveTransferencia(Transferencia t);
    void updateTransferencia(Transferencia t, int expectedVersion);
    Optional<Transferencia> findTransferenciaById(Long id);
    List<Transferencia> findTransferenciasByBem(String bemId);
    List<Transferencia> findAllTransferencias();

    void saveBaixa(Baixa baixa);
    boolean existsBaixaByBem(String bemId);
    Optional<Baixa> findBaixaByBem(String bemId);
    List<Baixa> findAllBaixas();
    List<Baixa> findBaixasByUg(Long ugId);
}
