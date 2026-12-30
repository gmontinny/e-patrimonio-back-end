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
    List<RemessaTce> findAllRemessas();

    void saveMapeamento(MapeamentoDominioTce mapeamento);
    MapeamentoDominioTce createMapeamento(MapeamentoDominioTce mapeamento);
    MapeamentoDominioTce updateMapeamento(Long id, String codigoTce, String descricao, int expectedVersion);
    Optional<MapeamentoDominioTce> findMapeamentoById(Long id);
    Optional<MapeamentoDominioTce> findMapeamento(String tceCodigo, String layoutVersao, String enumInterno);
    List<MapeamentoDominioTce> findMapeamentosByLayout(String tceCodigo, String layoutVersao);
    List<MapeamentoDominioTce> findAllMapeamentos();
}
