package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Grupo;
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
@RequestMapping("/api/v1/catalogo/grupos")
public class GrupoController {

    private static final String OP = "T(br.com.gmontinny.application.identity.AccountService.Operation)";

    private final CatalogoService service;

    GrupoController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<GrupoResponse>> listar() {
        var items = service.listarGrupos().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(GrupoController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> criar(@Valid @RequestBody DescricaoRequest req) {
        var id = service.criarGrupo(req.descricao());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> alterar(@PathVariable Long id, @Valid @RequestBody AlterarRequest req) {
        service.alterarGrupo(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> remover(@PathVariable Long id, @RequestParam int version) {
        service.removerGrupo(id, version);
        return ResponseEntity.noContent().build();
    }

    private GrupoResponse toResponse(Grupo g) {
        var r = new GrupoResponse(g.getId(), g.getDescricao(), g.getVersion());
        r.add(linkTo(methodOn(GrupoController.class).listar()).withRel("grupos"));
        return r;
    }

    record DescricaoRequest(@NotBlank String descricao) {}
    record AlterarRequest(@NotBlank String descricao, @NotNull Integer version) {}

    static class GrupoResponse extends RepresentationModel<GrupoResponse> {
        public final Long id;
        public final String descricao;
        public final int version;
        GrupoResponse(Long id, String descricao, int version) {
            this.id = id; this.descricao = descricao; this.version = version;
        }
    }
}
