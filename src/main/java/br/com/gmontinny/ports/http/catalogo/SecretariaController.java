package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Secretaria;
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
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/catalogo/secretarias")
@Tag(name = "Catálogo — Secretarias", description = "Órgãos e secretarias da estrutura administrativa que agrupam setores e locais.")
public class SecretariaController {

    private final CatalogoService service;

    public SecretariaController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar secretarias", description = "Lista todas as secretarias cadastradas (cache Redis 1h). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de secretarias retornada com sucesso.")
    ResponseEntity<CollectionModel<SecretariaResponse>> listar() {
        var items = service.listarSecretarias().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(SecretariaController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar secretaria", description = "Cadastra uma nova secretaria. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Secretaria criada com sucesso.",
                    headers = @Header(name = "Location", description = "URI da secretaria criada.", schema = @Schema(type = "string", example = "/api/v1/catalogo/secretarias/1"))),
            @ApiResponse(responseCode = "422", description = "Descrição ausente ou inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody DescricaoRequest req) {
        var id = service.criarSecretaria(req.descricao(), req.sigla());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar secretaria", description = "Atualiza a descrição e a sigla da secretaria. Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Secretaria atualizada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Secretaria não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID da secretaria.", example = "1") @PathVariable Long id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarSecretaria(id, req.descricao(), req.sigla(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover secretaria", description = "Exclui uma secretaria pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Secretaria removida com sucesso."),
            @ApiResponse(responseCode = "404", description = "Secretaria não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID da secretaria.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerSecretaria(id, version);
        return ResponseEntity.noContent().build();
    }

    private SecretariaResponse toResponse(Secretaria s) {
        var r = new SecretariaResponse(s.getId(), s.getDescricao(), s.getSigla(), s.getVersion());
        r.add(linkTo(methodOn(SecretariaController.class).listar()).withRel("secretarias"));
        return r;
    }

    @Schema(name = "SecretariaCriarRequest", description = "Dados para cadastro de secretaria.")
    record DescricaoRequest(
            @Schema(description = "Nome da secretaria ou órgão.", example = "Secretaria de Estado de Planejamento e Gestão") @NotBlank String descricao,
            @Schema(description = "Sigla oficial do órgão/secretaria (opcional, normalizada em maiúsculas).", example = "SEPLAG") @Size(max = 20) String sigla) {}

    @Schema(name = "SecretariaAlterarRequest", description = "Dados para atualização de secretaria.")
    record AlterarRequest(
            @Schema(description = "Novo nome da secretaria.", example = "Secretaria de Estado de Planejamento e Gestão") @NotBlank String descricao,
            @Schema(description = "Nova sigla oficial do órgão/secretaria (opcional, normalizada em maiúsculas).", example = "SEPLAG") @Size(max = 20) String sigla,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "SecretariaResponse", description = "Representação HATEOAS de uma secretaria.")
    static class SecretariaResponse extends RepresentationModel<SecretariaResponse> {
        @Schema(description = "ID da secretaria.", example = "1") public final Long id;
        @Schema(description = "Nome da secretaria.", example = "Secretaria de Estado de Planejamento e Gestão") public final String descricao;
        @Schema(description = "Sigla da secretaria.", example = "SEPLAG") public final String sigla;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        SecretariaResponse(Long id, String descricao, String sigla, int version) {
            this.id = id; this.descricao = descricao; this.sigla = sigla; this.version = version;
        }
    }
}

