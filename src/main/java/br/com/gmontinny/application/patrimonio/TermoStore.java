package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.TermoResponsabilidade;

import java.util.List;
import java.util.Optional;

/**
 * Porta de persistência do subdomínio de Termos de Responsabilidade e Guarda.
 */
public interface TermoStore {

    void saveTermoResponsabilidade(TermoResponsabilidade termo);
    void updateTermoResponsabilidade(TermoResponsabilidade termo, int expectedVersion);
    List<TermoResponsabilidade> findTermosByBem(String bemId);
    Optional<TermoResponsabilidade> findTermoVigenteByBem(String bemId);
}
