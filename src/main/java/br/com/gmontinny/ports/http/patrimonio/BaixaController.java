package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.Baixa;
import jakarta.validation.Valid;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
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
                                         @Valid @RequestBody(required = false) BaixarRequest req,
                                         Authentication auth) {
        Long usuarioId = resolveUsuarioId(auth);
        Baixa.Modalidade modalidade = (req != null && req.modalidade() != null)
                ? Baixa.Modalidade.valueOf(req.modalidade()) : null;
        var baixa = service.baixarBem(bemId, usuarioId, modalidade,
                req != null ? req.processoAdministrativo() : null,
                req != null ? req.laudoAta() : null,
                req != null ? req.valorContabilBaixado() : null);
        return ResponseEntity.ok(toResponse(baixa));
    }

    private Long resolveUsuarioId(Authentication auth) {
        try { return Long.parseLong(auth.getPrincipal().toString()); }
        catch (NumberFormatException e) { return null; }
    }

    record BaixarRequest(
            String modalidade,
            String processoAdministrativo,
            String laudoAta,
            BigDecimal valorContabilBaixado) {}

    private BaixaResponse toResponse(Baixa b) {
        var r = new BaixaResponse(b.getId(), b.getBemId(), b.getData(), b.getHora(),
                b.getUsuarioId(),
                b.getModalidade() != null ? b.getModalidade().name() : null,
                b.getProcessoAdministrativo(), b.getLaudoAta(),
                b.getValorContabilBaixado(), b.getVersion());
        r.add(linkTo(methodOn(BaixaController.class).consultar(b.getBemId())).withSelfRel());
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(b.getBemId())).withRel("bem"));
        return r;
    }

    static class BaixaResponse extends RepresentationModel<BaixaResponse> {
        public final Long id;
        public final String bemId, modalidade, processoAdministrativo, laudoAta;
        public final LocalDate data;
        public final LocalTime hora;
        public final Long usuarioId;
        public final BigDecimal valorContabilBaixado;
        public final int version;

        BaixaResponse(Long id, String bemId, LocalDate data, LocalTime hora,
                      Long usuarioId, String modalidade, String processoAdministrativo,
                      String laudoAta, BigDecimal valorContabilBaixado, int version) {
            this.id = id; this.bemId = bemId; this.data = data;
            this.hora = hora; this.usuarioId = usuarioId; this.modalidade = modalidade;
            this.processoAdministrativo = processoAdministrativo; this.laudoAta = laudoAta;
            this.valorContabilBaixado = valorContabilBaixado; this.version = version;
        }
    }
}
