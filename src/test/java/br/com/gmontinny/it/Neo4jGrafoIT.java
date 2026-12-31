package br.com.gmontinny.it;

import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort.*;
import br.com.gmontinny.infrastructure.inteligencia.Neo4jGrafoAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Neo4jContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class Neo4jGrafoIT {

    @Container
    @SuppressWarnings("resource")
    static final Neo4jContainer<?> NEO4J = new Neo4jContainer<>("neo4j:5-community")
            .withoutAuthentication();

    @Test
    @DisplayName("Neo4jGrafoAdapter sincroniza projeção CQRS, consulta subgrafo READ e detecta ciclos A->B->C->A e redes de baixa")
    void projecaoCqrsCiclosERedesNoNeo4jReal() throws Exception {
        var adapter = new Neo4jGrafoAdapter(NEO4J.getBoltUrl(), "neo4j", "", "neo4j");
        try {
            adapter.initConstraints();
            assertTrue(adapter.isAtivo(), "Neo4j deve estar conectado e saudável");

            var snapshot = new GrafoSnapshot(
                    List.of(new NoEnte(1L, "Governo do Estado de Mato Grosso", "MT", "51", "ESTADUAL")),
                    List.of(new NoUg(10L, 1L, "UG-SEPLAG", "SEPLAG-MT")),
                    List.of(new NoSecretaria(1L, "Secretaria de Planejamento", "SEPLAG")),
                    List.of(new NoSetor(1L, 1L, "Coordenação de Patrimônio")),
                    List.of(
                            new NoLocal(1L, 1L, "Local A"),
                            new NoLocal(2L, 1L, "Local B"),
                            new NoLocal(3L, 1L, "Local C")
                    ),
                    List.of(new NoFornecedor(100L, "Fornecedor Suspeito SA", "11.222.333/0001-81")),
                    List.of(new NoServidor("srv-1", "Servidor Auditor")),
                    List.of(
                            new NoBem("PAT-CICLO", "SN1", "ATIVADO", false, "1.2.3.1.1.02.01", "NF1", "P1", LocalDate.now(), 10L, 1L, 100L, new BigDecimal("5000.00")),
                            new NoBem("PAT-BX1", "SN2", "ATIVADO", true, "1.2.3.1.1.02.01", "NF2", "P2", LocalDate.now(), 10L, 1L, 100L, new BigDecimal("4000.00")),
                            new NoBem("PAT-BX2", "SN3", "ATIVADO", true, "1.2.3.1.1.02.01", "NF3", "P3", LocalDate.now(), 10L, 2L, 100L, new BigDecimal("4500.00"))
                    ),
                    List.of(
                            new ArestaTransferencia(1L, "PAT-CICLO", 1L, 2L, LocalDate.now().minusDays(10), "RECEBIDA", "srv-1"),
                            new ArestaTransferencia(2L, "PAT-CICLO", 2L, 3L, LocalDate.now().minusDays(5), "RECEBIDA", "srv-1"),
                            new ArestaTransferencia(3L, "PAT-CICLO", 3L, 1L, LocalDate.now().minusDays(1), "RECEBIDA", "srv-1")
                    ),
                    List.of(
                            new NoBaixa(1L, "PAT-BX1", LocalDate.now(), "INSERVIVEL_IRRECUPERAVEL", "PB1", new BigDecimal("3500.00"), "srv-1"),
                            new NoBaixa(2L, "PAT-BX2", LocalDate.now(), "INSERVIVEL_IRRECUPERAVEL", "PB2", new BigDecimal("4000.00"), "srv-1")
                    ),
                    List.of(new ArestaGuarda(1L, "PAT-CICLO", "srv-1", LocalDate.now(), "VIGENTE"))
            );

            var resumo = adapter.ressincronizarTudo(snapshot);
            assertTrue(resumo.ativo());
            assertTrue(resumo.nosSincronizados() >= 10);
            assertTrue(resumo.arestasSincronizadas() >= 10);

            // 1. Subgrafo em modo AccessMode.READ
            var sub = adapter.consultarSubgrafo("PAT-CICLO", 2);
            assertTrue(sub.neo4jAtivo());
            assertFalse(sub.nos().isEmpty());
            assertFalse(sub.arestas().isEmpty());

            // 2. Detecção real de ciclo A -> B -> C -> A via Cypher
            var ciclos = adapter.detectarCiclosTransferencia();
            assertEquals(1, ciclos.size());
            assertEquals("PAT-CICLO", ciclos.getFirst().bemId());
            assertEquals(3, ciclos.getFirst().saltos());

            // 3. Detecção real de rede Fornecedor -> Bens -> Baixas -> Servidor
            var redes = adapter.detectarRedesBaixaFornecedor(2);
            assertEquals(1, redes.size());
            assertEquals(100L, redes.getFirst().fornecedorId());
            assertEquals("srv-1", redes.getFirst().servidorId());
            assertEquals(2, redes.getFirst().quantidadeBaixas());
        } finally {
            adapter.destroy();
        }
    }
}
