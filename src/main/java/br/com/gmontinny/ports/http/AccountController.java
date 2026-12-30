package br.com.gmontinny.ports.http;

import br.com.gmontinny.application.identity.AccountService;
import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.identity.LgpdCpfMasker;
import br.com.gmontinny.application.storage.ArquivoStoragePort;
import br.com.gmontinny.application.storage.MidiaService;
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
import jakarta.validation.constraints.*;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Contas de Usuário", description = "Gestão de contas de acesso (cadastro, dados cadastrais, senha e ativação/inativação).")
@Tag(name = "Perfis (Roles)", description = "Perfis de acesso atribuídos aos usuários (ex.: Administrador, Gestor Patrimonial).")
@Tag(name = "Recursos Protegidos", description = "Cadastro de recursos/módulos controlados pelo sistema de permissões.")
@Tag(name = "Permissões", description = "Permissões granulares por usuário e recurso (inserir, consultar, alterar, excluir).")
public class AccountController {

    private final AccountService accounts;
    private final MidiaService midiaService;

    public AccountController(AccountService accounts, MidiaService midiaService) {
        this.accounts = accounts;
        this.midiaService = midiaService;
    }

    // =========================================================
    // Usuários
    // =========================================================

    @GetMapping("/accounts")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Contas de Usuário", summary = "Listar contas de usuário (paginado + LGPD)",
            description = "Retorna `PagedModel` HATEOAS com filtros por `busca` e `active`, ordenação e mascaramento LGPD de CPF (`***.456.789-**`) para operadores sem permissão administrativa `accounts:alterar`. Requer permissão `accounts:consultar`.")
    @ApiResponse(responseCode = "200", description = "Página de contas retornada com sucesso.")
    public ResponseEntity<PagedModel<AccountResponse>> listAccounts(
            @Parameter(description = "Busca textual (nome, e-mail ou CPF).") @RequestParam(required = false) String busca,
            @Parameter(description = "Filtrar por status ativo (`true`/`false`).") @RequestParam(required = false) Boolean active,
            @Parameter(description = "Página (0-indexed).", example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Tamanho da página (padrão 20, máx 200).", example = "20") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Ordenação `campo,asc|desc` (ex.: `nome,asc`).", example = "nome,asc") @RequestParam(required = false) String sort,
            @AuthenticationPrincipal String callerId) {
        boolean maskCpf = callerId != null
                && !accounts.allowedByNome(callerId, "accounts", AccountService.Operation.UPDATE);
        String buscaNorm = (busca != null && !busca.isBlank()) ? busca.trim().toLowerCase(java.util.Locale.ROOT) : null;
        var filtered = accounts.listAccounts().stream()
                .filter(u -> active == null || u.active() == active)
                .filter(u -> {
                    if (buscaNorm == null) return true;
                    return (u.nome() != null && u.nome().toLowerCase(java.util.Locale.ROOT).contains(buscaNorm))
                            || (u.email() != null && u.email().toLowerCase(java.util.Locale.ROOT).contains(buscaNorm))
                            || (u.cpf() != null && u.cpf().contains(buscaNorm));
                })
                .toList();
        var sorted = HateoasPageBuilder.sort(filtered, sort, java.util.Map.of(
                "nome", IdentityStore.UserRecord::nome,
                "email", IdentityStore.UserRecord::email,
                "dataCadastro", IdentityStore.UserRecord::dataCadastro
        ));
        var items = sorted.stream().map(u -> toAccountResponse(u, maskCpf)).toList();
        var q = new java.util.LinkedHashMap<String, Object>();
        q.put("busca", busca);
        q.put("active", active);
        return ResponseEntity.ok(HateoasPageBuilder.toPagedModel(items, page, size, sort, q));
    }

    @PostMapping("/accounts")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(tags = "Contas de Usuário", summary = "Criar conta de usuário",
            description = "Cadastra um novo usuário com senha criptografada via BCrypt. Operação auditada no MongoDB com senha mascarada. Requer permissão `accounts:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Conta criada com sucesso.",
                    headers = @Header(name = "Location", description = "URI da conta criada.", schema = @Schema(type = "string", example = "/api/v1/accounts/550e8400-e29b-41d4-a716-446655440000"))),
            @ApiResponse(responseCode = "409", description = "CPF já cadastrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (ex.: CPF em branco, e-mail inválido, senha com menos de 6 caracteres).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> createAccount(@Valid @RequestBody CreateAccountRequest req,
                                       @AuthenticationPrincipal String callerId) {
        var id = accounts.createAccount(req.cpf(), req.nome(), req.email(), req.password(), req.roleId());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/accounts/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/accounts/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Contas de Usuário", summary = "Buscar conta por ID",
            description = "Retorna os detalhes de uma conta pelo UUID. Requer permissão `accounts:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Conta encontrada."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<AccountResponse> getAccount(
            @Parameter(description = "UUID da conta de usuário.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String id,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toAccountResponse(accounts.findAccount(id)));
    }

    @PutMapping("/accounts/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Contas de Usuário", summary = "Atualizar dados da conta",
            description = "Atualiza nome, e-mail, imagem e perfil (`roleId`) do usuário. Exige `version` para controle de concorrência otimista. Requer permissão `accounts:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Conta atualizada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão (registro alterado simultaneamente)."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> updateAccount(
            @Parameter(description = "UUID da conta.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String id,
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
    @Operation(tags = "Contas de Usuário", summary = "Alterar senha da conta",
            description = "Substitui a senha do usuário (BCrypt) e incrementa a versão da conta, invalidando tokens antigos. Requer permissão `accounts:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Senha alterada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Senha inválida (mínimo 6 caracteres).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> changePassword(
            @Parameter(description = "UUID da conta.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String id,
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
    @Operation(tags = "Contas de Usuário", summary = "Ativar ou inativar conta",
            description = "Habilita ou bloqueia o acesso de uma conta. Contas inativas têm o login e os tokens existentes bloqueados. Requer permissão `accounts:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Status alterado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> changeStatus(
            @Parameter(description = "UUID da conta.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String id,
            @Valid @RequestBody StatusRequest req,
            @AuthenticationPrincipal String callerId) {
        try {
            accounts.changeStatus(id, req.active(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @PutMapping(value = "/accounts/{id}/imagem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Contas de Usuário", summary = "Enviar ou substituir avatar do usuário",
            description = "Armazena o avatar no Silo (S3) validando magic bytes (JPEG, PNG ou WEBP, máximo 2 MB), remove o avatar anterior e atualiza `auth_user.imagem`. Requer permissão `accounts:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Avatar atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Imagem inválida (magic bytes/formato/tamanho > 2 MB).", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<AccountResponse> uploadAvatar(
            @Parameter(description = "UUID da conta.", example = "550e8400-e29b-41d4-a716-446655440000") @PathVariable String id,
            @Parameter(description = "Arquivo de imagem (JPEG, PNG ou WEBP, até 2 MB).") @RequestPart("file") MultipartFile file) throws IOException {
        var result = midiaService.atualizarAvatarUsuario(id, file.getBytes(), file.getOriginalFilename());
        return ResponseEntity.ok(toAccountResponse(result.user()));
    }

    @GetMapping(value = "/accounts/{id}/imagem", produces = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp"})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Contas de Usuário", summary = "Visualizar avatar do usuário",
            description = "Faz streaming autenticado do avatar armazenado no Silo com cabeçalhos `ETag` e `Cache-Control: private, max-age=3600`. Requer permissão `accounts:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Avatar retornado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta ou avatar não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> getAvatar(
            @Parameter(description = "UUID da conta.", example = "550e8400-e29b-41d4-a716-446655440000") @PathVariable String id) {
        ArquivoStoragePort.StoredObject obj = midiaService.obterAvatarUsuario(id);
        var builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(obj.contentType()))
                .cacheControl(CacheControl.maxAge(3600, TimeUnit.SECONDS).cachePrivate());
        if (obj.eTag() != null && !obj.eTag().isBlank()) {
            builder.eTag(obj.eTag());
        }
        return builder.body(obj.content());
    }

    // =========================================================
    // Roles
    // =========================================================

    @GetMapping("/roles")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Perfis (Roles)", summary = "Listar perfis de acesso",
            description = "Lista todos os perfis cadastrados (com cache Redis de 1 hora). Requer permissão `roles:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de perfis retornada com sucesso.")
    ResponseEntity<CollectionModel<RoleResponse>> listRoles(@AuthenticationPrincipal String callerId) {
        var items = accounts.listRoles().stream().map(this::toRoleResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AccountController.class).listRoles(null)).withSelfRel()));
    }

    @PostMapping("/roles")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(tags = "Perfis (Roles)", summary = "Criar perfil de acesso",
            description = "Cadastra um novo perfil (role) e invalida o cache de roles. Requer permissão `roles:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Perfil criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do perfil criado.", schema = @Schema(type = "string", example = "/api/v1/roles/1"))),
            @ApiResponse(responseCode = "422", description = "Nome em branco ou inválido.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> createRole(@Valid @RequestBody RoleRequest req,
                                    @AuthenticationPrincipal String callerId) {
        var id = accounts.createRole(req.nome(), req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/roles/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/roles/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Perfis (Roles)", summary = "Buscar perfil por ID",
            description = "Retorna os detalhes de um perfil pelo ID. Requer permissão `roles:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil encontrado."),
            @ApiResponse(responseCode = "404", description = "Perfil não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<RoleResponse> getRole(
            @Parameter(description = "ID do perfil.", example = "1")
            @PathVariable Integer id,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toRoleResponse(accounts.findRole(id)));
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'roles', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Perfis (Roles)", summary = "Atualizar perfil",
            description = "Altera nome e descrição de um perfil existente. Exige `version`. Requer permissão `roles:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Perfil atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Perfil não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> updateRole(
            @Parameter(description = "ID do perfil.", example = "1")
            @PathVariable Integer id,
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
    @Operation(tags = "Perfis (Roles)", summary = "Remover perfil",
            description = "Exclui um perfil de acesso pelo ID e versão atual. Requer permissão `roles:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Perfil removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Perfil não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.")
    })
    ResponseEntity<Void> deleteRole(
            @Parameter(description = "ID do perfil.", example = "1")
            @PathVariable Integer id,
            @Parameter(description = "Versão atual do registro (concorrência otimista).", example = "0")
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
    @Operation(tags = "Recursos Protegidos", summary = "Listar recursos protegidos",
            description = "Lista todos os recursos/módulos cadastrados para controle de permissões (cache Redis de 1 hora). Requer permissão `recursos:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de recursos retornada com sucesso.")
    ResponseEntity<CollectionModel<RecursoResponse>> listRecursos(@AuthenticationPrincipal String callerId) {
        var items = accounts.listRecursos().stream().map(this::toRecursoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AccountController.class).listRecursos(null)).withSelfRel()));
    }

    @PostMapping("/recursos")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(tags = "Recursos Protegidos", summary = "Criar recurso protegido",
            description = "Cadastra um novo recurso controlável por permissão (ex.: `catalogo`, `patrimonio`, `integracao_tce`). Requer permissão `recursos:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Recurso criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do recurso criado.", schema = @Schema(type = "string", example = "/api/v1/recursos/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> createRecurso(@Valid @RequestBody RecursoRequest req,
                                       @AuthenticationPrincipal String callerId) {
        var id = accounts.createRecurso(req.nome(), req.descricao(), req.ordem(), req.icone(), req.url());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/recursos/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/recursos/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Recursos Protegidos", summary = "Buscar recurso por ID",
            description = "Retorna os dados de um recurso protegido pelo ID. Requer permissão `recursos:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurso encontrado."),
            @ApiResponse(responseCode = "404", description = "Recurso não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<RecursoResponse> getRecurso(
            @Parameter(description = "ID do recurso.", example = "1")
            @PathVariable Integer id,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toRecursoResponse(accounts.findRecurso(id)));
    }

    @PutMapping("/recursos/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Recursos Protegidos", summary = "Atualizar recurso protegido",
            description = "Altera os metadados de um recurso protegido. Exige `version`. Requer permissão `recursos:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recurso atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Recurso não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> updateRecurso(
            @Parameter(description = "ID do recurso.", example = "1")
            @PathVariable Integer id,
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
    @Operation(tags = "Recursos Protegidos", summary = "Remover recurso protegido",
            description = "Remove um recurso protegido pelo ID e versão atual. Requer permissão `recursos:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recurso removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Recurso não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.")
    })
    ResponseEntity<Void> deleteRecurso(
            @Parameter(description = "ID do recurso.", example = "1")
            @PathVariable Integer id,
            @Parameter(description = "Versão atual do registro.", example = "0")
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
    @Operation(tags = "Permissões", summary = "Listar permissões de um usuário",
            description = "Lista todas as permissões concedidas a um usuário por recurso (cache Redis de 5 min). Requer permissão `permissoes:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de permissões retornada com sucesso.")
    ResponseEntity<CollectionModel<PermissaoResponse>> listPermissoes(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String userId,
            @AuthenticationPrincipal String callerId) {
        var items = accounts.listPermissoes(userId).stream().map(this::toPermissaoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AccountController.class).listPermissoes(userId, null)).withSelfRel()));
    }

    @GetMapping("/accounts/{userId}/permissoes/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Permissões", summary = "Consultar permissão específica",
            description = "Retorna as flags de permissão (`inserir`, `consultar`, `alterar`, `excluir`) de um usuário em um recurso. Requer permissão `permissoes:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Permissão encontrada."),
            @ApiResponse(responseCode = "404", description = "Permissão não encontrada.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<PermissaoResponse> getPermissao(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String userId,
            @Parameter(description = "ID do recurso protegido.", example = "1")
            @PathVariable Integer recursoId,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toPermissaoResponse(accounts.findPermissao(userId, recursoId)));
    }

    @PutMapping("/accounts/{userId}/permissoes/{recursoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'permissoes', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Permissões", summary = "Definir ou atualizar permissão",
            description = "Cria ou atualiza (upsert) as flags de acesso de um usuário em um recurso e invalida o cache de permissões do usuário. Requer permissão `permissoes:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Permissão salva com sucesso."),
            @ApiResponse(responseCode = "409", description = "Conflito de versão ao atualizar permissão existente."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> setPermissao(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String userId,
            @Parameter(description = "ID do recurso protegido.", example = "1")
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
    @Operation(tags = "Permissões", summary = "Revogar permissão",
            description = "Remove o registro de permissão de um usuário para um recurso (retornando ao comportamento padrão deny). Requer permissão `permissoes:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Permissão removida com sucesso."),
            @ApiResponse(responseCode = "404", description = "Permissão não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.")
    })
    ResponseEntity<Void> deletePermissao(
            @Parameter(description = "UUID do usuário.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String userId,
            @Parameter(description = "ID do recurso protegido.", example = "1")
            @PathVariable Integer recursoId,
            @Parameter(description = "Versão atual da permissão.", example = "0")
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
        return toAccountResponse(u, false);
    }

    private AccountResponse toAccountResponse(IdentityStore.UserRecord u, boolean maskCpf) {
        String cpfOut = maskCpf ? LgpdCpfMasker.mask(u.cpf()) : u.cpf();
        var r = new AccountResponse(u.id(), cpfOut, u.nome(), u.email(), u.imagem(),
                u.dataCadastro(), u.active(), u.roleId(), u.roleNome(), u.version());
        r.add(linkTo(methodOn(AccountController.class).getAccount(u.id(), null)).withSelfRel());
        r.add(linkTo(methodOn(AccountController.class).changePassword(u.id(), null, null)).withRel("change-password"));
        r.add(linkTo(methodOn(AccountController.class).changeStatus(u.id(), null, null)).withRel("change-status"));
        r.add(linkTo(methodOn(AccountController.class).listPermissoes(u.id(), null)).withRel("permissoes"));
        if (u.imagem() != null && !u.imagem().isBlank()) {
            r.add(linkTo(methodOn(AccountController.class).getAvatar(u.id())).withRel("imagem"));
        }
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

    @Schema(name = "CreateAccountRequest", description = "Dados para cadastro de nova conta de usuário.")
    record CreateAccountRequest(
            @Schema(description = "CPF único do usuário.", example = "12345678901") @NotBlank String cpf,
            @Schema(description = "Nome completo (mínimo 5 caracteres).", example = "Maria da Silva") @NotBlank @Size(min = 5) String nome,
            @Schema(description = "Endereço de e-mail válido.", example = "maria.silva@municipio.gov.br") @NotBlank @Email String email,
            @Schema(description = "Senha inicial (mínimo 6 caracteres).", example = "SenhaForte@123", format = "password") @NotBlank @Size(min = 6) String password,
            @Schema(description = "ID do perfil (role) opcional.", example = "1") Integer roleId) {}

    @Schema(name = "UpdateAccountRequest", description = "Dados para atualização cadastral de uma conta.")
    record UpdateAccountRequest(
            @Schema(description = "Nome completo (mínimo 5 caracteres).", example = "Maria da Silva Souza") @NotBlank @Size(min = 5) String nome,
            @Schema(description = "E-mail corporativo.", example = "maria.souza@municipio.gov.br") @NotBlank @Email String email,
            @Schema(description = "URL ou caminho da foto do usuário.", example = "/uploads/avatar-maria.png") String imagem,
            @Schema(description = "ID do perfil (role) atribuído.", example = "1") Integer roleId,
            @Schema(description = "Versão atual do registro (concorrência otimista).", example = "0") @NotNull Integer version) {}

    @Schema(name = "PasswordRequest", description = "Payload para troca de senha.")
    record PasswordRequest(
            @Schema(description = "Nova senha (mínimo 6 caracteres).", example = "NovaSenha@456", format = "password") @NotBlank @Size(min = 6) String password,
            @Schema(description = "Versão atual da conta.", example = "1") @NotNull Integer version) {}

    @Schema(name = "StatusRequest", description = "Payload para ativação ou inativação de conta.")
    record StatusRequest(
            @Schema(description = "Indica se a conta ficará ativa (`true`) ou bloqueada (`false`).", example = "true") @NotNull Boolean active,
            @Schema(description = "Versão atual da conta.", example = "1") @NotNull Integer version) {}

    @Schema(name = "RoleRequest", description = "Dados para criação de perfil de acesso.")
    record RoleRequest(
            @Schema(description = "Nome único do perfil.", example = "GESTOR_PATRIMONIO") @NotBlank String nome,
            @Schema(description = "Descrição das responsabilidades do perfil.", example = "Responsável pela gestão de bens e inventário") String descricao) {}

    @Schema(name = "RoleUpdateRequest", description = "Dados para atualização de perfil de acesso.")
    record RoleUpdateRequest(
            @Schema(description = "Nome do perfil.", example = "GESTOR_PATRIMONIO") @NotBlank String nome,
            @Schema(description = "Descrição do perfil.", example = "Gestão completa do patrimônio mobiliário") String descricao,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "RecursoRequest", description = "Dados para cadastro de recurso protegido.")
    record RecursoRequest(
            @Schema(description = "Identificador técnico usado no `@PreAuthorize`.", example = "patrimonio") @NotBlank String nome,
            @Schema(description = "Descrição amigável para exibição no menu.", example = "Gestão de Patrimônio") @NotBlank String descricao,
            @Schema(description = "Ordem de exibição no menu do Front-End.", example = "1") int ordem,
            @Schema(description = "Nome do ícone para o menu.", example = "inventory_2") String icone,
            @Schema(description = "Rota do Front-End associada ao recurso.", example = "/patrimonio") String url) {}

    @Schema(name = "RecursoUpdateRequest", description = "Dados para atualização de recurso protegido.")
    record RecursoUpdateRequest(
            @Schema(description = "Identificador técnico do recurso.", example = "patrimonio") @NotBlank String nome,
            @Schema(description = "Descrição amigável.", example = "Gestão de Bens Patrimoniais") @NotBlank String descricao,
            @Schema(description = "Ordem no menu.", example = "1") int ordem,
            @Schema(description = "Ícone no menu.", example = "inventory_2") String icone,
            @Schema(description = "Rota do Front-End.", example = "/patrimonio") String url,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "PermissaoRequest", description = "Flags granulares de acesso de um usuário a um recurso.")
    record PermissaoRequest(
            @Schema(description = "Permite operações de criação (POST).", example = "true") boolean inserir,
            @Schema(description = "Permite operações de leitura (GET).", example = "true") boolean consultar,
            @Schema(description = "Permite operações de atualização (PUT/PATCH).", example = "true") boolean alterar,
            @Schema(description = "Permite operações de exclusão (DELETE).", example = "false") boolean excluir,
            @Schema(description = "Versão atual (informe ao atualizar uma permissão existente; omita ao criar).", example = "0") Integer version) {}

    @Schema(name = "AccountResponse", description = "Representação HATEOAS de uma conta de usuário.")
    static class AccountResponse extends RepresentationModel<AccountResponse> {
        @Schema(description = "UUID da conta.", example = "550e8400-e29b-41d4-a716-446655440000") public final String id;
        @Schema(description = "CPF do usuário.", example = "12345678901") public final String cpf;
        @Schema(description = "Nome completo.", example = "Maria da Silva") public final String nome;
        @Schema(description = "E-mail.", example = "maria.silva@municipio.gov.br") public final String email;
        @Schema(description = "Avatar/imagem do usuário.") public final String imagem;
        @Schema(description = "Data de cadastro.", example = "2026-01-15") public final java.time.LocalDate dataCadastro;
        @Schema(description = "Indica se a conta está ativa.", example = "true") public final boolean active;
        @Schema(description = "ID do perfil atribuído.", example = "1") public final Integer roleId;
        @Schema(description = "Nome do perfil atribuído.", example = "GESTOR_PATRIMONIO") public final String roleNome;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        AccountResponse(String id, String cpf, String nome, String email, String imagem,
                        java.time.LocalDate dataCadastro, boolean active,
                        Integer roleId, String roleNome, int version) {
            this.id = id; this.cpf = cpf; this.nome = nome; this.email = email;
            this.imagem = imagem; this.dataCadastro = dataCadastro; this.active = active;
            this.roleId = roleId; this.roleNome = roleNome; this.version = version;
        }
    }

    @Schema(name = "RoleResponse", description = "Representação HATEOAS de um perfil de acesso.")
    static class RoleResponse extends RepresentationModel<RoleResponse> {
        @Schema(description = "ID do perfil.", example = "1") public final Integer id;
        @Schema(description = "Nome do perfil.", example = "GESTOR_PATRIMONIO") public final String nome;
        @Schema(description = "Descrição do perfil.") public final String descricao;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        RoleResponse(Integer id, String nome, String descricao, int version) {
            this.id = id; this.nome = nome; this.descricao = descricao; this.version = version;
        }
    }

    @Schema(name = "RecursoResponse", description = "Representação HATEOAS de um recurso protegido.")
    static class RecursoResponse extends RepresentationModel<RecursoResponse> {
        @Schema(description = "ID do recurso.", example = "1") public final Integer id;
        @Schema(description = "Nome técnico do recurso.", example = "patrimonio") public final String nome;
        @Schema(description = "Descrição amigável.", example = "Gestão de Patrimônio") public final String descricao;
        @Schema(description = "Ícone de exibição.", example = "inventory_2") public final String icone;
        @Schema(description = "URL no Front-End.", example = "/patrimonio") public final String url;
        @Schema(description = "Ordem de exibição.", example = "1") public final int ordem;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        RecursoResponse(Integer id, String nome, String descricao, int ordem,
                        String icone, String url, int version) {
            this.id = id; this.nome = nome; this.descricao = descricao;
            this.ordem = ordem; this.icone = icone; this.url = url; this.version = version;
        }
    }

    @Schema(name = "PermissaoResponse", description = "Representação HATEOAS da permissão de um usuário em um recurso.")
    static class PermissaoResponse extends RepresentationModel<PermissaoResponse> {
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

    static class AccessDeniedException extends RuntimeException {}
}

