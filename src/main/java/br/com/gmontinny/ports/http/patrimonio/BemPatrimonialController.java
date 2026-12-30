package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.catalogo.Local;
import br.com.gmontinny.domain.catalogo.Setor;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.ports.http.HateoasPageBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens")
@Tag(name = "Patrimônio — Bens", description = "Cadastro, consulta e manutenção de bens patrimoniais tombados. Bens baixados não podem ser alterados nem excluídos fisicamente.")
public class BemPatrimonialController {

    private final PatrimonioService service;
    private final CatalogoStore catalogoStore;

    public BemPatrimonialController(PatrimonioService service, CatalogoStore catalogoStore) {
        this.service = service;
        this.catalogoStore = catalogoStore;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar bens patrimoniais (paginado + filtros dinâmicos)",
            description = "Retorna `PagedModel` HATEOAS (`_embedded`, `_links` `first`/`prev`/`self`/`next`/`last`, `page`) com filtros combináveis e ordenação (`id`, `situacao`, `contaPcasp`, `dataAquisicao`). Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Página de bens retornada com sucesso.")
    public ResponseEntity<PagedModel<BemResponse>> listar(
            @Parameter(description = "Filtrar por Unidade Gestora.") @RequestParam(required = false) Long unidadeGestoraId,
            @Parameter(description = "Filtrar por Secretaria.") @RequestParam(required = false) Long secretariaId,
            @Parameter(description = "Filtrar por Setor.") @RequestParam(required = false) Long setorId,
            @Parameter(description = "Filtrar por Local físico.") @RequestParam(required = false) Long localId,
            @Parameter(description = "Filtrar por situação (`ATIVO` ou `INATIVO`).") @RequestParam(required = false) String situacao,
            @Parameter(description = "Filtrar por conta contábil PCASP.") @RequestParam(required = false) String contaPcasp,
            @Parameter(description = "Busca textual livre (tombamento, serial, observação, nota fiscal).") @RequestParam(required = false) String busca,
            @Parameter(description = "Número da página (0-indexed).", example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Itens por página (padrão 20, máximo 200).", example = "20") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Ordenação no formato `campo,asc|desc` (ex.: `id,asc`).", example = "id,asc") @RequestParam(required = false) String sort) {
        var bens = service.listarBens();
        Map<Long, Local> locais = (setorId != null || secretariaId != null)
                ? catalogoStore.findAllLocais().stream().collect(Collectors.toMap(Local::getId, Function.identity(), (a, b) -> a))
                : Map.of();
        Map<Long, Setor> setores = (secretariaId != null)
                ? catalogoStore.findAllSetores().stream().collect(Collectors.toMap(Setor::getId, Function.identity(), (a, b) -> a))
                : Map.of();
        String buscaNorm = (busca != null && !busca.isBlank()) ? busca.trim().toLowerCase(Locale.ROOT) : null;

        var filtered = bens.stream()
                .filter(b -> unidadeGestoraId == null || unidadeGestoraId.equals(b.getUnidadeGestoraId()))
                .filter(b -> localId == null || localId.equals(b.getLocalId()))
                .filter(b -> {
                    if (setorId == null) return true;
                    var l = locais.get(b.getLocalId());
                    return l != null && setorId.equals(l.getSetorId());
                })
                .filter(b -> {
                    if (secretariaId == null) return true;
                    var l = locais.get(b.getLocalId());
                    var s = l != null ? setores.get(l.getSetorId()) : null;
                    return s != null && secretariaId.equals(s.getSecretariaId());
                })
                .filter(b -> situacao == null || situacao.isBlank() || b.getSituacao().name().equalsIgnoreCase(situacao.trim()))
                .filter(b -> contaPcasp == null || contaPcasp.isBlank() || contaPcasp.trim().equalsIgnoreCase(b.getContaPcasp()))
                .filter(b -> {
                    if (buscaNorm == null) return true;
                    return containsIgnoreCase(b.getId(), buscaNorm)
                            || containsIgnoreCase(b.getSerial(), buscaNorm)
                            || containsIgnoreCase(b.getObservacao(), buscaNorm)
                            || containsIgnoreCase(b.getContaPcasp(), buscaNorm)
                            || containsIgnoreCase(b.getNotaFiscal(), buscaNorm);
                })
                .toList();

        var sorted = HateoasPageBuilder.sort(filtered, sort, Map.of(
                "id", BemPatrimonial::getId,
                "situacao", b -> b.getSituacao().name(),
                "contaPcasp", b -> b.getContaPcasp() != null ? b.getContaPcasp() : "",
                "dataAquisicao", BemPatrimonial::getDataAquisicao
        ));
        var responses = sorted.stream().map(this::toResponse).toList();
        Map<String, Object> q = new LinkedHashMap<>();
        q.put("unidadeGestoraId", unidadeGestoraId);
        q.put("secretariaId", secretariaId);
        q.put("setorId", setorId);
        q.put("localId", localId);
        q.put("situacao", situacao);
        q.put("contaPcasp", contaPcasp);
        q.put("busca", busca);
        return ResponseEntity.ok(HateoasPageBuilder.toPagedModel(responses, page, size, sort, q));
    }

    private static boolean containsIgnoreCase(String value, String needleLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Buscar bem por tombamento", description = "Consulta um bem patrimonial pelo seu número de tombamento (plaqueta). Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Bem encontrado."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<BemResponse> buscar(
            @Parameter(description = "Número de tombamento (plaqueta) do bem.", example = "PAT-2025-0001") @PathVariable String id) {
        return ResponseEntity.ok(toResponse(service.findBem(id)));
    }

    @GetMapping("/proximos")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Buscar bens próximos por raio geográfico (GeoJSON)",
            description = "Retorna uma GeoJSON `FeatureCollection` com todos os bens georreferenciados dentro do raio informado (via PostGIS `ST_DWithin` em metros), pronta para MapLibre GL JS / MapLibre Native. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "FeatureCollection GeoJSON retornada com sucesso.")
    public ResponseEntity<java.util.Map<String, Object>> buscarProximos(
            @Parameter(description = "Latitude de referência (WGS 84).", example = "-15.601411") @RequestParam double lat,
            @Parameter(description = "Longitude de referência (WGS 84).", example = "-56.097892") @RequestParam double lon,
            @Parameter(description = "Raio de busca em metros (1 a 500000).", example = "1000") @RequestParam(defaultValue = "1000") double raioMetros) {
        var proximos = service.buscarBensProximos(lat, lon, raioMetros);
        var features = proximos.stream().map(bp -> {
            var b = bp.bem();
            var props = new java.util.LinkedHashMap<String, Object>();
            props.put("id", b.getId());
            props.put("serial", b.getSerial());
            props.put("situacao", b.getSituacao().name());
            props.put("statusBaixa", b.isStatusBaixa());
            props.put("localId", b.getLocalId());
            props.put("contaPcasp", b.getContaPcasp());
            props.put("distanciaMetros", Math.round(bp.distanciaMetros() * 100.0) / 100.0);
            var geom = java.util.Map.<String, Object>of(
                    "type", "Point",
                    "coordinates", java.util.List.of(b.getCoordenada().longitude(), b.getCoordenada().latitude()));
            return java.util.Map.<String, Object>of("type", "Feature", "id", b.getId(), "geometry", geom, "properties", props);
        }).toList();
        return ResponseEntity.ok(java.util.Map.of("type", "FeatureCollection", "features", features));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Cadastrar bem patrimonial",
            description = "Incorpora um novo bem patrimonial vinculando material, modelo, fornecedor, local físico e metadados contábeis/geoespaciais (Fase 8 / NBC TSP 07). Operação auditada no MongoDB. Requer permissão `patrimonio:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Bem cadastrado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do bem cadastrado.", schema = @Schema(type = "string", example = "/api/v1/patrimonio/bens/PAT-2025-0001"))),
            @ApiResponse(responseCode = "409", description = "Número de tombamento ou número de série já cadastrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (campos obrigatórios, situação inválida ou IDs inexistentes).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> cadastrar(@Valid @RequestBody CadastrarRequest req) {
        CoordenadaGeografica coord = (req.latitude() != null && req.longitude() != null)
                ? new CoordenadaGeografica(req.latitude(), req.longitude()) : null;
        BemPatrimonial.TipoIncorporacao tipoInc = req.tipoIncorporacao() != null && !req.tipoIncorporacao().isBlank()
                ? BemPatrimonial.TipoIncorporacao.valueOf(req.tipoIncorporacao().trim().toUpperCase()) : null;
        BemPatrimonial.EstadoConservacao conservacao = req.estadoConservacao() != null && !req.estadoConservacao().isBlank()
                ? BemPatrimonial.EstadoConservacao.valueOf(req.estadoConservacao().trim().toUpperCase()) : null;
        BemPatrimonial.ClassificacaoInservibilidade inserv = req.classificacaoInservibilidade() != null && !req.classificacaoInservibilidade().isBlank()
                ? BemPatrimonial.ClassificacaoInservibilidade.valueOf(req.classificacaoInservibilidade().trim().toUpperCase()) : null;
        boolean depreciavel = req.depreciavel() == null || req.depreciavel();
        service.cadastrarBemCompleto(req.id(), req.serial(),
                BemPatrimonial.Situacao.valueOf(req.situacao()),
                req.observacao(), req.imagem(),
                req.materialId(), req.modeloId(), req.fornecedorId(), req.localId(),
                coord, req.unidadeGestoraId(), req.contaPcasp(), tipoInc, req.dataAquisicao(),
                req.numeroEmpenho(), req.notaFiscal(), req.processoAdministrativo(),
                conservacao, inserv, depreciavel);
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(req.id()).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar bem patrimonial",
            description = "Atualiza situação, número de série, observação, imagem, estado de conservação e classificação de inservibilidade de um bem ativo. Bens já baixados não podem ser alterados (`422`). Exige `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Bem atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Bem já baixado ou dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Valid @RequestBody AlterarRequest req) {
        BemPatrimonial.EstadoConservacao conservacao = req.estadoConservacao() != null && !req.estadoConservacao().isBlank()
                ? BemPatrimonial.EstadoConservacao.valueOf(req.estadoConservacao().trim().toUpperCase()) : null;
        BemPatrimonial.ClassificacaoInservibilidade inserv = req.classificacaoInservibilidade() != null && !req.classificacaoInservibilidade().isBlank()
                ? BemPatrimonial.ClassificacaoInservibilidade.valueOf(req.classificacaoInservibilidade().trim().toUpperCase()) : null;
        service.alterarBemCompleto(id, BemPatrimonial.Situacao.valueOf(req.situacao()),
                req.serial(), req.observacao(), req.imagem(), conservacao, inserv, req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover bem patrimonial",
            description = "Remove um bem ainda não baixado/tombado definitivamente. **Atenção:** bens com baixa registrada têm exclusão física bloqueada (`422`) por conformidade pública; use o fluxo formal de baixa. Requer permissão `patrimonio:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Bem removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Exclusão física bloqueada (bem já possui baixa formal).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerBem(id, version);
        return ResponseEntity.noContent().build();
    }

    private BemResponse toResponse(BemPatrimonial b) {
        return toResponseStatic(b);
    }

    static BemResponse toResponseStatic(BemPatrimonial b) {
        CoordenadaGeografica c = b.getCoordenada();
        var r = new BemResponse(b.getId(), b.getSerial(), b.getSituacao().name(),
                b.isStatusBaixa(), b.getObservacao(), b.getImagem(),
                b.getMaterialId(), b.getModeloId(), b.getFornecedorId(), b.getLocalId(),
                c != null ? c.latitude() : null,
                c != null ? c.longitude() : null,
                b.getUnidadeGestoraId(), b.getContaPcasp(),
                b.getTipoIncorporacao() != null ? b.getTipoIncorporacao().name() : null,
                b.getDataAquisicao(), b.getNumeroEmpenho(), b.getNotaFiscal(),
                b.getProcessoAdministrativo(),
                b.getEstadoConservacao() != null ? b.getEstadoConservacao().name() : null,
                b.getClassificacaoInservibilidade() != null ? b.getClassificacaoInservibilidade().name() : null,
                b.isDepreciavel(),
                b.getVersion());
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(b.getId())).withSelfRel());
        r.add(linkTo(methodOn(BemPatrimonialController.class).listar(null, null, null, null, null, null, null, 0, 20, null)).withRel("bens"));
        if (b.getImagem() != null && !b.getImagem().isBlank()) {
            r.add(linkTo(methodOn(BemMidiaController.class).obterFoto(b.getId())).withRel("imagem"));
        }
        r.add(linkTo(methodOn(BemMidiaController.class).listarAnexos(b.getId())).withRel("anexos"));
        r.add(linkTo(methodOn(BemMidiaController.class).dossiePdf(b.getId(), false, null)).withRel("dossie-pdf"));
        return r;
    }

    @Schema(name = "BemCadastrarRequest", description = "Dados para incorporação de novo bem patrimonial (inclui campos públicos NBC TSP 07 / MCASP / Geo).")
    record CadastrarRequest(
            @Schema(description = "Número único de tombamento (plaqueta).", example = "PAT-2025-0001")
            @NotBlank @Size(max = 50) String id,
            @Schema(description = "Número de série do fabricante (opcional).", example = "SN-DELL-998877")
            @Size(max = 100) String serial,
            @Schema(description = "Situação operacional do bem.", example = "ATIVO", allowableValues = {"ATIVO", "INATIVO"})
            @NotBlank @Pattern(regexp = "ATIVO|INATIVO") String situacao,
            @Schema(description = "Observações adicionais sobre o bem.", example = "Adquirido via Pregão Eletrônico 012/2025")
            @Size(max = 500) String observacao,
            @Schema(description = "Chave da foto do bem no Silo (preferencialmente enviada via PUT /imagem).")
            @Size(max = 255) String imagem,
            @Schema(description = "ID do material no catálogo.", example = "1")
            @NotNull @Positive Long materialId,
            @Schema(description = "ID do modelo no catálogo.", example = "1")
            @NotNull @Positive Long modeloId,
            @Schema(description = "ID do fornecedor no catálogo.", example = "1")
            @NotNull @Positive Long fornecedorId,
            @Schema(description = "ID do local físico de alocação inicial.", example = "1")
            @NotNull @Positive Long localId,
            @Schema(description = "Latitude inicial (WGS 84, opcional).", example = "-15.601411") Double latitude,
            @Schema(description = "Longitude inicial (WGS 84, opcional).", example = "-56.097892") Double longitude,
            @Schema(description = "ID da Unidade Gestora.", example = "1") Long unidadeGestoraId,
            @Schema(description = "Conta contábil PCASP.", example = "1.2.3.1.1.01.02") @Size(max = 20) String contaPcasp,
            @Schema(description = "Tipo de incorporação.", example = "COMPRA",
                    allowableValues = {"COMPRA", "DOACAO", "CESSAO", "PERMUTA", "TRANSFERENCIA_EXTERNA", "FABRICACAO_PROPRIA", "COMODATO"})
            String tipoIncorporacao,
            @Schema(description = "Data de aquisição/incorporação.", example = "2026-01-15") java.time.LocalDate dataAquisicao,
            @Schema(description = "Número da nota de empenho.", example = "2026NE000412") @Size(max = 50) String numeroEmpenho,
            @Schema(description = "Número da nota fiscal.", example = "NF-45920") @Size(max = 50) String notaFiscal,
            @Schema(description = "Processo administrativo.", example = "PROC-2026/00102") @Size(max = 100) String processoAdministrativo,
            @Schema(description = "Estado de conservação.", example = "BOM", allowableValues = {"OTIMO", "BOM", "REGULAR", "PRECARIO"})
            String estadoConservacao,
            @Schema(description = "Classificação de inservibilidade.", allowableValues = {"OCIOSO", "RECUPERAVEL", "ANTIECONOMICO", "IRRECUPERAVEL"})
            String classificacaoInservibilidade,
            @Schema(description = "Indica se o bem sofre depreciação (padrão true; terrenos usam false).", example = "true")
            Boolean depreciavel) {}

    @Schema(name = "BemAlterarRequest", description = "Dados para atualização de um bem patrimonial ativo.")
    record AlterarRequest(
            @Schema(description = "Situação operacional do bem.", example = "ATIVO", allowableValues = {"ATIVO", "INATIVO"})
            @NotBlank @Pattern(regexp = "ATIVO|INATIVO") String situacao,
            @Schema(description = "Número de série do fabricante.", example = "SN-DELL-998877")
            @Size(max = 100) String serial,
            @Schema(description = "Observações adicionais.", example = "Manutenção preventiva realizada em 05/2025")
            @Size(max = 500) String observacao,
            @Schema(description = "Chave da foto no Silo.")
            @Size(max = 255) String imagem,
            @Schema(description = "Estado de conservação.", example = "BOM", allowableValues = {"OTIMO", "BOM", "REGULAR", "PRECARIO"})
            String estadoConservacao,
            @Schema(description = "Classificação de inservibilidade.", allowableValues = {"OCIOSO", "RECUPERAVEL", "ANTIECONOMICO", "IRRECUPERAVEL"})
            String classificacaoInservibilidade,
            @Schema(description = "Versão atual do registro (concorrência otimista).", example = "0")
            @NotNull Integer version) {}

    @Schema(name = "BemResponse", description = "Representação HATEOAS completa de um bem patrimonial.")
    static class BemResponse extends RepresentationModel<BemResponse> {
        @Schema(description = "Número de tombamento.", example = "PAT-2025-0001") public final String id;
        @Schema(description = "Número de série.", example = "SN-DELL-998877") public final String serial;
        @Schema(description = "Situação operacional.", example = "ATIVO", allowableValues = {"ATIVO", "INATIVO"}) public final String situacao;
        @Schema(description = "Observações.") public final String observacao;
        @Schema(description = "Chave da imagem no Silo.") public final String imagem;
        @Schema(description = "Indica se o bem possui baixa formal registrada.", example = "false") public final boolean statusBaixa;
        @Schema(description = "ID do material.", example = "1") public final Long materialId;
        @Schema(description = "ID do modelo.", example = "1") public final Long modeloId;
        @Schema(description = "ID do fornecedor.", example = "1") public final Long fornecedorId;
        @Schema(description = "ID do local físico atual.", example = "1") public final Long localId;
        @Schema(description = "Latitude atual (WGS 84).", example = "-15.601411") public final Double latitude;
        @Schema(description = "Longitude atual (WGS 84).", example = "-56.097892") public final Double longitude;
        @Schema(description = "ID da Unidade Gestora.", example = "1") public final Long unidadeGestoraId;
        @Schema(description = "Conta contábil PCASP.", example = "1.2.3.1.1.01.02") public final String contaPcasp;
        @Schema(description = "Tipo de incorporação.", example = "COMPRA") public final String tipoIncorporacao;
        @Schema(description = "Data de aquisição.", example = "2026-01-15") public final java.time.LocalDate dataAquisicao;
        @Schema(description = "Número de empenho.") public final String numeroEmpenho;
        @Schema(description = "Número da nota fiscal.") public final String notaFiscal;
        @Schema(description = "Processo administrativo.") public final String processoAdministrativo;
        @Schema(description = "Estado de conservação.") public final String estadoConservacao;
        @Schema(description = "Classificação de inservibilidade.") public final String classificacaoInservibilidade;
        @Schema(description = "Indica se o bem sofre depreciação.", example = "true") public final boolean depreciavel;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        BemResponse(String id, String serial, String situacao, boolean statusBaixa,
                    String observacao, String imagem,
                    Long materialId, Long modeloId, Long fornecedorId, Long localId,
                    Double latitude, Double longitude,
                    Long unidadeGestoraId, String contaPcasp, String tipoIncorporacao,
                    java.time.LocalDate dataAquisicao, String numeroEmpenho, String notaFiscal,
                    String processoAdministrativo, String estadoConservacao,
                    String classificacaoInservibilidade, boolean depreciavel, int version) {
            this.id = id; this.serial = serial; this.situacao = situacao;
            this.statusBaixa = statusBaixa; this.observacao = observacao; this.imagem = imagem;
            this.materialId = materialId; this.modeloId = modeloId;
            this.fornecedorId = fornecedorId; this.localId = localId;
            this.latitude = latitude; this.longitude = longitude;
            this.unidadeGestoraId = unidadeGestoraId; this.contaPcasp = contaPcasp;
            this.tipoIncorporacao = tipoIncorporacao; this.dataAquisicao = dataAquisicao;
            this.numeroEmpenho = numeroEmpenho; this.notaFiscal = notaFiscal;
            this.processoAdministrativo = processoAdministrativo;
            this.estadoConservacao = estadoConservacao;
            this.classificacaoInservibilidade = classificacaoInservibilidade;
            this.depreciavel = depreciavel; this.version = version;
        }
    }
}

