package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Modelo;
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
@RequestMapping("/api/v1/catalogo/modelos")
@Tag(name = "Catálogo — Modelos", description = "Modelos específicos de equipamentos/bens vinculados a uma marca (ex.: Latitude 5440, ThinkPad T14).")
public class ModeloController {

    private final CatalogoService service;

    public ModeloController(CatalogoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar modelos", description = "Lista todos os modelos cadastrados (cache Redis 1h). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de modelos retornada com sucesso.")
    ResponseEntity<CollectionModel<ModeloResponse>> listar() {
        List<ModeloResponse> items = service.listarModelos().stream()
                .map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(ModeloController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar modelo", description = "Cadastra um novo modelo associado a uma marca existente. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Modelo criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do modelo criado.", schema = @Schema(type = "string", example = "/api/v1/catalogo/modelos/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (descrição em branco ou `marcaId` inválido).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody CriarRequest req) {
        var id = service.criarModelo(req.descricao(), req.marcaId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar modelo", description = "Atualiza a descrição do modelo. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Modelo atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Modelo não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID do modelo.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarModelo(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover modelo", description = "Remove um modelo pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Modelo removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Modelo não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID do modelo.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerModelo(id, version);
        return ResponseEntity.noContent().build();
    }

    private ModeloResponse toResponse(Modelo m) {
        var r = new ModeloResponse(m.getId(), m.getDescricao(), m.getMarcaId(), m.getVersion());
        r.add(linkTo(methodOn(ModeloController.class).listar()).withRel("modelos"));
        return r;
    }

    @Schema(name = "ModeloCriarRequest", description = "Dados para cadastro de modelo.")
    record CriarRequest(
            @Schema(description = "Nome do modelo.", example = "Latitude 5440") @NotBlank String descricao,
            @Schema(description = "ID da marca fabricante.", example = "1") @NotNull @Positive Long marcaId) {}

    @Schema(name = "ModeloAlterarRequest", description = "Dados para atualização de modelo.")
    record AlterarRequest(
            @Schema(description = "Novo nome do modelo.", example = "Latitude 5440 Gen 13") @NotBlank String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "ModeloResponse", description = "Representação HATEOAS de um modelo.")
    static class ModeloResponse extends RepresentationModel<ModeloResponse> {
        @Schema(description = "ID do modelo.", example = "1") public final Long id;
        @Schema(description = "Nome do modelo.", example = "Latitude 5440") public final String descricao;
        @Schema(description = "ID da marca vinculada.", example = "1") public final Long marcaId;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        ModeloResponse(Long id, String descricao, Long marcaId, int version) {
            this.id = id; this.descricao = descricao; this.marcaId = marcaId; this.version = version;
        }
    }
}

