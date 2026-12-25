package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.Baixa;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{bemId}/baixa")
public class BaixaController {

    private final PatrimonioService service;

    public BaixaController(PatrimonioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<BaixaResponse> consultar(@PathVariable String bemId) {
        return ResponseEntity.ok(toResponse(service.findBaixaByBem(bemId)));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<BaixaResponse> baixar(@PathVariable String bemId,
                                         @Valid @RequestBody BaixarRequest req) {
        var baixa = service.baixarBem(bemId, req.usuarioId());
        return ResponseEntity.ok(toResponse(baixa));
    }

    private BaixaResponse toResponse(Baixa b) {
        var r = new BaixaResponse(b.getId(), b.getBemId(), b.getData(), b.getHora(),
                b.getUsuarioId(), b.getVersion());
        r.add(linkTo(methodOn(BaixaController.class).consultar(b.getBemId())).withSelfRel());
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(b.getBemId())).withRel("bem"));
        return r;
    }

    record BaixarRequest(@NotNull @Positive Long usuarioId) {}

    static class BaixaResponse extends RepresentationModel<BaixaResponse> {
        public final Long id;
        public final String bemId;
        public final LocalDate data;
        public final LocalTime hora;
        public final Long usuarioId;
        public final int version;

        BaixaResponse(Long id, String bemId, LocalDate data, LocalTime hora,
                      Long usuarioId, int version) {
            this.id = id; this.bemId = bemId; this.data = data;
            this.hora = hora; this.usuarioId = usuarioId; this.version = version;
        }
    }
}
