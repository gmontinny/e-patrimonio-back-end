package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Grupo;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/catalogo/grupos")
@Tag(name = "Catálogo — Grupos", description = "Macrogrupos de classificação de materiais patrimoniais (ex.: Equipamentos de Informática, Mobiliário).")
public class GrupoController {

    private static final String OP = "T(br.com.gmontinny.application.identity.AccountService.Operation)";

    private final CatalogoService service;

    public GrupoController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar grupos", description = "Lista todos os grupos do catálogo (cache Redis 1h). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de grupos retornada com sucesso.")
    ResponseEntity<CollectionModel<GrupoResponse>> listar() {
        var items = service.listarGrupos().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(GrupoController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar grupo", description = "Cadastra um novo grupo de classificação no catálogo. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Grupo criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do grupo criado.", schema = @Schema(type = "string", example = "/api/v1/catalogo/grupos/1"))),
            @ApiResponse(responseCode = "422", description = "Descrição ausente ou em branco.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody DescricaoRequest req) {
        var id = service.criarGrupo(req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar grupo", description = "Atualiza a descrição do grupo. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Grupo atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Grupo não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID do grupo.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarGrupo(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover grupo", description = "Exclui um grupo pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Grupo removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Grupo não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID do grupo.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerGrupo(id, version);
        return ResponseEntity.noContent().build();
    }

    private GrupoResponse toResponse(Grupo g) {
        var r = new GrupoResponse(g.getId(), g.getDescricao(), g.getVersion());
        r.add(linkTo(methodOn(GrupoController.class).listar()).withRel("grupos"));
        return r;
    }

    @Schema(name = "GrupoCriarRequest", description = "Dados para cadastro de grupo.")
    record DescricaoRequest(
            @Schema(description = "Descrição do grupo patrimonial.", example = "Equipamentos de Informática") @NotBlank String descricao) {}

    @Schema(name = "GrupoAlterarRequest", description = "Dados para atualização de grupo.")
    record AlterarRequest(
            @Schema(description = "Nova descrição do grupo.", example = "Equipamentos de TI e Telecom") @NotBlank String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "GrupoResponse", description = "Representação HATEOAS de um grupo.")
    static class GrupoResponse extends RepresentationModel<GrupoResponse> {
        @Schema(description = "ID do grupo.", example = "1") public final Long id;
        @Schema(description = "Descrição do grupo.", example = "Equipamentos de Informática") public final String descricao;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        GrupoResponse(Long id, String descricao, int version) {
            this.id = id; this.descricao = descricao; this.version = version;
        }
    }
}

