package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.catalogo.Local;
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
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/catalogo/locais")
@Tag(name = "Catálogo — Locais", description = "Salas, prédios e locais físicos de alocação de bens, com suporte a georreferenciamento (SRID 4326 / PostGIS).")
public class LocalController {

    private final CatalogoService service;

    public LocalController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar locais",
            description = "Lista os locais cadastrados com suas coordenadas geográficas (cache Redis 1h), com filtro opcional por `setorId` para navegação em cascata (`Setor → Local`). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de locais retornada com sucesso.")
    public ResponseEntity<CollectionModel<LocalResponse>> listar(
            @Parameter(description = "Filtrar locais vinculados a um Setor específico.", example = "1")
            @RequestParam(required = false) Long setorId) {
        var items = service.listarLocaisPorSetor(setorId).stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(LocalController.class).listar(setorId)).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar local", description = "Cadastra um novo local físico vinculado a um setor. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Local criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do local criado.", schema = @Schema(type = "string", example = "/api/v1/catalogo/locais/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody CriarRequest req) {
        var id = service.criarLocal(req.descricao(), req.setorId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar local", description = "Atualiza a descrição de um local existente. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Local atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Local não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID do local.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarLocal(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/coordenada")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Georreferenciar local",
            description = "Define ou atualiza a latitude e longitude (WGS 84 / SRID 4326) de um local para visualização em mapa e rastreamento espacial. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Coordenada atualizada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Local não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Latitude fora de [-90, 90] ou longitude fora de [-180, 180].", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> georreferenciar(
            @Parameter(description = "ID do local.", example = "1") @PathVariable Long id,
            @Valid @RequestBody CoordenadaRequest req) {
        service.georreferenciarLocal(id, req.latitude(), req.longitude(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover local", description = "Exclui um local pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Local removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Local não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID do local.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerLocal(id, version);
        return ResponseEntity.noContent().build();
    }

    private LocalResponse toResponse(Local l) {
        CoordenadaGeografica c = l.getCoordenada();
        var r = new LocalResponse(l.getId(), l.getDescricao(), l.getSetorId(),
                c != null ? c.latitude() : null,
                c != null ? c.longitude() : null,
                l.getVersion());
        r.add(linkTo(methodOn(LocalController.class).listar(l.getSetorId())).withRel("locais"));
        return r;
    }

    @Schema(name = "LocalCriarRequest", description = "Dados para cadastro de local físico.")
    record CriarRequest(
            @Schema(description = "Descrição da sala ou dependência.", example = "Sala 204 — Bloco B (Sede Administrativa)") @NotBlank String descricao,
            @Schema(description = "ID do setor responsável pelo local.", example = "1") @Positive Long setorId) {}

    @Schema(name = "LocalAlterarRequest", description = "Dados para atualização de local.")
    record AlterarRequest(
            @Schema(description = "Nova descrição do local.", example = "Sala 204 — Bloco B (2º Andar)") @NotBlank String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "LocalCoordenadaRequest", description = "Coordenadas geográficas no padrão WGS 84 (SRID 4326).")
    record CoordenadaRequest(
            @Schema(description = "Latitude entre -90.0 e 90.0.", example = "-15.601411")
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @Schema(description = "Longitude entre -180.0 e 180.0.", example = "-56.097892")
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @Schema(description = "Versão atual do registro.", example = "0")
            @NotNull Integer version) {}

    @Schema(name = "LocalResponse", description = "Representação HATEOAS de um local físico.")
    static class LocalResponse extends RepresentationModel<LocalResponse> {
        @Schema(description = "ID do local.", example = "1") public final Long id;
        @Schema(description = "Descrição do local.", example = "Sala 204 — Bloco B") public final String descricao;
        @Schema(description = "ID do setor vinculado.", example = "1") public final Long setorId;
        @Schema(description = "Latitude (WGS 84), se georreferenciado.", example = "-15.601411") public final Double latitude;
        @Schema(description = "Longitude (WGS 84), se georreferenciado.", example = "-56.097892") public final Double longitude;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        LocalResponse(Long id, String descricao, Long setorId, Double latitude, Double longitude, int version) {
            this.id = id; this.descricao = descricao; this.setorId = setorId;
            this.latitude = latitude; this.longitude = longitude; this.version = version;
        }
    }
}

