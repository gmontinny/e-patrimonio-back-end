package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Subgrupo;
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
@RequestMapping("/api/v1/catalogo/subgrupos")
@Tag(name = "Catálogo — Subgrupos", description = "Subdivisões de classificação dentro de um grupo (ex.: Notebooks, Mesas de Escritório).")
public class SubgrupoController {

    private static final String SVC = "@accountService";
    private static final String OP = "T(br.com.gmontinny.application.identity.AccountService.Operation)";

    private final CatalogoService service;

    public SubgrupoController(CatalogoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar subgrupos", description = "Lista todos os subgrupos cadastrados (cache Redis 1h). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de subgrupos retornada com sucesso.")
    ResponseEntity<CollectionModel<SubgrupoResponse>> listar() {
        List<SubgrupoResponse> items = service.listarSubgrupos().stream()
                .map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(SubgrupoController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar subgrupo", description = "Cadastra um novo subgrupo no catálogo. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Subgrupo criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do subgrupo criado.", schema = @Schema(type = "string", example = "/api/v1/catalogo/subgrupos/1"))),
            @ApiResponse(responseCode = "422", description = "Descrição ausente ou inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody DescricaoRequest req) {
        var id = service.criarSubgrupo(req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar subgrupo", description = "Atualiza a descrição de um subgrupo. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Subgrupo atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Subgrupo não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID do subgrupo.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarSubgrupo(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover subgrupo", description = "Remove um subgrupo pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Subgrupo removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Subgrupo não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID do subgrupo.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerSubgrupo(id, version);
        return ResponseEntity.noContent().build();
    }

    private SubgrupoResponse toResponse(Subgrupo s) {
        var r = new SubgrupoResponse(s.getId(), s.getDescricao(), s.getVersion());
        r.add(linkTo(methodOn(SubgrupoController.class).listar()).withRel("subgrupos"));
        return r;
    }

    @Schema(name = "SubgrupoCriarRequest", description = "Dados para cadastro de subgrupo.")
    record DescricaoRequest(
            @Schema(description = "Descrição do subgrupo.", example = "Computadores Portáteis (Notebooks)") @NotBlank String descricao) {}

    @Schema(name = "SubgrupoAlterarRequest", description = "Dados para atualização de subgrupo.")
    record AlterarRequest(
            @Schema(description = "Nova descrição do subgrupo.", example = "Notebooks e Ultrabooks") @NotBlank String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "SubgrupoResponse", description = "Representação HATEOAS de um subgrupo.")
    static class SubgrupoResponse extends RepresentationModel<SubgrupoResponse> {
        @Schema(description = "ID do subgrupo.", example = "1") public final Long id;
        @Schema(description = "Descrição do subgrupo.", example = "Computadores Portáteis (Notebooks)") public final String descricao;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        SubgrupoResponse(Long id, String descricao, int version) {
            this.id = id; this.descricao = descricao; this.version = version;
        }
    }
}

