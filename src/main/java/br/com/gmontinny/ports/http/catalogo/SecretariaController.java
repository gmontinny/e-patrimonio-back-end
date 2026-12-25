package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Secretaria;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/catalogo/secretarias")
public class SecretariaController {

    private final CatalogoService service;

    SecretariaController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<SecretariaResponse>> listar() {
        var items = service.listarSecretarias().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(SecretariaController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> criar(@Valid @RequestBody DescricaoRequest req) {
        var id = service.criarSecretaria(req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> alterar(@PathVariable Long id, @Valid @RequestBody AlterarRequest req) {
        service.alterarSecretaria(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> remover(@PathVariable Long id, @RequestParam int version) {
        service.removerSecretaria(id, version);
        return ResponseEntity.noContent().build();
    }

    private SecretariaResponse toResponse(Secretaria s) {
        var r = new SecretariaResponse(s.getId(), s.getDescricao(), s.getVersion());
        r.add(linkTo(methodOn(SecretariaController.class).listar()).withRel("secretarias"));
        return r;
    }

    record DescricaoRequest(@NotBlank String descricao) {}
    record AlterarRequest(@NotBlank String descricao, @NotNull Integer version) {}

    static class SecretariaResponse extends RepresentationModel<SecretariaResponse> {
        public final Long id;
        public final String descricao;
        public final int version;
        SecretariaResponse(Long id, String descricao, int version) {
            this.id = id; this.descricao = descricao; this.version = version;
        }
    }
}
