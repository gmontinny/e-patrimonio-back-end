package br.com.gmontinny.application.inteligencia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Porta de saída para a projeção analítica CQRS em banco de grafos (Neo4j).
 * O PostgreSQL permanece como fonte única da verdade (ACID); esta porta
 * projeta nós e relacionamentos para consultas GraphRAG e detecção de anomalias.
 */
public interface GrafoInteligenciaPort {

    boolean isAtivo();

    String backendNome();

    GrafoSyncResumo ressincronizarTudo(GrafoSnapshot snapshot);

    void sincronizarBem(NoBem bem);

    void sincronizarTransferencia(ArestaTransferencia transferencia);

    void sincronizarBaixa(NoBaixa baixa);

    /**
     * Consulta subgrafo em modo estritamente somente leitura ({@code AccessMode.READ}).
     */
    SubgrafoResultado consultarSubgrafo(String bemId, int profundidade);

    /**
     * Detecta ciclos de transferência (ex.: Local A -> Local B -> Local C -> Local A).
     */
    List<CicloTransferencia> detectarCiclosTransferencia();

    /**
     * Detecta redes recorrentes Fornecedor -> Bens -> Baixas -> Servidor responsável.
     */
    List<RedeBaixaFornecedor> detectarRedesBaixaFornecedor(int minimoBaixas);

    record GrafoSnapshot(
            List<NoEnte> entes,
            List<NoUg> ugs,
            List<NoSecretaria> secretarias,
            List<NoSetor> setores,
            List<NoLocal> locais,
            List<NoFornecedor> fornecedores,
            List<NoServidor> servidores,
            List<NoBem> bens,
            List<ArestaTransferencia> transferencias,
            List<NoBaixa> baixas,
            List<ArestaGuarda> termosGuarda
    ) {}

    record NoEnte(Long id, String nome, String uf, String codigoIbge, String esfera) {}
    record NoUg(Long id, Long enteId, String codigo, String nome) {}
    record NoSecretaria(Long id, String descricao, String sigla, Long unidadeGestoraId) {
        public NoSecretaria(Long id, String descricao, String sigla) {
            this(id, descricao, sigla, null);
        }
    }
    record NoSetor(Long id, Long secretariaId, String descricao) {}
    record NoLocal(Long id, Long setorId, String descricao) {}
    record NoFornecedor(Long id, String razaoSocial, String cnpj) {}
    record NoServidor(String id, String nome) {}

    record NoBem(
            String id,
            String serial,
            String situacao,
            boolean statusBaixa,
            String contaPcasp,
            String notaFiscal,
            String processoAdministrativo,
            LocalDate dataAquisicao,
            Long unidadeGestoraId,
            Long localId,
            Long fornecedorId,
            BigDecimal valorAquisicao
    ) {}

    record ArestaTransferencia(
            Long id,
            String bemId,
            Long localOrigemId,
            Long localDestinoId,
            LocalDate data,
            String situacao,
            String usuarioId
    ) {}

    record NoBaixa(
            Long id,
            String bemId,
            LocalDate data,
            String modalidade,
            String processoAdministrativo,
            BigDecimal valorContabilBaixado,
            String usuarioId
    ) {}

    record ArestaGuarda(
            Long id,
            String bemId,
            String guardiaoUserId,
            LocalDate dataEmissao,
            String situacao
    ) {}

    record GrafoSyncResumo(boolean ativo, int nosSincronizados, int arestasSincronizadas, String mensagem) {}

    record GrafoNo(String id, String tipo, String rotulo, Map<String, Object> propriedades) {}
    record GrafoAresta(String origem, String destino, String tipo, Map<String, Object> propriedades) {}

    record SubgrafoResultado(String bemId, int profundidade, boolean neo4jAtivo,
                             List<GrafoNo> nos, List<GrafoAresta> arestas) {}

    record CicloTransferencia(String bemId, List<Long> locaisIds, List<String> locaisDescricoes, int saltos) {}

    record RedeBaixaFornecedor(Long fornecedorId, String fornecedorNome, String servidorId,
                               String servidorNome, int quantidadeBaixas, List<String> bensIds) {}
}
