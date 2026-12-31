package br.com.gmontinny.infrastructure.inteligencia;

import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import jakarta.annotation.PostConstruct;
import org.neo4j.driver.*;
import org.neo4j.driver.Record;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Relationship;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Adaptador Neo4j (projeção analítica CQRS) utilizando o driver oficial {@code neo4j-java-driver}.
 * Todas as consultas analíticas usam explicitamente {@link AccessMode#READ} e consultas Cypher
 * parametrizadas pré-aprovadas (zero Cypher arbitrário gerado por LLM).
 */
@Component
@ConditionalOnProperty(prefix = "neo4j", name = "enabled", havingValue = "true")
public class Neo4jGrafoAdapter implements GrafoInteligenciaPort, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Neo4jGrafoAdapter.class);

    private final Driver driver;
    private final String database;

    public Neo4jGrafoAdapter(
            @Value("${neo4j.uri:bolt://localhost:7687}") String uri,
            @Value("${neo4j.username:neo4j}") String username,
            @Value("${neo4j.password:}") String password,
            @Value("${neo4j.database:neo4j}") String database) {
        AuthToken auth = (password == null || password.isBlank())
                ? AuthTokens.none()
                : AuthTokens.basic(username, password);
        this.driver = GraphDatabase.driver(uri, auth);
        this.database = database;
    }

    @PostConstruct
    public void initConstraints() {
        try (Session session = writeSession()) {
            List<String> constraints = List.of(
                    "CREATE CONSTRAINT ente_id IF NOT EXISTS FOR (n:Ente) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT ug_id IF NOT EXISTS FOR (n:UnidadeGestora) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT sec_id IF NOT EXISTS FOR (n:Secretaria) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT setor_id IF NOT EXISTS FOR (n:Setor) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT local_id IF NOT EXISTS FOR (n:Local) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT forn_id IF NOT EXISTS FOR (n:Fornecedor) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT serv_id IF NOT EXISTS FOR (n:Servidor) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT bem_id IF NOT EXISTS FOR (n:BemPatrimonial) REQUIRE n.id IS UNIQUE",
                    "CREATE CONSTRAINT baixa_id IF NOT EXISTS FOR (n:Baixa) REQUIRE n.id IS UNIQUE"
            );
            for (String c : constraints) {
                session.run(c).consume();
            }
            log.info("Neo4j conectado e constraints de projeção analítica verificadas (db={}).", database);
        } catch (Exception e) {
            log.warn("Neo4j indisponível na inicialização (degradação graciosa): {}", e.getMessage());
        }
    }

    @Override
    public boolean isAtivo() {
        try {
            driver.verifyConnectivity();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String backendNome() {
        return "Neo4j (" + database + ")";
    }

    @Override
    public GrafoSyncResumo ressincronizarTudo(GrafoSnapshot snapshot) {
        int nos = 0;
        int arestas = 0;
        try (Session session = writeSession()) {
            for (var e : snapshot.entes()) {
                session.run("MERGE (n:Ente {id: $id}) SET n.nome=$nome, n.uf=$uf, n.codigoIbge=$ibge, n.esfera=$esfera",
                        Values.parameters("id", e.id(), "nome", e.nome(), "uf", e.uf(),
                                "ibge", e.codigoIbge(), "esfera", e.esfera())).consume();
                nos++;
            }
            for (var u : snapshot.ugs()) {
                session.run("""
                        MERGE (u:UnidadeGestora {id: $id}) SET u.codigo=$codigo, u.nome=$nome
                        WITH u
                        MATCH (e:Ente {id: $enteId})
                        MERGE (u)-[:PERTENCE_A]->(e)
                        """, Values.parameters("id", u.id(), "codigo", u.codigo(), "nome", u.nome(), "enteId", u.enteId())).consume();
                nos++;
                arestas++;
            }
            for (var sec : snapshot.secretarias()) {
                session.run("MERGE (s:Secretaria {id: $id}) SET s.descricao=$desc, s.sigla=$sigla",
                        Values.parameters("id", sec.id(), "desc", sec.descricao(), "sigla", nvl(sec.sigla()))).consume();
                nos++;
                if (sec.unidadeGestoraId() != null) {
                    session.run("""
                            MATCH (s:Secretaria {id: $id}), (u:UnidadeGestora {id: $ugId})
                            MERGE (s)-[:PERTENCE_A]->(u)
                            """, Values.parameters("id", sec.id(), "ugId", sec.unidadeGestoraId())).consume();
                    arestas++;
                }
            }
            for (var st : snapshot.setores()) {
                session.run("MERGE (s:Setor {id: $id}) SET s.descricao=$desc",
                        Values.parameters("id", st.id(), "desc", st.descricao())).consume();
                nos++;
                if (st.secretariaId() != null) {
                    session.run("""
                            MATCH (st:Setor {id: $id}), (sec:Secretaria {id: $secId})
                            MERGE (st)-[:PERTENCE_A]->(sec)
                            """, Values.parameters("id", st.id(), "secId", st.secretariaId())).consume();
                    arestas++;
                }
            }
            for (var l : snapshot.locais()) {
                session.run("MERGE (l:Local {id: $id}) SET l.descricao=$desc",
                        Values.parameters("id", l.id(), "desc", l.descricao())).consume();
                nos++;
                if (l.setorId() != null) {
                    session.run("""
                            MATCH (l:Local {id: $id}), (st:Setor {id: $setorId})
                            MERGE (l)-[:PERTENCE_A]->(st)
                            """, Values.parameters("id", l.id(), "setorId", l.setorId())).consume();
                    arestas++;
                }
            }
            for (var f : snapshot.fornecedores()) {
                session.run("MERGE (f:Fornecedor {id: $id}) SET f.razaoSocial=$rs, f.cnpj=$cnpj",
                        Values.parameters("id", f.id(), "rs", f.razaoSocial(), "cnpj", nvl(f.cnpj()))).consume();
                nos++;
            }
            for (var srv : snapshot.servidores()) {
                session.run("MERGE (s:Servidor {id: $id}) SET s.nome=$nome",
                        Values.parameters("id", srv.id(), "nome", srv.nome())).consume();
                nos++;
            }
            for (var bem : snapshot.bens()) {
                sincronizarBemNaSessao(session, bem);
                nos++;
                arestas += (bem.localId() != null ? 1 : 0)
                        + (bem.fornecedorId() != null ? 1 : 0)
                        + (bem.unidadeGestoraId() != null ? 1 : 0);
            }
            for (var t : snapshot.transferencias()) {
                sincronizarTransferenciaNaSessao(session, t);
                arestas++;
            }
            for (var bx : snapshot.baixas()) {
                sincronizarBaixaNaSessao(session, bx);
                nos++;
                arestas += 2;
            }
            for (var g : snapshot.termosGuarda()) {
                session.run("""
                        MATCH (b:BemPatrimonial {id: $bemId})
                        MERGE (s:Servidor {id: $userId})
                        MERGE (b)-[r:SOB_GUARDA_DE {termoId: $id}]->(s)
                        SET r.dataEmissao=$data, r.situacao=$sit
                        """, Values.parameters("bemId", g.bemId(), "userId", g.guardiaoUserId(),
                        "id", g.id() != null ? g.id() : 0L,
                        "data", g.dataEmissao() != null ? g.dataEmissao().toString() : "",
                        "sit", nvl(g.situacao()))).consume();
                arestas++;
            }
            return new GrafoSyncResumo(true, nos, arestas, "Projeção analítica CQRS sincronizada com sucesso no Neo4j.");
        }
    }

    @Override
    public void sincronizarBem(NoBem bem) {
        try (Session session = writeSession()) {
            sincronizarBemNaSessao(session, bem);
        } catch (Exception e) {
            log.warn("Falha assíncrona ao sincronizar bem {} no Neo4j: {}", bem.id(), e.getMessage());
        }
    }

    @Override
    public void sincronizarTransferencia(ArestaTransferencia t) {
        try (Session session = writeSession()) {
            sincronizarTransferenciaNaSessao(session, t);
        } catch (Exception e) {
            log.warn("Falha assíncrona ao sincronizar transferência {} no Neo4j: {}", t.id(), e.getMessage());
        }
    }

    @Override
    public void sincronizarBaixa(NoBaixa baixa) {
        try (Session session = writeSession()) {
            sincronizarBaixaNaSessao(session, baixa);
        } catch (Exception e) {
            log.warn("Falha assíncrona ao sincronizar baixa do bem {} no Neo4j: {}", baixa.bemId(), e.getMessage());
        }
    }

    @Override
    public SubgrafoResultado consultarSubgrafo(String bemId, int profundidade) {
        int depth = Math.max(1, Math.min(profundidade, 3));
        Map<String, GrafoNo> nos = new LinkedHashMap<>();
        List<GrafoAresta> arestas = new ArrayList<>();
        Set<String> arestasChaves = new HashSet<>();

        // Query pré-aprovada — profundidade sanitizada (1..3), nunca recebe Cypher livre
        String cypher = "MATCH p = (b:BemPatrimonial {id: $bemId})-[*1.." + depth + "]-(n) " +
                "RETURN nodes(p) AS ns, relationships(p) AS rs LIMIT 100";

        try (Session session = readSession()) {
            Result result = session.run(cypher, Values.parameters("bemId", bemId));
            while (result.hasNext()) {
                Record rec = result.next();
                for (org.neo4j.driver.Value nv : rec.get("ns").values()) {
                    Node node = nv.asNode();
                    String key = node.elementId();
                    if (!nos.containsKey(key)) {
                        String tipo = node.labels().iterator().hasNext() ? node.labels().iterator().next() : "No";
                        Map<String, Object> props = new LinkedHashMap<>(node.asMap());
                        String rotulo = extrairRotulo(tipo, props);
                        nos.put(key, new GrafoNo(key, tipo, rotulo, props));
                    }
                }
                for (org.neo4j.driver.Value rv : rec.get("rs").values()) {
                    Relationship rel = rv.asRelationship();
                    if (arestasChaves.add(rel.elementId())) {
                        arestas.add(new GrafoAresta(
                                rel.startNodeElementId(),
                                rel.endNodeElementId(),
                                rel.type(),
                                new LinkedHashMap<>(rel.asMap())
                        ));
                    }
                }
            }
        }
        return new SubgrafoResultado(bemId, depth, true, List.copyOf(nos.values()), arestas);
    }

    @Override
    public List<CicloTransferencia> detectarCiclosTransferencia() {
        List<CicloTransferencia> ciclos = new ArrayList<>();
        String cypher = """
                MATCH p = (l:Local)-[r:TRANSFERIDO_PARA*2..6]->(l)
                WITH l, r, nodes(p) AS ns, r[0].bemId AS bemId
                WHERE bemId IS NOT NULL AND ALL(rel IN r WHERE rel.bemId = bemId)
                RETURN DISTINCT bemId,
                       [n IN ns | n.id] AS locaisIds,
                       [n IN ns | coalesce(n.descricao, toString(n.id))] AS locaisDesc,
                       size(r) AS saltos
                LIMIT 50
                """;
        try (Session session = readSession()) {
            Result res = session.run(cypher);
            Set<String> seen = new HashSet<>();
            while (res.hasNext()) {
                Record rec = res.next();
                String bemId = rec.get("bemId").asString();
                List<Long> ids = rec.get("locaisIds").asList(org.neo4j.driver.Value::asLong);
                List<String> descs = rec.get("locaisDesc").asList(org.neo4j.driver.Value::asString);
                int saltos = rec.get("saltos").asInt();
                String sig = bemId + ":" + new TreeSet<>(ids);
                if (seen.add(sig)) {
                    ciclos.add(new CicloTransferencia(bemId, ids, descs, saltos));
                }
            }
        }
        return ciclos;
    }

    @Override
    public List<RedeBaixaFornecedor> detectarRedesBaixaFornecedor(int minimoBaixas) {
        int min = Math.max(2, minimoBaixas);
        List<RedeBaixaFornecedor> redes = new ArrayList<>();
        String cypher = """
                MATCH (f:Fornecedor)<-[:FORNECIDO_POR]-(b:BemPatrimonial)-[:BAIXADO_EM]->(bx:Baixa)-[:AUTORIZADO_POR]->(s:Servidor)
                WITH f, s, collect(DISTINCT b.id) AS bensIds, count(DISTINCT bx) AS qtd
                WHERE qtd >= $min
                RETURN f.id AS fornId, coalesce(f.razaoSocial, 'Fornecedor') AS fornNome,
                       s.id AS servId, coalesce(s.nome, s.id) AS servNome,
                       qtd, bensIds
                ORDER BY qtd DESC
                LIMIT 30
                """;
        try (Session session = readSession()) {
            Result res = session.run(cypher, Values.parameters("min", min));
            while (res.hasNext()) {
                Record rec = res.next();
                redes.add(new RedeBaixaFornecedor(
                        rec.get("fornId").asLong(),
                        rec.get("fornNome").asString(),
                        rec.get("servId").asString(),
                        rec.get("servNome").asString(),
                        rec.get("qtd").asInt(),
                        rec.get("bensIds").asList(org.neo4j.driver.Value::asString)
                ));
            }
        }
        return redes;
    }

    private void sincronizarBemNaSessao(Session session, NoBem bem) {
        session.run("""
                MERGE (b:BemPatrimonial {id: $id})
                SET b.serial=$serial, b.situacao=$situacao, b.statusBaixa=$baixa,
                    b.contaPcasp=$pcasp, b.notaFiscal=$nf, b.processo=$proc,
                    b.dataAquisicao=$dataAq, b.valorAquisicao=$valor
                """, Values.parameters(
                "id", bem.id(),
                "serial", nvl(bem.serial()),
                "situacao", nvl(bem.situacao()),
                "baixa", bem.statusBaixa(),
                "pcasp", nvl(bem.contaPcasp()),
                "nf", nvl(bem.notaFiscal()),
                "proc", nvl(bem.processoAdministrativo()),
                "dataAq", bem.dataAquisicao() != null ? bem.dataAquisicao().toString() : "",
                "valor", bem.valorAquisicao() != null ? bem.valorAquisicao().doubleValue() : 0.0
        )).consume();

        if (bem.localId() != null) {
            session.run("""
                    MATCH (b:BemPatrimonial {id: $bemId})
                    MERGE (l:Local {id: $localId})
                    MERGE (b)-[:LOCALIZADO_EM]->(l)
                    """, Values.parameters("bemId", bem.id(), "localId", bem.localId())).consume();
        }
        if (bem.fornecedorId() != null) {
            session.run("""
                    MATCH (b:BemPatrimonial {id: $bemId})
                    MERGE (f:Fornecedor {id: $fornId})
                    MERGE (b)-[:FORNECIDO_POR]->(f)
                    """, Values.parameters("bemId", bem.id(), "fornId", bem.fornecedorId())).consume();
        }
        if (bem.unidadeGestoraId() != null) {
            session.run("""
                    MATCH (b:BemPatrimonial {id: $bemId})
                    MERGE (u:UnidadeGestora {id: $ugId})
                    MERGE (b)-[:VINCULADO_A_UG]->(u)
                    """, Values.parameters("bemId", bem.id(), "ugId", bem.unidadeGestoraId())).consume();
        }
    }

    private void sincronizarTransferenciaNaSessao(Session session, ArestaTransferencia t) {
        if (t.localOrigemId() == null || t.localDestinoId() == null) return;
        session.run("""
                MERGE (o:Local {id: $origem})
                MERGE (d:Local {id: $destino})
                MERGE (o)-[r:TRANSFERIDO_PARA {transferenciaId: $id}]->(d)
                SET r.bemId=$bemId, r.data=$data, r.situacao=$sit, r.usuarioId=$uid
                """, Values.parameters(
                "origem", t.localOrigemId(),
                "destino", t.localDestinoId(),
                "id", t.id() != null ? t.id() : Math.abs(Objects.hash(t.bemId(), t.localOrigemId(), t.localDestinoId(), t.data())),
                "bemId", t.bemId(),
                "data", t.data() != null ? t.data().toString() : "",
                "sit", nvl(t.situacao()),
                "uid", nvl(t.usuarioId())
        )).consume();
        session.run("""
                MERGE (b:BemPatrimonial {id: $bemId})
                MERGE (d:Local {id: $destino})
                MERGE (b)-[:MOVIMENTADO_PARA {transferenciaId: $id}]->(d)
                """, Values.parameters(
                "bemId", t.bemId(),
                "destino", t.localDestinoId(),
                "id", t.id() != null ? t.id() : Math.abs(Objects.hash(t.bemId(), t.localOrigemId(), t.localDestinoId(), t.data()))
        )).consume();
    }

    private void sincronizarBaixaNaSessao(Session session, NoBaixa bx) {
        long bxId = bx.id() != null ? bx.id() : Math.abs(bx.bemId().hashCode());
        session.run("""
                MERGE (b:BemPatrimonial {id: $bemId})
                MERGE (bx:Baixa {id: $id})
                SET bx.data=$data, bx.modalidade=$mod, bx.processo=$proc, bx.valor=$valor
                MERGE (b)-[:BAIXADO_EM]->(bx)
                """, Values.parameters(
                "bemId", bx.bemId(),
                "id", bxId,
                "data", bx.data() != null ? bx.data().toString() : "",
                "mod", nvl(bx.modalidade()),
                "proc", nvl(bx.processoAdministrativo()),
                "valor", bx.valorContabilBaixado() != null ? bx.valorContabilBaixado().doubleValue() : 0.0
        )).consume();

        if (bx.usuarioId() != null && !bx.usuarioId().isBlank()) {
            session.run("""
                    MATCH (bx:Baixa {id: $id})
                    MERGE (s:Servidor {id: $uid})
                    MERGE (bx)-[:AUTORIZADO_POR]->(s)
                    """, Values.parameters("id", bxId, "uid", bx.usuarioId())).consume();
        }
    }

    private Session readSession() {
        return driver.session(SessionConfig.builder()
                .withDatabase(database)
                .withDefaultAccessMode(AccessMode.READ)
                .build());
    }

    private Session writeSession() {
        return driver.session(SessionConfig.builder()
                .withDatabase(database)
                .withDefaultAccessMode(AccessMode.WRITE)
                .build());
    }

    private static String extrairRotulo(String tipo, Map<String, Object> props) {
        for (String key : List.of("nome", "descricao", "razaoSocial", "sigla", "id")) {
            Object v = props.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                return tipo + ": " + v;
            }
        }
        return tipo;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    @Override
    public void destroy() {
        driver.close();
    }
}
