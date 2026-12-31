package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Setor;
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
@RequestMapping("/api/v1/catalogo/setores")
@Tag(name = "Catálogo — Setores", description = "Departamentos e setores internos vinculados às secretarias (ex.: TI, Almoxarifado, Contabilidade).")
public class SetorController {

    private final CatalogoService service;

    public SetorController(CatalogoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar setores",
            description = "Lista os setores cadastrados (cache Redis 1h), com filtro opcional por `secretariaId` para navegação em cascata (`Secretaria → Setor`). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de setores retornada com sucesso.")
    public ResponseEntity<CollectionModel<SetorResponse>> listar(
            @Parameter(description = "Filtrar setores vinculados a uma Secretaria específica.", example = "1")
            @RequestParam(required = false) Long secretariaId) {
        List<SetorResponse> items = service.listarSetoresPorSecretaria(secretariaId).stream()
                .map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(SetorController.class).listar(secretariaId)).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar setor", description = "Cadastra um novo setor no catálogo vinculado opcionalmente a uma secretaria. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Setor criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do setor criado.", schema = @Schema(type = "string", example = "/api/v1/catalogo/setores/1"))),
            @ApiResponse(responseCode = "422", description = "Descrição ausente ou inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody DescricaoRequest req) {
        var id = service.criarSetor(req.descricao(), req.secretariaId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar setor", description = "Atualiza a descrição e a secretaria vinculada ao setor. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Setor atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Setor não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID do setor.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarSetor(id, req.descricao(), req.secretariaId(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover setor", description = "Remove um setor pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Setor removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Setor não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID do setor.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerSetor(id, version);
        return ResponseEntity.noContent().build();
    }

    private SetorResponse toResponse(Setor s) {
        var r = new SetorResponse(s.getId(), s.getDescricao(), s.getSecretariaId(), s.getVersion());
        r.add(linkTo(methodOn(SetorController.class).listar(s.getSecretariaId())).withRel("setores"));
        r.add(linkTo(methodOn(LocalController.class).listar(s.getId())).withRel("locais"));
        return r;
    }

    @Schema(name = "SetorCriarRequest", description = "Dados para cadastro de setor.")
    record DescricaoRequest(
            @Schema(description = "Nome do setor.", example = "Departamento de Tecnologia da Informação") @NotBlank String descricao,
            @Schema(description = "ID da secretaria vinculada (opcional).", example = "1") @Positive Long secretariaId) {}

    @Schema(name = "SetorAlterarRequest", description = "Dados para atualização de setor.")
    record AlterarRequest(
            @Schema(description = "Novo nome do setor.", example = "Coordenadoria de Tecnologia da Informação") @NotBlank String descricao,
            @Schema(description = "ID da secretaria vinculada (opcional).", example = "1") @Positive Long secretariaId,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "SetorResponse", description = "Representação HATEOAS de um setor.")
    static class SetorResponse extends RepresentationModel<SetorResponse> {
        @Schema(description = "ID do setor.", example = "1") public final Long id;
        @Schema(description = "Nome do setor.", example = "Departamento de Tecnologia da Informação") public final String descricao;
        @Schema(description = "ID da secretaria vinculada.", example = "1") public final Long secretariaId;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        SetorResponse(Long id, String descricao, Long secretariaId, int version) {
            this.id = id; this.descricao = descricao; this.secretariaId = secretariaId; this.version = version;
        }
    }
}

