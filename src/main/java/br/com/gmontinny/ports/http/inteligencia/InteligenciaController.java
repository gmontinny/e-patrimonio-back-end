package br.com.gmontinny.ports.http.inteligencia;

import br.com.gmontinny.application.ia.AgentePatrimonialService;
import br.com.gmontinny.application.ia.AgentePatrimonialService.*;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort.*;
import br.com.gmontinny.application.inteligencia.GrafoSyncService;
import br.com.gmontinny.application.inteligencia.RadarAnomaliasService;
import br.com.gmontinny.application.inteligencia.RadarAnomaliasService.AlertaAnomalia;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/inteligencia")
@Tag(name = "Inteligência Patrimonial & IA", description = "Radar de Anomalias CGE-MT, Projeção Analítica em Grafos (Neo4j GraphRAG — CQRS) e Agente Patrimonial IA plugável (Ollama local / Google Gemini) sob governança Human-in-the-Loop.")
public class InteligenciaController {

    private final AgentePatrimonialService agenteService;
    private final RadarAnomaliasService radarService;
    private final GrafoInteligenciaPort grafoPort;
    private final GrafoSyncService grafoSyncService;

    public InteligenciaController(AgentePatrimonialService agenteService,
                                  RadarAnomaliasService radarService,
                                  GrafoInteligenciaPort grafoPort,
                                  GrafoSyncService grafoSyncService) {
        this.agenteService = agenteService;
        this.radarService = radarService;
        this.grafoPort = grafoPort;
        this.grafoSyncService = grafoSyncService;
    }

    @GetMapping("/status")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar status do módulo de Inteligência Patrimonial",
            description = "Retorna o provedor de IA ativo (`ollama`, `gemini` ou `disabled`), o status da projeção analítica Neo4j e os parâmetros de governança Human-in-the-Loop. Requer permissão `inteligencia:consultar`.")
    @ApiResponse(responseCode = "200", description = "Status retornado com sucesso.")
    public ResponseEntity<EntityModel<StatusInteligencia>> status() {
        var st = agenteService.status();
        var model = EntityModel.of(st,
                linkTo(methodOn(InteligenciaController.class).status()).withSelfRel(),
                linkTo(methodOn(InteligenciaController.class).alertas(null, null, null)).withRel("alertas"),
                linkTo(methodOn(InteligenciaController.class).ciclosTransferencia()).withRel("ciclos-transferencia"),
                linkTo(methodOn(InteligenciaController.class).redesBaixa(2)).withRel("redes-baixa"));
        return ResponseEntity.ok(model);
    }

    @GetMapping("/alertas")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar alertas do Radar de Anomalias CGE",
            description = "Executa trilhas determinísticas de controle interno (baixas precoces, ciclos de transferência, trânsito > 30d, divergência GPS > 500m, outliers de preço, concentração de fornecedor, sobreposição de imóveis PostGIS e bens recorrentemente não localizados). Requer permissão `inteligencia:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de alertas retornada com sucesso.")
    public ResponseEntity<CollectionModel<EntityModel<AlertaAnomalia>>> alertas(
            @Parameter(description = "Filtrar por ID da Unidade Gestora.", example = "1") @RequestParam(required = false) Long unidadeGestoraId,
            @Parameter(description = "Filtrar por severidade (`CRITICA`, `ALTA`, `MEDIA`, `BAIXA`).", example = "CRITICA") @RequestParam(required = false) RadarAnomaliasService.Severidade severidade,
            @Parameter(description = "Filtrar por categoria (`BAIXA`, `MOVIMENTACAO`, `AQUISICAO`, `IMOVEL`, `INVENTARIO`).", example = "MOVIMENTACAO") @RequestParam(required = false) RadarAnomaliasService.Categoria categoria) {
        var lista = radarService.detectarAlertas(unidadeGestoraId, severidade, categoria).stream()
                .map(a -> {
                    var em = EntityModel.of(a);
                    if (a.bemId() != null) {
                        em.add(linkTo(methodOn(InteligenciaController.class).subgrafo(a.bemId(), 2)).withRel("subgrafo"));
                    }
                    return em;
                })
                .toList();
        return ResponseEntity.ok(CollectionModel.of(lista,
                linkTo(methodOn(InteligenciaController.class).alertas(unidadeGestoraId, severidade, categoria)).withSelfRel()));
    }

    @GetMapping("/grafo/subgrafo")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar subgrafo analítico de um bem (Neo4j GraphRAG)",
            description = "Retorna nós e arestas em torno de um bem patrimonial em modo estritamente somente leitura (`AccessMode.READ`) para visualização de vínculos (fornecedor, locais, transferências, termos de guarda e baixa). Requer permissão `inteligencia:consultar`.")
    @ApiResponse(responseCode = "200", description = "Subgrafo retornado com sucesso.")
    public ResponseEntity<EntityModel<SubgrafoResultado>> subgrafo(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2026-0001") @RequestParam String bemId,
            @Parameter(description = "Profundidade de saltos (1 a 3).", example = "2") @RequestParam(defaultValue = "2") int profundidade) {
        var res = grafoPort.consultarSubgrafo(bemId, profundidade);
        return ResponseEntity.ok(EntityModel.of(res,
                linkTo(methodOn(InteligenciaController.class).subgrafo(bemId, profundidade)).withSelfRel()));
    }

    @GetMapping("/grafo/ciclos-transferencia")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Detectar ciclos de transferências (A → B → C → A)",
            description = "Identifica bens que percorreram ciclos fechados de movimentação entre locais (via Cypher no Neo4j ou fallback determinístico em memória). Requer permissão `inteligencia:consultar`.")
    @ApiResponse(responseCode = "200", description = "Ciclos detectados retornados com sucesso.")
    public ResponseEntity<CollectionModel<CicloTransferencia>> ciclosTransferencia() {
        List<CicloTransferencia> ciclos = radarService.detectarCiclosTransferencia();
        return ResponseEntity.ok(CollectionModel.of(ciclos,
                linkTo(methodOn(InteligenciaController.class).ciclosTransferencia()).withSelfRel()));
    }

    @GetMapping("/grafo/redes-baixa")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Detectar redes recorrentes Fornecedor × Servidor × Baixa",
            description = "Identifica combinações recorrentes entre fornecedor, bens baixados e servidor autorizador. Requer permissão `inteligencia:consultar`.")
    @ApiResponse(responseCode = "200", description = "Redes detectadas retornadas com sucesso.")
    public ResponseEntity<CollectionModel<RedeBaixaFornecedor>> redesBaixa(
            @Parameter(description = "Quantidade mínima de baixas para sinalização.", example = "2") @RequestParam(defaultValue = "2") int minimoBaixas) {
        List<RedeBaixaFornecedor> redes = radarService.detectarRedesBaixaFornecedor(minimoBaixas);
        return ResponseEntity.ok(CollectionModel.of(redes,
                linkTo(methodOn(InteligenciaController.class).redesBaixa(minimoBaixas)).withSelfRel()));
    }

    @PostMapping("/grafo/ressincronizar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Ressincronizar projeção analítica CQRS no Neo4j",
            description = "Reconstrói a projeção de nós e relacionamentos no Neo4j a partir da fonte única da verdade (PostgreSQL). Requer permissão `inteligencia:alterar`.")
    @ApiResponse(responseCode = "200", description = "Resumo da sincronização retornado com sucesso.")
    public ResponseEntity<EntityModel<GrafoSyncResumo>> ressincronizar() {
        var resumo = grafoSyncService.ressincronizarTudo();
        return ResponseEntity.ok(EntityModel.of(resumo,
                linkTo(methodOn(InteligenciaController.class).status()).withRel("status")));
    }

    @PostMapping("/ia/chat")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Conversar com o Agente Patrimonial (Copiloto + GraphRAG + RAG Normativo)",
            description = "Responde perguntas de servidores e auditores combinando dados do sistema (somente leitura), subgrafo Neo4j, Radar CGE, pré-validação APLIC TCE-MT e base normativa (Decreto MT nº 194/2015, NBC TSP 07, MCASP). Aplica mascaramento LGPD de CPFs, rate limit dedicado de IA e auditoria no MongoDB (`ai_audit_events`). Requer permissão `inteligencia:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resposta gerada com rastreabilidade de ferramentas e normas."),
            @ApiResponse(responseCode = "422", description = "Pergunta ausente ou inválida.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "429", description = "Limite de requisições de IA excedido.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<EntityModel<ChatResultado>> chat(
            @Valid @RequestBody ChatRequest req,
            Authentication auth) {
        String userId = auth != null && auth.getPrincipal() != null ? String.valueOf(auth.getPrincipal()) : "sistema";
        var res = agenteService.chat(req.pergunta(), req.unidadeGestoraId(), req.bemId(), userId);
        return ResponseEntity.ok(EntityModel.of(res,
                linkTo(methodOn(InteligenciaController.class).status()).withRel("status")));
    }

    @PostMapping("/ia/classificar-pcasp")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Sugerir conta PCASP, vida útil e valor residual (NBC TSP 07 / MCASP)",
            description = "Analisa a descrição do material e sugere conta contábil PCASP, vida útil em meses, percentual residual e justificativa técnica (Human-in-the-Loop). Requer permissão `inteligencia:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Classificação sugerida com sucesso."),
            @ApiResponse(responseCode = "422", description = "Descrição ausente.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<EntityModel<ClassificacaoPcaspResultado>> classificarPcasp(
            @Valid @RequestBody ClassificarPcaspRequest req,
            Authentication auth) {
        String userId = auth != null && auth.getPrincipal() != null ? String.valueOf(auth.getPrincipal()) : "sistema";
        var res = agenteService.classificarPcasp(req.descricaoMaterial(), req.natureza(), userId);
        return ResponseEntity.ok(EntityModel.of(res,
                linkTo(methodOn(InteligenciaController.class).status()).withRel("status")));
    }

    @PostMapping(value = "/ia/extrair-nf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Extrair dados de Nota Fiscal / DANFE (OCR + Multimodal)",
            description = "Recebe upload de arquivo PDF/JPG/PNG ou um `anexoId` já armazenado no Silo S3 e retorna JSON estruturado para pré-preenchimento assistido de tombamento (Human-in-the-Loop). Requer permissão `inteligencia:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Extração realizada com sucesso."),
            @ApiResponse(responseCode = "422", description = "Nenhum arquivo ou anexoId válido informado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<EntityModel<ExtracaoNfResultado>> extrairNf(
            @Parameter(description = "Arquivo PDF/PNG/JPEG da Nota Fiscal (opcional se `anexoId` for informado).")
            @RequestPart(value = "arquivo", required = false) MultipartFile arquivo,
            @Parameter(description = "ID de um anexo já salvo no Silo (alternativa ao upload direto).", example = "1")
            @RequestParam(value = "anexoId", required = false) Long anexoId,
            Authentication auth) throws IOException {
        String userId = auth != null && auth.getPrincipal() != null ? String.valueOf(auth.getPrincipal()) : "sistema";
        byte[] bytes = (arquivo != null && !arquivo.isEmpty()) ? arquivo.getBytes() : null;
        String mime = (arquivo != null && !arquivo.isEmpty()) ? arquivo.getContentType() : null;
        var res = agenteService.extrairNotaFiscal(bytes, mime, anexoId, userId);
        return ResponseEntity.ok(EntityModel.of(res,
                linkTo(methodOn(InteligenciaController.class).status()).withRel("status")));
    }

    @PostMapping("/ia/minuta")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'inteligencia',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Gerar minuta formal assistida (Ata de Inventário, Parecer de Baixa ou Nota Técnica)",
            description = "Redige minuta formal em Markdown fundamentada nos dados do sistema e na legislação vigente (Decreto MT nº 194/2015, NBC TSP 07, Lei nº 14.133/2021), sujeita a revisão humana. Requer permissão `inteligencia:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Minuta gerada com sucesso."),
            @ApiResponse(responseCode = "422", description = "Tipo de minuta inválido.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<EntityModel<MinutaResultado>> gerarMinuta(
            @Valid @RequestBody MinutaRequest req,
            Authentication auth) {
        String userId = auth != null && auth.getPrincipal() != null ? String.valueOf(auth.getPrincipal()) : "sistema";
        var res = agenteService.gerarMinuta(req.tipo(), req.referenciaId(), req.observacoes(), userId);
        return ResponseEntity.ok(EntityModel.of(res,
                linkTo(methodOn(InteligenciaController.class).status()).withRel("status")));
    }

    @Schema(name = "IaChatRequest", description = "Solicitação de conversa com o Agente Patrimonial.")
    public record ChatRequest(
            @Schema(description = "Pergunta do servidor ou auditor.", example = "Quais alertas críticos de anomalias existem na UG 1 e o que diz o Decreto MT 194/2015 sobre baixas?")
            @NotBlank String pergunta,
            @Schema(description = "ID opcional da Unidade Gestora para escopo da análise.", example = "1")
            Long unidadeGestoraId,
            @Schema(description = "Tombamento opcional de um bem para incluir subgrafo Neo4j no contexto.", example = "PAT-2026-0001")
            String bemId) {}

    @Schema(name = "IaClassificarPcaspRequest", description = "Dados do material para sugestão de classificação contábil PCASP.")
    public record ClassificarPcaspRequest(
            @Schema(description = "Descrição detalhada do bem ou material.", example = "Notebook Dell Latitude 5440 Intel Core i7 16GB RAM")
            @NotBlank String descricaoMaterial,
            @Schema(description = "Natureza ou grupo opcional do bem.", example = "Equipamentos de Informática")
            String natureza) {}

    @Schema(name = "IaMinutaRequest", description = "Parâmetros para geração de minuta oficial assistida por IA.")
    public record MinutaRequest(
            @Schema(description = "Tipo de minuta oficial.", example = "PARECER_BAIXA", allowableValues = {"ATA_INVENTARIO", "PARECER_BAIXA", "NOTA_TECNICA_ANOMALIA"})
            @NotNull TipoMinuta tipo,
            @Schema(description = "ID do inventário, tombamento do bem ou código de alerta de referência.", example = "PAT-2026-0001")
            String referenciaId,
            @Schema(description = "Observações complementares da comissão ou unidade.", example = "Equipamento com placa-mãe queimada, reparo superior a 60% do valor de mercado.")
            String observacoes) {}
}
