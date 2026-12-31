package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Serviço de aplicação coeso para Organização Pública (Entes Federativos e Unidades Gestoras).
 */
@Service
public class EnteService {

    private final EnteStore enteStore;

    public EnteService(EnteStore enteStore) {
        this.enteStore = enteStore;
    }

    @Auditable(operacao = "CRIAR", recurso = "ente")
    public Ente criarEnte(String nome, String uf, String codigoIbge,
                          Ente.Esfera esfera, String cnpj) {
        return enteStore.saveEnte(new Ente(nome, uf, codigoIbge, esfera, cnpj));
    }

    @Auditable(operacao = "ALTERAR", recurso = "ente")
    public Ente alterarEnte(Long id, String nome, String uf, String codigoIbge,
                            Ente.Esfera esfera, String cnpj, int version) {
        var ente = enteStore.findEnte(id)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("ente não encontrado"));
        ente.atualizar(nome, uf, codigoIbge, esfera, cnpj);
        return enteStore.updateEnte(ente, version);
    }

    public Ente findEnte(Long id) {
        return enteStore.findEnte(id)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("ente não encontrado"));
    }

    public List<Ente> listarEntes() {
        return enteStore.findAllEntes();
    }

    @Auditable(operacao = "CRIAR", recurso = "unidade_gestora")
    public UnidadeGestora criarUnidadeGestora(Long enteId, String codigo, String nome) {
        enteStore.findEnte(enteId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("ente não encontrado"));
        return enteStore.saveUnidadeGestora(new UnidadeGestora(enteId, codigo, nome));
    }

    @Auditable(operacao = "ALTERAR", recurso = "unidade_gestora")
    public UnidadeGestora alterarUnidadeGestora(Long enteId, Long ugId, String codigo, String nome, int version) {
        enteStore.findEnte(enteId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("ente não encontrado"));
        var ug = enteStore.findUnidadeGestora(ugId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("unidade gestora não encontrada"));
        if (!enteId.equals(ug.getEnteId())) {
            throw new PatrimonioService.RecursoNaoEncontrado("unidade gestora não pertence ao ente informado");
        }
        ug.atualizar(codigo, nome);
        return enteStore.updateUnidadeGestora(ug, version);
    }

    public UnidadeGestora findUnidadeGestora(Long id) {
        return enteStore.findUnidadeGestora(id)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("unidade gestora não encontrada"));
    }

    public List<UnidadeGestora> listarUnidadesGestoras(Long enteId) {
        return enteStore.findUnidadesGestorasByEnte(enteId);
    }
}
