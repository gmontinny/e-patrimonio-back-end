package br.com.gmontinny.ports.http.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.catalogo.Local;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/catalogo/locais")
public class LocalController {

    private final CatalogoService service;

    LocalController(CatalogoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<LocalResponse>> listar() {
        var items = service.listarLocais().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(LocalController.class).listar()).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> criar(@Valid @RequestBody CriarRequest req) {
        var id = service.criarLocal(req.descricao(), req.setorId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> alterar(@PathVariable Long id, @Valid @RequestBody AlterarRequest req) {
        service.alterarLocal(id, req.descricao(), req.version());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/coordenada")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> georreferenciar(@PathVariable Long id, @Valid @RequestBody CoordenadaRequest req) {
        service.georreferenciarLocal(id, req.latitude(), req.longitude(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'catalogo',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> remover(@PathVariable Long id, @RequestParam int version) {
        service.removerLocal(id, version);
        return ResponseEntity.noContent().build();
    }

    private LocalResponse toResponse(Local l) {
        CoordenadaGeografica c = l.getCoordenada();
        var r = new LocalResponse(l.getId(), l.getDescricao(), l.getSetorId(),
                c != null ? c.latitude() : null,
                c != null ? c.longitude() : null,
                l.getVersion());
        r.add(linkTo(methodOn(LocalController.class).listar()).withRel("locais"));
        return r;
    }

    record CriarRequest(@NotBlank String descricao, @Positive Long setorId) {}
    record AlterarRequest(@NotBlank String descricao, @NotNull Integer version) {}
    record CoordenadaRequest(
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @NotNull Integer version) {}

    static class LocalResponse extends RepresentationModel<LocalResponse> {
        public final Long id;
        public final String descricao;
        public final Long setorId;
        public final Double latitude;
        public final Double longitude;
        public final int version;
        LocalResponse(Long id, String descricao, Long setorId, Double latitude, Double longitude, int version) {
            this.id = id; this.descricao = descricao; this.setorId = setorId;
            this.latitude = latitude; this.longitude = longitude; this.version = version;
        }
    }
}
