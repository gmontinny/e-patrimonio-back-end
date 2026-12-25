package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Fornecedor;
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
public class FornecedorController {

    private final CatalogoService service;

    FornecedorController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<FornecedorResponse>> listar() {
        var items = service.listarFornecedores().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(FornecedorController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> criar(@Valid @RequestBody FornecedorRequest req) {
        var id = service.criarFornecedor(req.razaoSocial(), req.nomeFantasia(), req.cnpj(),
                req.email(), req.telefone(), req.celular(), req.contato(), req.endereco(), req.bairro());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> alterar(@PathVariable Long id, @Valid @RequestBody FornecedorUpdateRequest req) {
        service.alterarFornecedor(id, req.razaoSocial(), req.nomeFantasia(), req.email(),
                req.telefone(), req.celular(), req.contato(), req.endereco(), req.bairro(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> remover(@PathVariable Long id, @RequestParam int version) {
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

    record FornecedorRequest(
            @NotBlank String razaoSocial,
            @NotBlank String nomeFantasia,
            @NotBlank @Pattern(regexp = "\\d{14}", message = "CNPJ deve ter 14 dígitos numéricos") String cnpj,
            @NotBlank @Email String email,
            String telefone, String celular, String contato,
            @NotBlank String endereco,
            @NotBlank String bairro) {}

    record FornecedorUpdateRequest(
            @NotBlank String razaoSocial,
            @NotBlank String nomeFantasia,
            @NotBlank @Email String email,
            String telefone, String celular, String contato,
            @NotBlank String endereco,
            @NotBlank String bairro,
            @NotNull Integer version) {}

    static class FornecedorResponse extends RepresentationModel<FornecedorResponse> {
        public final Long id;
        public final String razaoSocial, nomeFantasia, cnpj, email;
        public final String telefone, celular, contato, endereco, bairro;
        public final int version;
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
