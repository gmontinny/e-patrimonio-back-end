package br.com.gmontinny.ports.http;

import br.com.gmontinny.application.identity.AccountService;
import br.com.gmontinny.application.identity.IdentityStore;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1")
public class AccountController {

    private final AccountService accounts;

    AccountController(AccountService accounts) { this.accounts = accounts; }

    // =========================================================
    // Usuários
    // =========================================================

    @GetMapping("/accounts")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<AccountResponse>> listAccounts(@AuthenticationPrincipal String callerId) {
        var items = accounts.listAccounts().stream().map(this::toAccountResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AccountController.class).listAccounts(null)).withSelfRel()));
    }

    @PostMapping("/accounts")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> createAccount(@Valid @RequestBody CreateAccountRequest req,
                                       @AuthenticationPrincipal String callerId) {
        var id = accounts.createAccount(req.cpf(), req.nome(), req.email(), req.password(), req.roleId());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/accounts/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/accounts/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<AccountResponse> getAccount(@PathVariable String id,
                                               @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toAccountResponse(accounts.findAccount(id)));
    }

    @PutMapping("/accounts/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> updateAccount(@PathVariable String id,
                                       @Valid @RequestBody UpdateAccountRequest req,
                                       @AuthenticationPrincipal String callerId) {
        try {
            accounts.updateAccount(id, req.nome(), req.email(), req.imagem(), req.roleId(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/accounts/{id}/password")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> changePassword(@PathVariable String id,
                                        @Valid @RequestBody PasswordRequest req,
                                        @AuthenticationPrincipal String callerId) {
        try {
            accounts.changePassword(id, req.password(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/accounts/{id}/status")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> changeStatus(@PathVariable String id,
                                      @Valid @RequestBody StatusRequest req,
                                      @AuthenticationPrincipal String callerId) {
        try {
            accounts.changeStatus(id, req.active(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    // =========================================================
    // Roles
    // =========================================================

    @GetMapping("/roles")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<RoleResponse>> listRoles(@AuthenticationPrincipal String callerId) {
        var items = accounts.listRoles().stream().map(this::toRoleResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AccountController.class).listRoles(null)).withSelfRel()));
    }

    @PostMapping("/roles")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> createRole(@Valid @RequestBody RoleRequest req,
                                    @AuthenticationPrincipal String callerId) {
        var id = accounts.createRole(req.nome(), req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/roles/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/roles/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<RoleResponse> getRole(@PathVariable Integer id,
                                         @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toRoleResponse(accounts.findRole(id)));
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> updateRole(@PathVariable Integer id,
                                    @Valid @RequestBody RoleUpdateRequest req,
                                    @AuthenticationPrincipal String callerId) {
        try {
            accounts.updateRole(id, req.nome(), req.descricao(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/roles/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> deleteRole(@PathVariable Integer id,
                                    @RequestParam int version,
                                    @AuthenticationPrincipal String callerId) {
        try {
            accounts.deleteRole(id, version);
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    // =========================================================
    // Recursos
    // =========================================================

    @GetMapping("/recursos")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<RecursoResponse>> listRecursos(@AuthenticationPrincipal String callerId) {
        var items = accounts.listRecursos().stream().map(this::toRecursoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AccountController.class).listRecursos(null)).withSelfRel()));
    }

    @PostMapping("/recursos")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> createRecurso(@Valid @RequestBody RecursoRequest req,
                                       @AuthenticationPrincipal String callerId) {
        var id = accounts.createRecurso(req.nome(), req.descricao(), req.ordem(), req.icone(), req.url());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/recursos/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/recursos/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<RecursoResponse> getRecurso(@PathVariable Integer id,
                                               @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toRecursoResponse(accounts.findRecurso(id)));
    }

    @PutMapping("/recursos/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> updateRecurso(@PathVariable Integer id,
                                       @Valid @RequestBody RecursoUpdateRequest req,
                                       @AuthenticationPrincipal String callerId) {
        try {
            accounts.updateRecurso(id, req.nome(), req.descricao(), req.ordem(), req.icone(), req.url(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/recursos/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> deleteRecurso(@PathVariable Integer id,
                                       @RequestParam int version,
                                       @AuthenticationPrincipal String callerId) {
        try {
            accounts.deleteRecurso(id, version);
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    // =========================================================
    // Permissões
    // =========================================================

    @GetMapping("/accounts/{userId}/permissoes")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<PermissaoResponse>> listPermissoes(@PathVariable String userId,
                                                                       @AuthenticationPrincipal String callerId) {
        var items = accounts.listPermissoes(userId).stream().map(this::toPermissaoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AccountController.class).listPermissoes(userId, null)).withSelfRel()));
    }

    @GetMapping("/accounts/{userId}/permissoes/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<PermissaoResponse> getPermissao(@PathVariable String userId,
                                                    @PathVariable Integer recursoId,
                                                    @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toPermissaoResponse(accounts.findPermissao(userId, recursoId)));
    }

    @PutMapping("/accounts/{userId}/permissoes/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> setPermissao(@PathVariable String userId,
                                      @PathVariable Integer recursoId,
                                      @Valid @RequestBody PermissaoRequest req,
                                      @AuthenticationPrincipal String callerId) {
        try {
            accounts.setPermissao(userId, recursoId, req.inserir(), req.consultar(), req.alterar(), req.excluir(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/accounts/{userId}/permissoes/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> deletePermissao(@PathVariable String userId,
                                          @PathVariable Integer recursoId,
                                          @RequestParam int version,
                                          @AuthenticationPrincipal String callerId) {
        try {
            accounts.removePermissao(userId, recursoId, version);
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    // =========================================================
    // Helpers
    // =========================================================

    private AccountResponse toAccountResponse(IdentityStore.UserRecord u) {
        var r = new AccountResponse(u.id(), u.cpf(), u.nome(), u.email(), u.imagem(),
                u.dataCadastro(), u.active(), u.roleId(), u.roleNome(), u.version());
        r.add(linkTo(methodOn(AccountController.class).getAccount(u.id(), null)).withSelfRel());
        r.add(linkTo(methodOn(AccountController.class).changePassword(u.id(), null, null)).withRel("change-password"));
        r.add(linkTo(methodOn(AccountController.class).changeStatus(u.id(), null, null)).withRel("change-status"));
        r.add(linkTo(methodOn(AccountController.class).listPermissoes(u.id(), null)).withRel("permissoes"));
        return r;
    }

    private RoleResponse toRoleResponse(IdentityStore.RoleRecord r) {
        var resp = new RoleResponse(r.id(), r.nome(), r.descricao(), r.version());
        resp.add(linkTo(methodOn(AccountController.class).getRole(r.id(), null)).withSelfRel());
        return resp;
    }

    private RecursoResponse toRecursoResponse(IdentityStore.RecursoRecord r) {
        var resp = new RecursoResponse(r.id(), r.nome(), r.descricao(), r.ordem(), r.icone(), r.url(), r.version());
        resp.add(linkTo(methodOn(AccountController.class).getRecurso(r.id(), null)).withSelfRel());
        return resp;
    }

    private PermissaoResponse toPermissaoResponse(IdentityStore.PermissaoRecord p) {
        var resp = new PermissaoResponse(p.recursoId(), p.recursoNome(),
                p.inserir(), p.consultar(), p.alterar(), p.excluir(), p.version());
        resp.add(linkTo(methodOn(AccountController.class).getPermissao(p.userId(), p.recursoId(), null)).withSelfRel());
        return resp;
    }

    // =========================================================
    // DTOs
    // =========================================================

    record CreateAccountRequest(@NotBlank String cpf, @NotBlank @Size(min = 5) String nome,
                                @NotBlank @Email String email, @NotBlank @Size(min = 6) String password,
                                Integer roleId) {}
    record UpdateAccountRequest(@NotBlank @Size(min = 5) String nome, @NotBlank @Email String email,
                                String imagem, Integer roleId, @NotNull Integer version) {}
    record PasswordRequest(@NotBlank @Size(min = 6) String password, @NotNull Integer version) {}
    record StatusRequest(@NotNull Boolean active, @NotNull Integer version) {}
    record RoleRequest(@NotBlank String nome, String descricao) {}
    record RoleUpdateRequest(@NotBlank String nome, String descricao, @NotNull Integer version) {}
    record RecursoRequest(@NotBlank String nome, @NotBlank String descricao,
                          int ordem, String icone, String url) {}
    record RecursoUpdateRequest(@NotBlank String nome, @NotBlank String descricao,
                                int ordem, String icone, String url, @NotNull Integer version) {}
    record PermissaoRequest(boolean inserir, boolean consultar, boolean alterar,
                            boolean excluir, Integer version) {}

    static class AccountResponse extends RepresentationModel<AccountResponse> {
        public final String id, cpf, nome, email, imagem;
        public final java.time.LocalDate dataCadastro;
        public final boolean active;
        public final Integer roleId;
        public final String roleNome;
        public final int version;
        AccountResponse(String id, String cpf, String nome, String email, String imagem,
                        java.time.LocalDate dataCadastro, boolean active,
                        Integer roleId, String roleNome, int version) {
            this.id = id; this.cpf = cpf; this.nome = nome; this.email = email;
            this.imagem = imagem; this.dataCadastro = dataCadastro; this.active = active;
            this.roleId = roleId; this.roleNome = roleNome; this.version = version;
        }
    }

    static class RoleResponse extends RepresentationModel<RoleResponse> {
        public final Integer id;
        public final String nome, descricao;
        public final int version;
        RoleResponse(Integer id, String nome, String descricao, int version) {
            this.id = id; this.nome = nome; this.descricao = descricao; this.version = version;
        }
    }

    static class RecursoResponse extends RepresentationModel<RecursoResponse> {
        public final Integer id;
        public final String nome, descricao, icone, url;
        public final int ordem, version;
        RecursoResponse(Integer id, String nome, String descricao, int ordem,
                        String icone, String url, int version) {
            this.id = id; this.nome = nome; this.descricao = descricao;
            this.ordem = ordem; this.icone = icone; this.url = url; this.version = version;
        }
    }

    static class PermissaoResponse extends RepresentationModel<PermissaoResponse> {
        public final Integer recursoId;
        public final String recursoNome;
        public final boolean inserir, consultar, alterar, excluir;
        public final int version;
        PermissaoResponse(Integer recursoId, String recursoNome,
                          boolean inserir, boolean consultar, boolean alterar,
                          boolean excluir, int version) {
            this.recursoId = recursoId; this.recursoNome = recursoNome;
            this.inserir = inserir; this.consultar = consultar;
            this.alterar = alterar; this.excluir = excluir; this.version = version;
        }
    }

    static class AccessDeniedException extends RuntimeException {}
}
