package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;

import java.util.List;
import java.util.Optional;

/**
 * Porta de persistência do subdomínio de Organização Pública (Entes e Unidades Gestoras).
 */
public interface EnteStore {

    Ente saveEnte(Ente ente);
    Ente updateEnte(Ente ente, int expectedVersion);
    Optional<Ente> findEnte(Long id);
    Optional<Ente> findEnteByCodigoIbge(String codigoIbge);
    boolean existsEnteByCnpj(String cnpj);
    List<Ente> findAllEntes();

    UnidadeGestora saveUnidadeGestora(UnidadeGestora ug);
    UnidadeGestora updateUnidadeGestora(UnidadeGestora ug, int expectedVersion);
    Optional<UnidadeGestora> findUnidadeGestora(Long id);
    List<UnidadeGestora> findUnidadesGestorasByEnte(Long enteId);
    List<UnidadeGestora> findAllUnidadesGestoras();
}
