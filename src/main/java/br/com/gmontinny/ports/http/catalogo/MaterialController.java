package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Material;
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
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/catalogo/materiais")
@Tag(name = "Catálogo — Materiais", description = "Tipos de materiais permanentes vinculados a um subgrupo (ex.: Notebook Corporativo, Cadeira Giratória).")
public class MaterialController {

    private final CatalogoService service;

    public MaterialController(CatalogoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar materiais", description = "Lista todos os materiais cadastrados (cache Redis 1h). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de materiais retornada com sucesso.")
    ResponseEntity<CollectionModel<MaterialResponse>> listar() {
        List<MaterialResponse> items = service.listarMateriais().stream()
                .map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(MaterialController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar material", description = "Cadastra um novo material associado a um subgrupo existente. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Material criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do material criado.", schema = @Schema(type = "string", example = "/api/v1/catalogo/materiais/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (descrição em branco ou `subgrupoId` inválido).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody CriarRequest req) {
        var id = service.criarMaterial(req.descricao(), req.subgrupoId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar material", description = "Atualiza a descrição do material. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Material atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Material não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID do material.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarMaterial(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover material", description = "Remove um material pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Material removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Material não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID do material.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerMaterial(id, version);
        return ResponseEntity.noContent().build();
    }

    private MaterialResponse toResponse(Material m) {
        var r = new MaterialResponse(m.getId(), m.getDescricao(), m.getSubgrupoId(), m.getVersion());
        r.add(linkTo(methodOn(MaterialController.class).listar()).withRel("materiais"));
        return r;
    }

    @Schema(name = "MaterialCriarRequest", description = "Dados para cadastro de material.")
    record CriarRequest(
            @Schema(description = "Descrição do material.", example = "Notebook Corporativo 14\"") @NotBlank String descricao,
            @Schema(description = "ID do subgrupo ao qual o material pertence.", example = "1") @NotNull @Positive Long subgrupoId) {}

    @Schema(name = "MaterialAlterarRequest", description = "Dados para atualização de material.")
    record AlterarRequest(
            @Schema(description = "Nova descrição do material.", example = "Notebook Corporativo 14\" 16GB RAM") @NotBlank String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "MaterialResponse", description = "Representação HATEOAS de um material.")
    static class MaterialResponse extends RepresentationModel<MaterialResponse> {
        @Schema(description = "ID do material.", example = "1") public final Long id;
        @Schema(description = "Descrição do material.", example = "Notebook Corporativo 14\"") public final String descricao;
        @Schema(description = "ID do subgrupo vinculado.", example = "1") public final Long subgrupoId;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        MaterialResponse(Long id, String descricao, Long subgrupoId, int version) {
            this.id = id; this.descricao = descricao; this.subgrupoId = subgrupoId; this.version = version;
        }
    }
}

