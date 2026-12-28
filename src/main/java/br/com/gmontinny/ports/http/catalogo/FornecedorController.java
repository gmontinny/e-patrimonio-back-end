package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Fornecedor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/catalogo/fornecedores")
@Tag(name = "Catálogo — Fornecedores", description = "Empresas fornecedoras de bens patrimoniais adquiridas via licitação, dispensa ou contrato.")
public class FornecedorController {

    private final CatalogoService service;

    public FornecedorController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar fornecedores", description = "Lista todos os fornecedores cadastrados (cache Redis 1h). Requer permissão `catalogo:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de fornecedores retornada com sucesso.")
    ResponseEntity<CollectionModel<FornecedorResponse>> listar() {
        var items = service.listarFornecedores().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(FornecedorController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar fornecedor", description = "Cadastra um novo fornecedor com CNPJ de 14 dígitos numéricos. Requer permissão `catalogo:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Fornecedor criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do fornecedor criado.", schema = @Schema(type = "string", example = "/api/v1/catalogo/fornecedores/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (ex.: CNPJ fora do padrão de 14 dígitos ou e-mail inválido).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> criar(@Valid @RequestBody FornecedorRequest req) {
        var id = service.criarFornecedor(req.razaoSocial(), req.nomeFantasia(), req.cnpj(),
                req.email(), req.telefone(), req.celular(), req.contato(), req.endereco(), req.bairro());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar fornecedor", description = "Atualiza os dados cadastrais de um fornecedor (o CNPJ não é alterado). Exige `version`. Requer permissão `catalogo:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Fornecedor atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Fornecedor não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "ID do fornecedor.", example = "1") @PathVariable Long id,
            @Valid @RequestBody FornecedorUpdateRequest req) {
        service.alterarFornecedor(id, req.razaoSocial(), req.nomeFantasia(), req.email(),
                req.telefone(), req.celular(), req.contato(), req.endereco(), req.bairro(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover fornecedor", description = "Remove um fornecedor pelo ID e versão atual. Requer permissão `catalogo:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Fornecedor removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Fornecedor não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "ID do fornecedor.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerFornecedor(id, version);
        return ResponseEntity.noContent().build();
    }

    private FornecedorResponse toResponse(Fornecedor f) {
        var r = new FornecedorResponse(f.getId(), f.getRazaoSocial(), f.getNomeFantasia(),
                f.getCnpj(), f.getEmail(), f.getTelefone(), f.getCelular(),
                f.getContato(), f.getEndereco(), f.getBairro(), f.getVersion());
        r.add(linkTo(methodOn(FornecedorController.class).listar()).withRel("fornecedores"));
        return r;
    }

    @Schema(name = "FornecedorRequest", description = "Dados para cadastro de fornecedor.")
    record FornecedorRequest(
            @Schema(description = "Razão social da empresa.", example = "Tech Sul Equipamentos Ltda") @NotBlank String razaoSocial,
            @Schema(description = "Nome fantasia.", example = "Tech Sul TI") @NotBlank String nomeFantasia,
            @Schema(description = "CNPJ sem pontuação (exatamente 14 dígitos numéricos).", example = "12345678000195")
            @NotBlank @Pattern(regexp = "\\d{14}", message = "CNPJ deve ter 14 dígitos numéricos") String cnpj,
            @Schema(description = "E-mail comercial.", example = "vendas@techsul.com.br") @NotBlank @Email String email,
            @Schema(description = "Telefone fixo (opcional).", example = "(65) 3321-1000") String telefone,
            @Schema(description = "Telefone celular (opcional).", example = "(65) 99988-7766") String celular,
            @Schema(description = "Nome da pessoa de contato (opcional).", example = "Carlos Oliveira") String contato,
            @Schema(description = "Logradouro e número.", example = "Av. Historiador Rubens de Mendonça, 1500") @NotBlank String endereco,
            @Schema(description = "Bairro.", example = "Bosque da Saúde") @NotBlank String bairro) {}

    @Schema(name = "FornecedorUpdateRequest", description = "Dados para atualização de fornecedor.")
    record FornecedorUpdateRequest(
            @Schema(description = "Razão social da empresa.", example = "Tech Sul Equipamentos Ltda") @NotBlank String razaoSocial,
            @Schema(description = "Nome fantasia.", example = "Tech Sul TI") @NotBlank String nomeFantasia,
            @Schema(description = "E-mail comercial.", example = "comercial@techsul.com.br") @NotBlank @Email String email,
            @Schema(description = "Telefone fixo.", example = "(65) 3321-1000") String telefone,
            @Schema(description = "Telefone celular.", example = "(65) 99988-7766") String celular,
            @Schema(description = "Nome do contato.", example = "Carlos Oliveira") String contato,
            @Schema(description = "Logradouro e número.", example = "Av. Historiador Rubens de Mendonça, 1500") @NotBlank String endereco,
            @Schema(description = "Bairro.", example = "Bosque da Saúde") @NotBlank String bairro,
            @Schema(description = "Versão atual do registro.", example = "0") @NotNull Integer version) {}

    @Schema(name = "FornecedorResponse", description = "Representação HATEOAS de um fornecedor.")
    static class FornecedorResponse extends RepresentationModel<FornecedorResponse> {
        @Schema(description = "ID do fornecedor.", example = "1") public final Long id;
        @Schema(description = "Razão social.", example = "Tech Sul Equipamentos Ltda") public final String razaoSocial;
        @Schema(description = "Nome fantasia.", example = "Tech Sul TI") public final String nomeFantasia;
        @Schema(description = "CNPJ (14 dígitos).", example = "12345678000195") public final String cnpj;
        @Schema(description = "E-mail comercial.", example = "vendas@techsul.com.br") public final String email;
        @Schema(description = "Telefone fixo.", example = "(65) 3321-1000") public final String telefone;
        @Schema(description = "Telefone celular.", example = "(65) 99988-7766") public final String celular;
        @Schema(description = "Pessoa de contato.", example = "Carlos Oliveira") public final String contato;
        @Schema(description = "Endereço.", example = "Av. Historiador Rubens de Mendonça, 1500") public final String endereco;
        @Schema(description = "Bairro.", example = "Bosque da Saúde") public final String bairro;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        FornecedorResponse(Long id, String razaoSocial, String nomeFantasia, String cnpj,
                           String email, String telefone, String celular, String contato,
                           String endereco, String bairro, int version) {
            this.id = id; this.razaoSocial = razaoSocial; this.nomeFantasia = nomeFantasia;
            this.cnpj = cnpj; this.email = email; this.telefone = telefone;
            this.celular = celular; this.contato = contato; this.endereco = endereco;
            this.bairro = bairro; this.version = version;
        }
    }
}

