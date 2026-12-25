package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{bemId}/transferencias")
public class TransferenciaController {

    private final PatrimonioService service;

    public TransferenciaController(PatrimonioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<TransferenciaResponse>> historico(@PathVariable String bemId) {
        var items = service.historicoTransferencias(bemId).stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(TransferenciaController.class).historico(bemId)).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<TransferenciaResponse> transferir(@PathVariable String bemId,
                                                     @Valid @RequestBody TransferirRequest req,
                                                     Authentication auth) {
        CoordenadaGeografica coordDestino = (req.latitudeDestino() != null && req.longitudeDestino() != null)
                ? new CoordenadaGeografica(req.latitudeDestino(), req.longitudeDestino()) : null;
        Long usuarioId = resolveUsuarioId(auth);
        var t = service.transferirBem(bemId, req.localDestinoId(), coordDestino,
                req.data() != null ? req.data() : LocalDate.now(), usuarioId);
        return ResponseEntity.ok(toResponse(t));
    }

    @PatchMapping("/{transferenciaId}/receber")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<TransferenciaResponse> receber(@PathVariable String bemId,
                                                   @PathVariable Long transferenciaId,
                                                   @RequestParam int version) {
        return ResponseEntity.ok(toResponse(service.aceitarTransferencia(transferenciaId, version)));
    }

    @PatchMapping("/{transferenciaId}/recusar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<TransferenciaResponse> recusar(@PathVariable String bemId,
                                                   @PathVariable Long transferenciaId,
                                                   @RequestParam int version) {
        return ResponseEntity.ok(toResponse(service.recusarTransferencia(transferenciaId, version)));
    }

    private Long resolveUsuarioId(Authentication auth) {
        try { return Long.parseLong(auth.getPrincipal().toString()); }
        catch (NumberFormatException e) { return null; }
    }

    private TransferenciaResponse toResponse(Transferencia t) {
        var r = new TransferenciaResponse(
                t.getId(), t.getBemId(),
                t.getLocalOrigemId(), t.getLocalDestinoId(),
                t.getCoordenadaOrigem() != null ? t.getCoordenadaOrigem().latitude() : null,
                t.getCoordenadaOrigem() != null ? t.getCoordenadaOrigem().longitude() : null,
                t.getCoordenadaDestino() != null ? t.getCoordenadaDestino().latitude() : null,
                t.getCoordenadaDestino() != null ? t.getCoordenadaDestino().longitude() : null,
                t.getData(), t.getUsuarioId(), t.getSituacao().name(), t.getMotivo(), t.getVersion());
        r.add(linkTo(methodOn(TransferenciaController.class).historico(t.getBemId())).withRel("historico"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(t.getBemId())).withRel("bem"));
        return r;
    }

    record TransferirRequest(
            @NotNull @Positive Long localDestinoId,
            @DecimalMin("-90.0") @DecimalMax("90.0") Double latitudeDestino,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double longitudeDestino,
            LocalDate data) {}

    static class TransferenciaResponse extends RepresentationModel<TransferenciaResponse> {
        public final Long id;
        public final String bemId, situacao, motivo;
        public final Long localOrigemId, localDestinoId;
        public final Double latOrigem, lonOrigem, latDestino, lonDestino;
        public final LocalDate data;
        public final Long usuarioId;
        public final int version;

        TransferenciaResponse(Long id, String bemId, Long localOrigemId, Long localDestinoId,
                               Double latOrigem, Double lonOrigem, Double latDestino, Double lonDestino,
                               LocalDate data, Long usuarioId, String situacao, String motivo, int version) {
            this.id = id; this.bemId = bemId;
            this.localOrigemId = localOrigemId; this.localDestinoId = localDestinoId;
            this.latOrigem = latOrigem; this.lonOrigem = lonOrigem;
            this.latDestino = latDestino; this.lonDestino = lonDestino;
            this.data = data; this.usuarioId = usuarioId;
            this.situacao = situacao; this.motivo = motivo; this.version = version;
        }
    }
}
