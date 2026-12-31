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
@RequestMapping("/api/v1/recursos")
@Tag(name = "Recursos Protegidos", description = "Cadastro de recursos/módulos controlados pelo sistema de permissões.")
public class RecursoController {

    private final AccountService accounts;

    public RecursoController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Recursos Protegidos", summary = "Listar recursos protegidos",
            description = "Lista todos os recursos/módulos cadastrados para controle de permissões (cache Redis de 1 hora). Requer permissão `recursos:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de recursos retornada com sucesso.")
    public ResponseEntity<CollectionModel<RecursoResponse>> listRecursos(@AuthenticationPrincipal String callerId) {
        var items = accounts.listRecursos().stream().map(this::toRecursoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(RecursoController.class).listRecursos(null)).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(tags = "Recursos Protegidos", summary = "Criar recurso protegido",
            description = "Cadastra um novo recurso controlável por permissão (ex.: `catalogo`, `patrimonio`, `integracao_tce`). Requer permissão `recursos:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Recurso criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do recurso criado.", schema = @Schema(type = "string", example = "/api/v1/recursos/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> createRecurso(@Valid @RequestBody RecursoRequest req,
                                              @AuthenticationPrincipal String callerId) {
        var id = accounts.createRecurso(req.nome(), req.descricao(), req.ordem(), req.icone(), req.url());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/recursos/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(tags = "Recursos Protegidos", summary = "Buscar recurso por ID",
            description = "Retorna os dados de um recurso protegido pelo ID. Requer permissão `recursos:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurso encontrado."),
            @ApiResponse(responseCode = "404", description = "Recurso não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<RecursoResponse> getRecurso(
            @Parameter(description = "ID do recurso.", example = "1") @PathVariable Integer id,
            @AuthenticationPrincipal String callerId) {
        return ResponseEntity.ok(toRecursoResponse(accounts.findRecurso(id)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(tags = "Recursos Protegidos", summary = "Atualizar recurso protegido",
            description = "Altera os metadados de um recurso protegido. Exige `version`. Requer permissão `recursos:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recurso atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Recurso não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão."),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> updateRecurso(
            @Parameter(description = "ID do recurso.", example = "1") @PathVariable Integer id,
            @Valid @RequestBody RecursoUpdateRequest req,
            @AuthenticationPrincipal String callerId) {
        try {
            accounts.updateRecurso(id, req.nome(), req.descricao(), req.ordem(), req.icone(), req.url(), req.version());
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal, 'recursos', T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(tags = "Recursos Protegidos", summary = "Remover recurso protegido",
            description = "Remove um recurso protegido pelo ID e versão atual. Requer permissão `recursos:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recurso removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Recurso não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.")
    })
    public ResponseEntity<Void> deleteRecurso(
            @Parameter(description = "ID do recurso.", example = "1") @PathVariable Integer id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version,
            @AuthenticationPrincipal String callerId) {
        try {
            accounts.deleteRecurso(id, version);
        } catch (OptimisticLockException e) {
            return ResponseEntity.status(409).build();
        }
        return ResponseEntity.noContent().build();
    }

    private RecursoResponse toRecursoResponse(IdentityStore.RecursoRecord r) {
        var resp = new RecursoResponse(r.id(), r.nome(), r.descricao(), r.ordem(), r.icone(), r.url(), r.version());
        resp.add(linkTo(methodOn(RecursoController.class).getRecurso(r.id(), null)).withSelfRel());
        return resp;
    }

    @Schema(name = "RecursoRequest", description = "Dados para cadastro de recurso protegido.")
    public record RecursoRequest(
            @Schema(description = "Identificador técnico usado no `@PreAuthorize`.", example = "patrimonio") @NotBlank String nome,
            @Schema(description = "Descrição amigável para exibição no menu.", example = "Gestão de Patrimônio") @NotBlank String descricao,
            @Schema(description = "Ordem de exibição no menu do Front-End.", example = "1") int ordem,
            @Schema(description = "Nome do ícone para o menu.", example = "inventory_2") String icone,
            @Schema(description = "Rota do Front-End associada ao recurso.", example = "/patrimonio") String url) {}

    @Schema(name = "RecursoUpdateRequest", description = "Dados para atualização de recurso protegido.")
    public record RecursoUpdateRequest(
            @Schema(description = "Identificador técnico do recurso.", example = "patrimonio") @NotBlank String nome,
            @Schema(description = "Descrição amigável.", example = "Gestão de Bens Patrimoniais") @NotBlank String descricao,
            @Schema(description = "Ordem no menu.", example = "1") int ordem,
            @Schema(description = "Ícone no menu.", example = "inventory_2") String icone,
            @Schema(description = "Rota do Front-End.", example = "/patrimonio") String url,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "RecursoResponse", description = "Representação HATEOAS de um recurso protegido.")
    public static class RecursoResponse extends RepresentationModel<RecursoResponse> {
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
}
