package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/entes")
public class EnteController {

    private final PatrimonioService service;

    public EnteController(PatrimonioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<EnteResponse>> listar() {
        var items = service.listarEntes().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(EnteController.class).listar()).withSelfRel()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<EnteResponse> buscar(@PathVariable Long id) {
        return ResponseEntity.ok(toResponse(service.findEnte(id)));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<EnteResponse> criar(@Valid @RequestBody EnteRequest req) {
        var ente = service.criarEnte(req.nome(), req.uf(), req.codigoIbge(),
                Ente.Esfera.valueOf(req.esfera()), req.cnpj());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(ente.getId()).toUri();
        return ResponseEntity.created(uri).body(toResponse(ente));
    }

    @GetMapping("/{enteId}/unidades-gestoras")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<UgResponse>> listarUgs(@PathVariable Long enteId) {
        var items = service.listarUnidadesGestoras(enteId).stream().map(this::toUgResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(EnteController.class).listarUgs(enteId)).withSelfRel()));
    }

    @PostMapping("/{enteId}/unidades-gestoras")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<UgResponse> criarUg(@PathVariable Long enteId, @Valid @RequestBody UgRequest req) {
        var ug = service.criarUnidadeGestora(enteId, req.codigo(), req.nome());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/patrimonio/unidades-gestoras/{id}").buildAndExpand(ug.getId()).toUri();
        return ResponseEntity.created(uri).body(toUgResponse(ug));
    }

    private EnteResponse toResponse(Ente e) {
        var r = new EnteResponse(e.getId(), e.getNome(), e.getUf(), e.getCodigoIbge(),
                e.getEsfera().name(), e.getCnpj(), e.getVersion());
        r.add(linkTo(methodOn(EnteController.class).buscar(e.getId())).withSelfRel());
        r.add(linkTo(methodOn(EnteController.class).listarUgs(e.getId())).withRel("unidades-gestoras"));
        return r;
    }

    private UgResponse toUgResponse(UnidadeGestora ug) {
        var r = new UgResponse(ug.getId(), ug.getEnteId(), ug.getCodigo(), ug.getNome(), ug.getVersion());
        r.add(linkTo(methodOn(EnteController.class).buscar(ug.getEnteId())).withRel("ente"));
        return r;
    }

    record EnteRequest(
            @NotBlank @Size(max = 150) String nome,
            @NotBlank @Size(min = 2, max = 2) String uf,
            @NotBlank @Size(max = 10) String codigoIbge,
            @NotBlank String esfera,
            @NotBlank @Size(max = 18) String cnpj) {}

    record UgRequest(
            @NotBlank @Size(max = 20) String codigo,
            @NotBlank @Size(max = 150) String nome) {}

    static class EnteResponse extends RepresentationModel<EnteResponse> {
        public final Long id;
        public final String nome, uf, codigoIbge, esfera, cnpj;
        public final int version;
        EnteResponse(Long id, String nome, String uf, String codigoIbge,
                     String esfera, String cnpj, int version) {
            this.id = id; this.nome = nome; this.uf = uf;
            this.codigoIbge = codigoIbge; this.esfera = esfera;
            this.cnpj = cnpj; this.version = version;
        }
    }

    static class UgResponse extends RepresentationModel<UgResponse> {
        public final Long id, enteId;
        public final String codigo, nome;
        public final int version;
        UgResponse(Long id, Long enteId, String codigo, String nome, int version) {
            this.id = id; this.enteId = enteId;
            this.codigo = codigo; this.nome = nome; this.version = version;
        }
    }
}
