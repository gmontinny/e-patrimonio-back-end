package br.com.gmontinny.ports.http;

import br.com.gmontinny.application.identity.AccountService;
import br.com.gmontinny.application.identity.IdentityStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.Valid;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/accounts/{userId}/permissoes")
@Tag(name = "Permissões", description = "Permissões granulares por usuário e recurso (inserir, consultar, alterar, excluir).")
public class PermissaoController {

    private final AccountService accounts;

    public PermissaoController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Permissões", summary = "Listar permissões de um usuário",
            description = "Lista todas as permissões concedidas a um usuário por recurso (cache Redis de 5 min). Requer permissão `permissoes:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de permissões retornada com sucesso.")
    public ResponseEntity<CollectionModel<PermissaoResponse>> listPermissoes(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000") @PathVariable String userId,
            @AuthenticationPrincipal String callerId) {
        var items = accounts.listPermissoes(userId).stream().map(this::toPermissaoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(PermissaoController.class).listPermissoes(userId, null)).withSelfRel()));
    }

    @GetMapping("/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Permissões", summary = "Consultar permissão específica",
            description = "Retorna as flags de permissão (`inserir`, `consultar`, `alterar`, `excluir`) de um usuário em um recurso. Requer permissão `permissoes:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Permissão encontrada."),
            @ApiResponse(responseCode = "404", description = "Permissão não encontrada.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<PermissaoResponse> getPermissao(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000") @PathVariable String userId,
            @Parameter(description = "ID do recurso protegido.", example = "1") @PathVariable Integer recursoId,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toPermissaoResponse(accounts.findPermissao(userId, recursoId)));
    }

    @PutMapping("/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Permissões", summary = "Definir ou atualizar permissão",
            description = "Cria ou atualiza (upsert) as flags de acesso de um usuário em um recurso e invalida o cache de permissões do usuário. Requer permissão `permissoes:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Permissão salva com sucesso."),
            @ApiResponse(responseCode = "409", description = "Conflito de versão ao atualizar permissão existente."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> setPermissao(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000") @PathVariable String userId,
            @Parameter(description = "ID do recurso protegido.", example = "1") @PathVariable Integer recursoId,
            @Valid @RequestBody PermissaoRequest req,
            @AuthenticationPrincipal String callerId) {
        try {
            accounts.setPermissao(userId, recursoId, req.inserir(), req.consultar(), req.alterar(), req.excluir(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(tags = "Permissões", summary = "Revogar permissão",
            description = "Remove o registro de permissão de um usuário para um recurso (retornando ao comportamento padrão deny). Requer permissão `permissoes:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Permissão removida com sucesso."),
            @ApiResponse(responseCode = "404", description = "Permissão não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.")
    })
    public ResponseEntity<Void> deletePermissao(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000") @PathVariable String userId,
            @Parameter(description = "ID do recurso protegido.", example = "1") @PathVariable Integer recursoId,
            @Parameter(description = "Versão atual da permissão.", example = "0") @RequestParam int version,
            @AuthenticationPrincipal String callerId) {
        try {
            accounts.removePermissao(userId, recursoId, version);
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    private PermissaoResponse toPermissaoResponse(IdentityStore.PermissaoRecord p) {
        var resp = new PermissaoResponse(p.recursoId(), p.recursoNome(),
                p.inserir(), p.consultar(), p.alterar(), p.excluir(), p.version());
        resp.add(linkTo(methodOn(PermissaoController.class).getPermissao(p.userId(), p.recursoId(), null)).withSelfRel());
        return resp;
    }

    @Schema(name = "PermissaoRequest", description = "Flags granulares de acesso de um usuário a um recurso.")
    public record PermissaoRequest(
            @Schema(description = "Permite operações de criação (POST).", example = "true") boolean inserir,
            @Schema(description = "Permite operações de leitura (GET).", example = "true") boolean consultar,
            @Schema(description = "Permite operações de atualização (PUT/PATCH).", example = "true") boolean alterar,
            @Schema(description = "Permite operações de exclusão (DELETE).", example = "false") boolean excluir,
            @Schema(description = "Versão atual (informe ao atualizar uma permissão existente; omita ao criar).", example = "0") Integer version) {}

    @Schema(name = "PermissaoResponse", description = "Representação HATEOAS da permissão de um usuário em um recurso.")
    public static class PermissaoResponse extends RepresentationModel<PermissaoResponse> {
        @Schema(description = "ID do recurso protegido.", example = "1") public final Integer recursoId;
        @Schema(description = "Nome técnico do recurso.", example = "patrimonio") public final String recursoNome;
        @Schema(description = "Permite criação.", example = "true") public final boolean inserir;
        @Schema(description = "Permite consulta.", example = "true") public final boolean consultar;
        @Schema(description = "Permite alteração.", example = "true") public final boolean alterar;
        @Schema(description = "Permite exclusão.", example = "false") public final boolean excluir;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        PermissaoResponse(Integer recursoId, String recursoNome,
                          boolean inserir, boolean consultar, boolean alterar,
                          boolean excluir, int version) {
            this.recursoId = recursoId; this.recursoNome = recursoNome;
            this.inserir = inserir; this.consultar = consultar;
            this.alterar = alterar; this.excluir = excluir; this.version = version;
        }
    }
}
