package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.TermoResponsabilidade;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{bemId}/termos")
public class TermoResponsabilidadeController {

    private final PatrimonioService service;

    public TermoResponsabilidadeController(PatrimonioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<TermoResponse>> historico(@PathVariable String bemId) {
        var items = service.historicoTermos(bemId).stream().map(t -> toResponse(t, bemId)).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(TermoResponsabilidadeController.class).historico(bemId)).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<TermoResponse> emitir(@PathVariable String bemId,
                                          @Valid @RequestBody EmitirRequest req) {
        var termo = service.emitirTermo(bemId, req.guardiaoUserId(),
                req.dataEmissao() != null ? req.dataEmissao() : LocalDate.now());
        return ResponseEntity.ok(toResponse(termo, bemId));
    }

    @PatchMapping("/vigente/encerrar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<TermoResponse> encerrar(@PathVariable String bemId,
                                            @Valid @RequestBody EncerrarRequest req) {
        var termo = service.encerrarTermo(bemId, req.dataEncerramento(), req.version());
        return ResponseEntity.ok(toResponse(termo, bemId));
    }

    private TermoResponse toResponse(TermoResponsabilidade t, String bemId) {
        var r = new TermoResponse(t.getId(), t.getBemId(), t.getGuardiaoUserId(),
                t.getDataEmissao(), t.getSituacao().name(), t.getDataEncerramento(), t.getVersion());
        r.add(linkTo(methodOn(TermoResponsabilidadeController.class).historico(bemId)).withRel("historico"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(bemId)).withRel("bem"));
        return r;
    }

    record EmitirRequest(
            @NotBlank String guardiaoUserId,
            LocalDate dataEmissao) {}

    record EncerrarRequest(
            @NotNull LocalDate dataEncerramento,
            @NotNull Integer version) {}

    static class TermoResponse extends RepresentationModel<TermoResponse> {
        public final Long id;
        public final String bemId, guardiaoUserId, situacao;
        public final LocalDate dataEmissao, dataEncerramento;
        public final int version;
        TermoResponse(Long id, String bemId, String guardiaoUserId,
                      LocalDate dataEmissao, String situacao,
                      LocalDate dataEncerramento, int version) {
            this.id = id; this.bemId = bemId; this.guardiaoUserId = guardiaoUserId;
            this.dataEmissao = dataEmissao; this.situacao = situacao;
            this.dataEncerramento = dataEncerramento; this.version = version;
        }
    }
}
