package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.Material;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/catalogo/materiais")
public class MaterialController {

    private final CatalogoService service;

    MaterialController(CatalogoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<MaterialResponse>> listar() {
        List<MaterialResponse> items = service.listarMateriais().stream()
                .map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(MaterialController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> criar(@Valid @RequestBody CriarRequest req) {
        var id = service.criarMaterial(req.descricao(), req.subgrupoId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> alterar(@PathVariable Long id, @Valid @RequestBody AlterarRequest req) {
        service.alterarMaterial(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> remover(@PathVariable Long id, @RequestParam int version) {
        service.removerMaterial(id, version);
        return ResponseEntity.noContent().build();
    }

    private MaterialResponse toResponse(Material m) {
        var r = new MaterialResponse(m.getId(), m.getDescricao(), m.getSubgrupoId(), m.getVersion());
        r.add(linkTo(methodOn(MaterialController.class).listar()).withRel("materiais"));
        return r;
    }

    record CriarRequest(@NotBlank String descricao, @NotNull @Positive Long subgrupoId) {}
    record AlterarRequest(@NotBlank String descricao, @NotNull Integer version) {}

    static class MaterialResponse extends RepresentationModel<MaterialResponse> {
        public final Long id;
        public final String descricao;
        public final Long subgrupoId;
        public final int version;
        MaterialResponse(Long id, String descricao, Long subgrupoId, int version) {
            this.id = id; this.descricao = descricao; this.subgrupoId = subgrupoId; this.version = version;
        }
    }
}
