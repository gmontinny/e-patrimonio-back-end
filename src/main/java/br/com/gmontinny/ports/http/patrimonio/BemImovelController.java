package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.BemImovelService;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.patrimonio.BemImovel;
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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/imoveis")
@Tag(name = "Patrimônio — Bens Imóveis (PostGIS MultiPolygon)",
        description = "Gestão de patrimônio imobiliário público (matrícula, cartório, CAR/SIGEF, situação fundiária), geometria MultiPolygon SRID 4326 com cálculo geodésico de área (`ST_Area`), detecção de sobreposições (`ST_Intersects`) e exportação GeoJSON para MapLibre.")
public class BemImovelController {

    private final BemImovelService service;
    private final ObjectMapper objectMapper;

    public BemImovelController(BemImovelService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar bens imóveis (paginado + filtros)",
            description = "Retorna `PagedModel` HATEOAS com filtros por `tipoImovel`, `situacaoFundiaria` e `busca` textual, além de ordenação e link `geojson`. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Página de imóveis retornada com sucesso.")
    public ResponseEntity<PagedModel<ImovelResponse>> listar(
            @Parameter(description = "Filtrar por tipo de imóvel.") @RequestParam(required = false) String tipoImovel,
            @Parameter(description = "Filtrar por situação fundiária.") @RequestParam(required = false) String situacaoFundiaria,
            @Parameter(description = "Busca textual (tombamento, matrícula, endereço, comarca).") @RequestParam(required = false) String busca,
            @Parameter(description = "Página (0-indexed).", example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Tamanho da página (padrão 20, máx 200).", example = "20") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Ordenação `campo,asc|desc`.", example = "bemId,asc") @RequestParam(required = false) String sort) {
        String buscaNorm = (busca != null && !busca.isBlank()) ? busca.trim().toLowerCase(java.util.Locale.ROOT) : null;
        var filtered = service.listar().stream()
                .filter(i -> tipoImovel == null || tipoImovel.isBlank() || i.getTipoImovel().name().equalsIgnoreCase(tipoImovel.trim()))
                .filter(i -> situacaoFundiaria == null || situacaoFundiaria.isBlank() || i.getSituacaoFundiaria().name().equalsIgnoreCase(situacaoFundiaria.trim()))
                .filter(i -> {
                    if (buscaNorm == null) return true;
                    return (i.getBemId() != null && i.getBemId().toLowerCase(java.util.Locale.ROOT).contains(buscaNorm))
                            || (i.getMatriculaCartorio() != null && i.getMatriculaCartorio().toLowerCase(java.util.Locale.ROOT).contains(buscaNorm))
                            || (i.getEnderecoCompleto() != null && i.getEnderecoCompleto().toLowerCase(java.util.Locale.ROOT).contains(buscaNorm))
                            || (i.getComarca() != null && i.getComarca().toLowerCase(java.util.Locale.ROOT).contains(buscaNorm));
                })
                .toList();
        var sorted = HateoasPageBuilder.sort(filtered, sort, Map.of(
                "bemId", BemImovel::getBemId,
                "tipoImovel", i -> i.getTipoImovel().name(),
                "situacaoFundiaria", i -> i.getSituacaoFundiaria().name(),
                "areaGeodesicaM2", BemImovel::getAreaGeodesicaM2
        ));
        var items = sorted.stream().map(this::toResponse).toList();
        Map<String, Object> q = new LinkedHashMap<>();
        q.put("tipoImovel", tipoImovel);
        q.put("situacaoFundiaria", situacaoFundiaria);
        q.put("busca", busca);
        var model = HateoasPageBuilder.toPagedModel(items, page, size, sort, q);
        model.add(linkTo(methodOn(BemImovelController.class).geojson()).withRel("geojson"));
        return ResponseEntity.ok(model);
    }

    @GetMapping("/geojson")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Exportar imóveis em GeoJSON FeatureCollection",
            description = "Retorna uma `FeatureCollection` GeoJSON (SRID 4326) de todos os imóveis georreferenciados pronta para renderização em **MapLibre GL JS** e **MapLibre Native**. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "FeatureCollection GeoJSON gerada com sucesso.")
    public ResponseEntity<Map<String, Object>> geojson() {
        List<Map<String, Object>> features = service.listar().stream()
                .filter(i -> i.getGeometriaGeoJson() != null && !i.getGeometriaGeoJson().isBlank())
                .map(i -> {
                    Map<String, Object> props = new LinkedHashMap<>();
                    props.put("bemId", i.getBemId());
                    props.put("tipoImovel", i.getTipoImovel().name());
                    props.put("matriculaCartorio", i.getMatriculaCartorio());
                    props.put("situacaoFundiaria", i.getSituacaoFundiaria().name());
                    props.put("enderecoCompleto", i.getEnderecoCompleto());
                    props.put("areaTerrenoM2", i.getAreaTerrenoM2());
                    props.put("areaConstruidaM2", i.getAreaConstruidaM2());
                    props.put("areaGeodesicaM2", i.getAreaGeodesicaM2());
                    Object geomObj = parseJsonNode(i.getGeometriaGeoJson());
                    Map<String, Object> f = new LinkedHashMap<>();
                    f.put("type", "Feature");
                    f.put("id", i.getBemId());
                    f.put("geometry", geomObj);
                    f.put("properties", props);
                    return f;
                })
                .toList();
        return ResponseEntity.ok(Map.of("type", "FeatureCollection", "features", features));
    }

    @GetMapping("/{bemId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar imóvel por tombamento",
            description = "Retorna os detalhes cartorários, fundiários e geoespaciais de um bem imóvel. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Imóvel encontrado."),
            @ApiResponse(responseCode = "404", description = "Imóvel não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<ImovelResponse> buscar(
            @Parameter(description = "Número de tombamento do bem.", example = "IMV-2026-0001") @PathVariable String bemId) {
        return ResponseEntity.ok(toResponse(service.buscar(bemId)));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Cadastrar imóvel vinculado a um bem patrimonial",
            description = "Cria o registro 1:1 em `bem_imovel`. Aplica automaticamente a regra contábil NBC TSP 07 (`TERRENO`/`GLEBA`/`AREA_INSTITUCIONAL` → `depreciavel=false`; `EDIFICACAO`/`SALA_COMERCIAL` → `depreciavel=true`). Aceita GeoJSON `Polygon`/`MultiPolygon` opcional. Requer permissão `patrimonio:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Imóvel cadastrado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do imóvel cadastrado.", schema = @Schema(type = "string"))),
            @ApiResponse(responseCode = "404", description = "Bem patrimonial não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Imóvel já cadastrado para este bem.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados ou geometria GeoJSON inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<ImovelResponse> cadastrar(@Valid @RequestBody CadastrarImovelRequest req) {
        String geoJsonStr = toGeoJsonString(req.geometria());
        BemImovel salvo = service.cadastrar(
                req.bemId(),
                BemImovel.TipoImovel.valueOf(req.tipoImovel().trim().toUpperCase()),
                req.matriculaCartorio(), req.cartorioRegistro(), req.comarca(),
                req.inscricaoImobiliaria(), req.codigoCar(), req.codigoSigef(),
                BemImovel.SituacaoFundiaria.valueOf(req.situacaoFundiaria().trim().toUpperCase()),
                req.enderecoCompleto(), req.municipioIbge(),
                req.areaTerrenoM2(), req.areaConstruidaM2(), geoJsonStr);
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{bemId}").buildAndExpand(salvo.getBemId()).toUri();
        return ResponseEntity.created(uri).body(toResponse(salvo));
    }

    @PutMapping("/{bemId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Atualizar dados de um bem imóvel",
            description = "Atualiza dados cartorários, fundiários e áreas do imóvel exigindo `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Imóvel atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Imóvel não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados ou geometria inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<ImovelResponse> atualizar(
            @Parameter(description = "Número de tombamento do bem.", example = "IMV-2026-0001") @PathVariable String bemId,
            @Valid @RequestBody AtualizarImovelRequest req) {
        String geoJsonStr = toGeoJsonString(req.geometria());
        BemImovel salvo = service.atualizar(
                bemId,
                BemImovel.TipoImovel.valueOf(req.tipoImovel().trim().toUpperCase()),
                req.matriculaCartorio(), req.cartorioRegistro(), req.comarca(),
                req.inscricaoImobiliaria(), req.codigoCar(), req.codigoSigef(),
                BemImovel.SituacaoFundiaria.valueOf(req.situacaoFundiaria().trim().toUpperCase()),
                req.enderecoCompleto(), req.municipioIbge(),
                req.areaTerrenoM2(), req.areaConstruidaM2(), geoJsonStr, req.version());
        return ResponseEntity.ok(toResponse(salvo));
    }

    @PutMapping("/{bemId}/geometria")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Atualizar geometria MultiPolygon (PostGIS) e recalcular área geodésica",
            description = "Valida o GeoJSON `Polygon`/`MultiPolygon` via JTS e PostGIS `ST_IsValid`, persiste em `geometry(MultiPolygon, 4326)` e calcula automaticamente `area_geodesica_m2` via `ST_Area(geom::geography)`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Geometria atualizada e área geodésica recalculada."),
            @ApiResponse(responseCode = "404", description = "Imóvel não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Geometria GeoJSON inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<ImovelResponse> atualizarGeometria(
            @Parameter(description = "Número de tombamento do bem.", example = "IMV-2026-0001") @PathVariable String bemId,
            @RequestBody JsonNode geometryNode) {
        String geoJsonStr = toGeoJsonString(geometryNode);
        return ResponseEntity.ok(toResponse(service.atualizarGeometria(bemId, geoJsonStr)));
    }

    @GetMapping("/{bemId}/sobreposicoes")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Detectar sobreposições espaciais com outros imóveis públicos (PostGIS)",
            description = "Executa consulta espacial `ST_Intersects` / `ST_Overlaps` no PostGIS retornando imóveis públicos cuja geometria intersecta o imóvel consultado e a área de interseção em m². Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Análise de sobreposição concluída."),
            @ApiResponse(responseCode = "404", description = "Imóvel não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<CollectionModel<SobreposicaoResponse>> sobreposicoes(
            @Parameter(description = "Número de tombamento do bem.", example = "IMV-2026-0001") @PathVariable String bemId) {
        var items = service.detectarSobreposicoes(bemId).stream().map(this::toSobreposicaoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(BemImovelController.class).sobreposicoes(bemId)).withSelfRel(),
                linkTo(methodOn(BemImovelController.class).buscar(bemId)).withRel("imovel")));
    }

    private ImovelResponse toResponse(BemImovel i) {
        var r = new ImovelResponse(
                i.getBemId(), i.getTipoImovel().name(), i.getTipoImovel().depreciavelPorPadrao(),
                i.getMatriculaCartorio(), i.getCartorioRegistro(), i.getComarca(),
                i.getInscricaoImobiliaria(), i.getCodigoCar(), i.getCodigoSigef(),
                i.getSituacaoFundiaria().name(), i.getEnderecoCompleto(), i.getMunicipioIbge(),
                i.getAreaTerrenoM2(), i.getAreaConstruidaM2(), i.getAreaGeodesicaM2(),
                parseJsonNode(i.getGeometriaGeoJson()), i.getVersion());
        r.add(linkTo(methodOn(BemImovelController.class).buscar(i.getBemId())).withSelfRel());
        r.add(linkTo(methodOn(BemImovelController.class).sobreposicoes(i.getBemId())).withRel("sobreposicoes"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(i.getBemId())).withRel("bem"));
        return r;
    }

    private SobreposicaoResponse toSobreposicaoResponse(PatrimonioStore.SobreposicaoImovel s) {
        var r = new SobreposicaoResponse(s.bemIdSobreposto(), s.matriculaCartorio(),
                s.enderecoCompleto(), s.areaIntersecaoM2());
        r.add(linkTo(methodOn(BemImovelController.class).buscar(s.bemIdSobreposto())).withRel("imovel-sobreposto"));
        return r;
    }

    private String toGeoJsonString(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        if (node.isObject() && node.has("geometry") && !node.has("coordinates")) {
            return objectMapper.writeValueAsString(node.get("geometry"));
        }
        return objectMapper.writeValueAsString(node);
    }

    private Object parseJsonNode(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    @Schema(name = "CadastrarImovelRequest", description = "Dados para cadastro de bem imóvel georreferenciado.")
    public record CadastrarImovelRequest(
            @Schema(description = "Número de tombamento do bem previamente cadastrado.", example = "IMV-2026-0001")
            @NotBlank @Size(max = 50) String bemId,
            @Schema(description = "Tipo do imóvel.", example = "TERRENO",
                    allowableValues = {"TERRENO", "EDIFICACAO", "GLEBA", "SALA_COMERCIAL", "AREA_INSTITUCIONAL"})
            @NotBlank String tipoImovel,
            @Schema(description = "Matrícula no Cartório de Registro de Imóveis.", example = "MAT-45.890") @Size(max = 60) String matriculaCartorio,
            @Schema(description = "Cartório de Registro de Imóveis.", example = "1º Ofício de Registro de Imóveis de Cuiabá") @Size(max = 150) String cartorioRegistro,
            @Schema(description = "Comarca.", example = "Cuiabá/MT") @Size(max = 100) String comarca,
            @Schema(description = "Inscrição imobiliária municipal / RIP.", example = "01.02.045.0120.001") @Size(max = 60) String inscricaoImobiliaria,
            @Schema(description = "Código CAR (Cadastro Ambiental Rural).", example = "MT-5103403-ABCDEF123456") @Size(max = 80) String codigoCar,
            @Schema(description = "Código SIGEF/INCRA.") @Size(max = 80) String codigoSigef,
            @Schema(description = "Situação fundiária.", example = "REGULARIZADO",
                    allowableValues = {"REGULARIZADO", "EM_REGULARIZACAO", "POSSE", "CEDIDO", "INVADIDO"})
            @NotBlank String situacaoFundiaria,
            @Schema(description = "Endereço completo do imóvel.", example = "Av. Historiador Rubens de Mendonça, s/n, CPA, Cuiabá-MT")
            @NotBlank @Size(max = 300) String enderecoCompleto,
            @Schema(description = "Código IBGE do município (7 dígitos).", example = "5103403") @Size(max = 10) String municipioIbge,
            @Schema(description = "Área escriturada do terreno (m²).", example = "4500.00") BigDecimal areaTerrenoM2,
            @Schema(description = "Área construída (m²).", example = "1200.00") BigDecimal areaConstruidaM2,
            @Schema(description = "Geometria GeoJSON Polygon ou MultiPolygon (SRID 4326, opcional).") JsonNode geometria) {}

    @Schema(name = "AtualizarImovelRequest", description = "Dados para atualização de bem imóvel.")
    public record AtualizarImovelRequest(
            @NotBlank String tipoImovel,
            @Size(max = 60) String matriculaCartorio,
            @Size(max = 150) String cartorioRegistro,
            @Size(max = 100) String comarca,
            @Size(max = 60) String inscricaoImobiliaria,
            @Size(max = 80) String codigoCar,
            @Size(max = 80) String codigoSigef,
            @NotBlank String situacaoFundiaria,
            @NotBlank @Size(max = 300) String enderecoCompleto,
            @Size(max = 10) String municipioIbge,
            BigDecimal areaTerrenoM2,
            BigDecimal areaConstruidaM2,
            JsonNode geometria,
            @NotNull Integer version) {}

    @Schema(name = "ImovelResponse", description = "Representação HATEOAS de um bem imóvel georreferenciado.")
    public static class ImovelResponse extends RepresentationModel<ImovelResponse> {
        public final String bemId;
        public final String tipoImovel;
        public final boolean depreciavelPadrao;
        public final String matriculaCartorio;
        public final String cartorioRegistro;
        public final String comarca;
        public final String inscricaoImobiliaria;
        public final String codigoCar;
        public final String codigoSigef;
        public final String situacaoFundiaria;
        public final String enderecoCompleto;
        public final String municipioIbge;
        public final BigDecimal areaTerrenoM2;
        public final BigDecimal areaConstruidaM2;
        public final BigDecimal areaGeodesicaM2;
        public final Object geometria;
        public final int version;

        public ImovelResponse(String bemId, String tipoImovel, boolean depreciavelPadrao,
                              String matriculaCartorio, String cartorioRegistro, String comarca,
                              String inscricaoImobiliaria, String codigoCar, String codigoSigef,
                              String situacaoFundiaria, String enderecoCompleto, String municipioIbge,
                              BigDecimal areaTerrenoM2, BigDecimal areaConstruidaM2,
                              BigDecimal areaGeodesicaM2, Object geometria, int version) {
            this.bemId = bemId; this.tipoImovel = tipoImovel; this.depreciavelPadrao = depreciavelPadrao;
            this.matriculaCartorio = matriculaCartorio; this.cartorioRegistro = cartorioRegistro;
            this.comarca = comarca; this.inscricaoImobiliaria = inscricaoImobiliaria;
            this.codigoCar = codigoCar; this.codigoSigef = codigoSigef;
            this.situacaoFundiaria = situacaoFundiaria; this.enderecoCompleto = enderecoCompleto;
            this.municipioIbge = municipioIbge; this.areaTerrenoM2 = areaTerrenoM2;
            this.areaConstruidaM2 = areaConstruidaM2; this.areaGeodesicaM2 = areaGeodesicaM2;
            this.geometria = geometria; this.version = version;
        }
    }

    @Schema(name = "SobreposicaoImovelResponse", description = "Imóvel público com sobreposição espacial detectada via PostGIS.")
    public static class SobreposicaoResponse extends RepresentationModel<SobreposicaoResponse> {
        public final String bemIdSobreposto;
        public final String matriculaCartorio;
        public final String enderecoCompleto;
        public final BigDecimal areaIntersecaoM2;

        public SobreposicaoResponse(String bemIdSobreposto, String matriculaCartorio,
                                    String enderecoCompleto, BigDecimal areaIntersecaoM2) {
            this.bemIdSobreposto = bemIdSobreposto;
            this.matriculaCartorio = matriculaCartorio;
            this.enderecoCompleto = enderecoCompleto;
            this.areaIntersecaoM2 = areaIntersecaoM2;
        }
    }
}
