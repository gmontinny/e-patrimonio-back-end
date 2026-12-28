package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Marca;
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
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/catalogo/marcas")
@Tag(name = "Catálogo — Marcas", description = "Fabricantes e marcas dos bens patrimoniais (ex.: Dell, Lenovo, HP).")
public class MarcaController {

    private final CatalogoService service;

    public MarcaController(CatalogoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar marcas", description = "Lista todas as marcas cadastradas (cache Redis 1h). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de marcas retornada com sucesso.")
    ResponseEntity<CollectionModel<MarcaResponse>> listar() {
        List<MarcaResponse> items = service.listarMarcas().stream()
                .map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(MarcaController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar marca", description = "Cadastra uma nova marca no catálogo. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Marca criada com sucesso.",
                    headers = @Header(name = "Location", description = "URI da marca criada.", schema = @Schema(type = "string", example = "/api/v1/catalogo/marcas/1"))),
            @ApiResponse(responseCode = "422", description = "Descrição ausente ou inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody DescricaoRequest req) {
        var id = service.criarMarca(req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar marca", description = "Atualiza a descrição da marca. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Marca atualizada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Marca não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID da marca.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarMarca(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover marca", description = "Exclui uma marca pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Marca removida com sucesso."),
            @ApiResponse(responseCode = "404", description = "Marca não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID da marca.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerMarca(id, version);
        return ResponseEntity.noContent().build();
    }

    private MarcaResponse toResponse(Marca m) {
        var r = new MarcaResponse(m.getId(), m.getDescricao(), m.getVersion());
        r.add(linkTo(methodOn(MarcaController.class).listar()).withRel("marcas"));
        return r;
    }

    @Schema(name = "MarcaCriarRequest", description = "Dados para cadastro de marca.")
    record DescricaoRequest(
            @Schema(description = "Nome da marca/fabricante.", example = "Dell") @NotBlank String descricao) {}

    @Schema(name = "MarcaAlterarRequest", description = "Dados para atualização de marca.")
    record AlterarRequest(
            @Schema(description = "Novo nome da marca.", example = "Dell Technologies") @NotBlank String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "MarcaResponse", description = "Representação HATEOAS de uma marca.")
    static class MarcaResponse extends RepresentationModel<MarcaResponse> {
        @Schema(description = "ID da marca.", example = "1") public final Long id;
        @Schema(description = "Nome da marca.", example = "Dell") public final String descricao;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        MarcaResponse(Long id, String descricao, int version) {
            this.id = id; this.descricao = descricao; this.version = version;
        }
    }
}

