package br.com.gmontinny.infrastructure.inteligencia;

import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Implementação padrão (degradação graciosa) quando {@code neo4j.enabled=false}.
 * Permite que toda a aplicação opere normalmente sem o container Neo4j.
 */
@Component
@ConditionalOnProperty(prefix = "neo4j", name = "enabled", havingValue = "false", matchIfMissing = true)
public class NoOpGrafoAdapter implements GrafoInteligenciaPort {

    @Override
    public boolean isAtivo() {
        return false;
    }

    @Override
    public String backendNome() {
        return "DISABLED (NoOp)";
    }

    @Override
    public GrafoSyncResumo ressincronizarTudo(GrafoSnapshot snapshot) {
        return new GrafoSyncResumo(false, 0, 0,
                "Neo4j desabilitado (NEO4J_ENABLED=false). Ative o profile 'inteligencia' para sincronizar o grafo.");
    }

    @Override
    public void sincronizarBem(NoBem bem) {
        // No-op quando Neo4j está desabilitado
    }

    @Override
    public void sincronizarTransferencia(ArestaTransferencia transferencia) {
        // No-op quando Neo4j está desabilitado
    }

    @Override
    public void sincronizarBaixa(NoBaixa baixa) {
        // No-op quando Neo4j está desabilitado
    }

    @Override
    public SubgrafoResultado consultarSubgrafo(String bemId, int profundidade) {
        return new SubgrafoResultado(bemId, profundidade, false, List.of(), List.of());
    }

    @Override
    public List<CicloTransferencia> detectarCiclosTransferencia() {
        return List.of();
    }

    @Override
    public List<RedeBaixaFornecedor> detectarRedesBaixaFornecedor(int minimoBaixas) {
        return List.of();
    }
}
