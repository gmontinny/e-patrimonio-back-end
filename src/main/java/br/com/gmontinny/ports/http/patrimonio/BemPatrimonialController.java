package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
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
@RequestMapping("/api/v1/patrimonio/bens")
public class BemPatrimonialController {

    private final PatrimonioService service;

    public BemPatrimonialController(PatrimonioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<BemResponse>> listar() {
        var items = service.listarBens().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(BemPatrimonialController.class).listar()).withSelfRel()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<BemResponse> buscar(@PathVariable String id) {
        return ResponseEntity.ok(toResponse(service.findBem(id)));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<Void> cadastrar(@Valid @RequestBody CadastrarRequest req) {
        service.cadastrarBem(req.id(), req.serial(),
                BemPatrimonial.Situacao.valueOf(req.situacao()),
                req.observacao(), req.imagem(),
                req.materialId(), req.modeloId(), req.fornecedorId(), req.localId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(req.id()).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<Void> alterar(@PathVariable String id, @Valid @RequestBody AlterarRequest req) {
        service.alterarBem(id, BemPatrimonial.Situacao.valueOf(req.situacao()),
                req.serial(), req.observacao(), req.imagem(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    ResponseEntity<Void> remover(@PathVariable String id, @RequestParam int version) {
        service.removerBem(id, version);
        return ResponseEntity.noContent().build();
    }

    private BemResponse toResponse(BemPatrimonial b) {
        CoordenadaGeografica c = b.getCoordenada();
        var r = new BemResponse(b.getId(), b.getSerial(), b.getSituacao().name(),
                b.isStatusBaixa(), b.getObservacao(), b.getImagem(),
                b.getMaterialId(), b.getModeloId(), b.getFornecedorId(), b.getLocalId(),
                c != null ? c.latitude() : null,
                c != null ? c.longitude() : null,
                b.getVersion());
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(b.getId())).withSelfRel());
        r.add(linkTo(methodOn(BemPatrimonialController.class).listar()).withRel("bens"));
        return r;
    }

    record CadastrarRequest(
            @NotBlank @Size(max = 50) String id,
            @Size(max = 100) String serial,
            @NotBlank @Pattern(regexp = "ATIVO|INATIVO") String situacao,
            @Size(max = 500) String observacao,
            @Size(max = 255) String imagem,
            @NotNull @Positive Long materialId,
            @NotNull @Positive Long modeloId,
            @NotNull @Positive Long fornecedorId,
            @NotNull @Positive Long localId) {}

    record AlterarRequest(
            @NotBlank @Pattern(regexp = "ATIVO|INATIVO") String situacao,
            @Size(max = 100) String serial,
            @Size(max = 500) String observacao,
            @Size(max = 255) String imagem,
            @NotNull Integer version) {}

    static class BemResponse extends RepresentationModel<BemResponse> {
        public final String id, serial, situacao, observacao, imagem;
        public final boolean statusBaixa;
        public final Long materialId, modeloId, fornecedorId, localId;
        public final Double latitude, longitude;
        public final int version;

        BemResponse(String id, String serial, String situacao, boolean statusBaixa,
                    String observacao, String imagem,
                    Long materialId, Long modeloId, Long fornecedorId, Long localId,
                    Double latitude, Double longitude, int version) {
            this.id = id; this.serial = serial; this.situacao = situacao;
            this.statusBaixa = statusBaixa; this.observacao = observacao; this.imagem = imagem;
            this.materialId = materialId; this.modeloId = modeloId;
            this.fornecedorId = fornecedorId; this.localId = localId;
            this.latitude = latitude; this.longitude = longitude; this.version = version;
        }
    }
}
