package br.com.gmontinny.application.integracao;

import br.com.gmontinny.domain.integracao.MapeamentoDominioTce;
import br.com.gmontinny.domain.integracao.RemessaTce;

import java.util.List;
import java.util.Optional;

public interface IntegracaoStore {

    RemessaTce saveRemessa(RemessaTce remessa);
    void updateRemessa(RemessaTce remessa, int expectedVersion);
    Optional<RemessaTce> findRemessa(Long id);
    List<RemessaTce> findRemessasByEnte(Long enteId);

    void saveMapeamento(MapeamentoDominioTce mapeamento);
    Optional<MapeamentoDominioTce> findMapeamento(String tceCodigo, String layoutVersao, String enumInterno);
    List<MapeamentoDominioTce> findMapeamentosByLayout(String tceCodigo, String layoutVersao);
}
