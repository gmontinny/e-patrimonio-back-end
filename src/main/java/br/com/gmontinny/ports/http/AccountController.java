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
@RequestMapping("/api/v1/accounts")
@Tag(name = "Contas de Usuário", description = "Gestão de contas de acesso (cadastro, dados cadastrais, senha e ativação/inativação).")
public class AccountController {

    private final AccountService accounts;
    private final MidiaService midiaService;

    public AccountController(AccountService accounts, MidiaService midiaService) {
        this.accounts = accounts;
        this.midiaService = midiaService;
    }

    @GetMapping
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

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(tags = "Contas de Usuário", summary = "Criar conta de usuário",
            description = "Cadastra um novo usuário com senha criptografada via BCrypt. Operação auditada no MongoDB com senha mascarada. Requer permissão `accounts:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Conta criada com sucesso.",
                    headers = @Header(name = "Location", description = "URI da conta criada.", schema = @Schema(type = "string", example = "/api/v1/accounts/550e8400-e29b-41d4-a716-446655440000"))),
            @ApiResponse(responseCode = "409", description = "CPF já cadastrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (ex.: CPF em branco, e-mail inválido, senha com menos de 6 caracteres).", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> createAccount(@Valid @RequestBody CreateAccountRequest req,
                                              @AuthenticationPrincipal String callerId) {
        var id = accounts.createAccount(req.cpf(), req.nome(), req.email(), req.password(), req.roleId());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/accounts/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Contas de Usuário", summary = "Buscar conta por ID",
            description = "Retorna os detalhes de uma conta pelo UUID. Requer permissão `accounts:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Conta encontrada."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<AccountResponse> getAccount(
            @Parameter(description = "UUID da conta de usuário.", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String id,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toAccountResponse(accounts.findAccount(id)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Contas de Usuário", summary = "Atualizar dados da conta",
            description = "Atualiza nome, e-mail, imagem e perfil (`roleId`) do usuário. Exige `version` para controle de concorrência otimista. Requer permissão `accounts:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Conta atualizada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão (registro alterado simultaneamente)."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> updateAccount(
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

    @PutMapping("/{id}/password")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Contas de Usuário", summary = "Alterar senha da conta",
            description = "Substitui a senha do usuário (BCrypt) e incrementa a versão da conta, invalidando tokens antigos. Requer permissão `accounts:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Senha alterada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Senha inválida (mínimo 6 caracteres).", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> changePassword(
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

    @PutMapping("/{id}/status")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'accounts', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Contas de Usuário", summary = "Ativar ou inativar conta",
            description = "Habilita ou bloqueia o acesso de uma conta. Contas inativas têm o login e os tokens existentes bloqueados. Requer permissão `accounts:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Status alterado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Conta não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> changeStatus(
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

    @PutMapping(value = "/{id}/imagem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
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

    @GetMapping(value = "/{id}/imagem", produces = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp"})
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
        r.add(linkTo(methodOn(PermissaoController.class).listPermissoes(u.id(), null)).withRel("permissoes"));
        if (u.imagem() != null && !u.imagem().isBlank()) {
            r.add(linkTo(methodOn(AccountController.class).getAvatar(u.id())).withRel("imagem"));
        }
        return r;
    }

    @Schema(name = "CreateAccountRequest", description = "Dados para cadastro de nova conta de usuário.")
    public record CreateAccountRequest(
            @Schema(description = "CPF único do usuário.", example = "12345678901") @NotBlank String cpf,
            @Schema(description = "Nome completo (mínimo 5 caracteres).", example = "Maria da Silva") @NotBlank @Size(min = 5) String nome,
            @Schema(description = "Endereço de e-mail válido.", example = "maria.silva@municipio.gov.br") @NotBlank @Email String email,
            @Schema(description = "Senha inicial (mínimo 6 caracteres).", example = "SenhaForte@123", format = "password") @NotBlank @Size(min = 6) String password,
            @Schema(description = "ID do perfil (role) opcional.", example = "1") Integer roleId) {}

    @Schema(name = "UpdateAccountRequest", description = "Dados para atualização cadastral de uma conta.")
    public record UpdateAccountRequest(
            @Schema(description = "Nome completo (mínimo 5 caracteres).", example = "Maria da Silva Souza") @NotBlank @Size(min = 5) String nome,
            @Schema(description = "E-mail corporativo.", example = "maria.souza@municipio.gov.br") @NotBlank @Email String email,
            @Schema(description = "URL ou caminho da foto do usuário.", example = "/uploads/avatar-maria.png") String imagem,
            @Schema(description = "ID do perfil (role) atribuído.", example = "1") Integer roleId,
            @Schema(description = "Versão atual do registro (concorrência otimista).", example = "0") @NotNull Integer version) {}

    @Schema(name = "PasswordRequest", description = "Payload para troca de senha.")
    public record PasswordRequest(
            @Schema(description = "Nova senha (mínimo 6 caracteres).", example = "NovaSenha@456", format = "password") @NotBlank @Size(min = 6) String password,
            @Schema(description = "Versão atual da conta.", example = "1") @NotNull Integer version) {}

    @Schema(name = "StatusRequest", description = "Payload para ativação ou inativação de conta.")
    public record StatusRequest(
            @Schema(description = "Indica se a conta ficará ativa (`true`) ou bloqueada (`false`).", example = "true") @NotNull Boolean active,
            @Schema(description = "Versão atual da conta.", example = "1") @NotNull Integer version) {}

    @Schema(name = "AccountResponse", description = "Representação HATEOAS de uma conta de usuário.")
    public static class AccountResponse extends RepresentationModel<AccountResponse> {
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

    static class AccessDeniedException extends RuntimeException {}
}
