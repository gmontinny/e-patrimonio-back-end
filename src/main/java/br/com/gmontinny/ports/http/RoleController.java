package br.com.gmontinny.ports.http;

import br.com.gmontinny.application.identity.AccountService;
import br.com.gmontinny.application.identity.IdentityStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/roles")
@Tag(name = "Perfis (Roles)", description = "Perfis de acesso atribuídos aos usuários (ex.: Administrador, Gestor Patrimonial).")
public class RoleController {

    private final AccountService accounts;

    public RoleController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Perfis (Roles)", summary = "Listar perfis de acesso",
            description = "Lista todos os perfis cadastrados (com cache Redis de 1 hora). Requer permissão `roles:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de perfis retornada com sucesso.")
    public ResponseEntity<CollectionModel<RoleResponse>> listRoles(@AuthenticationPrincipal String callerId) {
        var items = accounts.listRoles().stream().map(this::toRoleResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(RoleController.class).listRoles(null)).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(tags = "Perfis (Roles)", summary = "Criar perfil de acesso",
            description = "Cadastra um novo perfil (role) e invalida o cache de roles. Requer permissão `roles:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Perfil criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do perfil criado.", schema = @Schema(type = "string", example = "/api/v1/roles/1"))),
            @ApiResponse(responseCode = "422", description = "Nome em branco ou inválido.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> createRole(@Valid @RequestBody RoleRequest req,
                                           @AuthenticationPrincipal String callerId) {
        var id = accounts.createRole(req.nome(), req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/roles/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Perfis (Roles)", summary = "Buscar perfil por ID",
            description = "Retorna os detalhes de um perfil pelo ID. Requer permissão `roles:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil encontrado."),
            @ApiResponse(responseCode = "404", description = "Perfil não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<RoleResponse> getRole(
            @Parameter(description = "ID do perfil.", example = "1") @PathVariable Integer id,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toRoleResponse(accounts.findRole(id)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Perfis (Roles)", summary = "Atualizar perfil",
            description = "Altera nome e descrição de um perfil existente. Exige `version`. Requer permissão `roles:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Perfil atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Perfil não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> updateRole(
            @Parameter(description = "ID do perfil.", example = "1") @PathVariable Integer id,
            @Valid @RequestBody RoleUpdateRequest req,
            @AuthenticationPrincipal String callerId) {
        try {
            accounts.updateRole(id, req.nome(), req.descricao(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(tags = "Perfis (Roles)", summary = "Remover perfil",
            description = "Exclui um perfil de acesso pelo ID e versão atual. Requer permissão `roles:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Perfil removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Perfil não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.")
    })
    public ResponseEntity<Void> deleteRole(
            @Parameter(description = "ID do perfil.", example = "1") @PathVariable Integer id,
            @Parameter(description = "Versão atual do registro (concorrência otimista).", example = "0") @RequestParam int version,
            @AuthenticationPrincipal String callerId) {
        try {
            accounts.deleteRole(id, version);
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    private RoleResponse toRoleResponse(IdentityStore.RoleRecord r) {
        var resp = new RoleResponse(r.id(), r.nome(), r.descricao(), r.version());
        resp.add(linkTo(methodOn(RoleController.class).getRole(r.id(), null)).withSelfRel());
        return resp;
    }

    @Schema(name = "RoleRequest", description = "Dados para criação de perfil de acesso.")
    public record RoleRequest(
            @Schema(description = "Nome único do perfil.", example = "GESTOR_PATRIMONIO") @NotBlank String nome,
            @Schema(description = "Descrição das responsabilidades do perfil.", example = "Responsável pela gestão de bens e inventário") String descricao) {}

    @Schema(name = "RoleUpdateRequest", description = "Dados para atualização de perfil de acesso.")
    public record RoleUpdateRequest(
            @Schema(description = "Nome do perfil.", example = "GESTOR_PATRIMONIO") @NotBlank String nome,
            @Schema(description = "Descrição do perfil.", example = "Gestão completa do patrimônio mobiliário") String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "RoleResponse", description = "Representação HATEOAS de um perfil de acesso.")
    public static class RoleResponse extends RepresentationModel<RoleResponse> {
        @Schema(description = "ID do perfil.", example = "1") public final Integer id;
        @Schema(description = "Nome do perfil.", example = "GESTOR_PATRIMONIO") public final String nome;
        @Schema(description = "Descrição do perfil.") public final String descricao;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        RoleResponse(Integer id, String nome, String descricao, int version) {
            this.id = id; this.nome = nome; this.descricao = descricao; this.version = version;
        }
    }
}
