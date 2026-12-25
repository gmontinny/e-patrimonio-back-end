package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.InventarioAnual;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/inventarios")
public class InventarioController {

    private final PatrimonioService service;

    public InventarioController(PatrimonioService service) { this.service = service; }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<InventarioResponse> criar(@Valid @RequestBody CriarInventarioRequest req) {
        var inv = service.criarInventario(req.unidadeGestoraId(), req.exercicio(),
                req.numeroPortaria(), req.dataInicio());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(inv.getId()).toUri();
        return ResponseEntity.created(uri).body(toResponse(inv));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<InventarioResponse> buscar(@PathVariable Long id) {
        return ResponseEntity.ok(toResponse(service.findInventario(id)));
    }

    @PatchMapping("/{id}/iniciar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<InventarioResponse> iniciar(@PathVariable Long id, @RequestParam int version) {
        return ResponseEntity.ok(toResponse(service.iniciarInventario(id, version)));
    }

    @PatchMapping("/{id}/encerrar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<InventarioResponse> encerrar(@PathVariable Long id,
                                                 @Valid @RequestBody EncerrarRequest req) {
        return ResponseEntity.ok(toResponse(service.encerrarInventario(id, req.dataEncerramento(), req.version())));
    }

    @PostMapping("/{id}/itens")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<ItemResponse> registrarItem(@PathVariable Long id,
                                                @Valid @RequestBody ItemRequest req) {
        var item = service.registrarItem(id, req.bemId(),
                InventarioAnual.ResultadoItem.valueOf(req.resultado()), req.observacao());
        return ResponseEntity.ok(toItemResponse(item, id));
    }

    @GetMapping("/{id}/itens")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<ItemResponse>> listarItens(@PathVariable Long id) {
        var items = service.itensInventario(id).stream().map(i -> toItemResponse(i, id)).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(InventarioController.class).listarItens(id)).withSelfRel()));
    }

    private InventarioResponse toResponse(InventarioAnual inv) {
        var r = new InventarioResponse(inv.getId(), inv.getUnidadeGestoraId(), inv.getExercicio(),
                inv.getNumeroPortaria(), inv.getSituacao().name(),
                inv.getDataInicio(), inv.getDataEncerramento(), inv.getVersion());
        r.add(linkTo(methodOn(InventarioController.class).buscar(inv.getId())).withSelfRel());
        r.add(linkTo(methodOn(InventarioController.class).listarItens(inv.getId())).withRel("itens"));
        return r;
    }

    private ItemResponse toItemResponse(InventarioAnual.ItemInventario item, Long inventarioId) {
        var r = new ItemResponse(item.id(), item.inventarioId(), item.bemId(),
                item.resultado().name(), item.observacao());
        r.add(linkTo(methodOn(InventarioController.class).buscar(inventarioId)).withRel("inventario"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(item.bemId())).withRel("bem"));
        return r;
    }

    record CriarInventarioRequest(
            @NotNull @Positive Long unidadeGestoraId,
            @NotNull Integer exercicio,
            @NotBlank String numeroPortaria,
            @NotNull LocalDate dataInicio) {}

    record EncerrarRequest(
            @NotNull LocalDate dataEncerramento,
            @NotNull Integer version) {}

    record ItemRequest(
            @NotBlank String bemId,
            @NotBlank String resultado,
            String observacao) {}

    static class InventarioResponse extends RepresentationModel<InventarioResponse> {
        public final Long id, unidadeGestoraId;
        public final int exercicio, version;
        public final String numeroPortaria, situacao;
        public final LocalDate dataInicio, dataEncerramento;
        InventarioResponse(Long id, Long unidadeGestoraId, int exercicio, String numeroPortaria,
                           String situacao, LocalDate dataInicio, LocalDate dataEncerramento, int version) {
            this.id = id; this.unidadeGestoraId = unidadeGestoraId; this.exercicio = exercicio;
            this.numeroPortaria = numeroPortaria; this.situacao = situacao;
            this.dataInicio = dataInicio; this.dataEncerramento = dataEncerramento; this.version = version;
        }
    }

    static class ItemResponse extends RepresentationModel<ItemResponse> {
        public final Long id, inventarioId;
        public final String bemId, resultado, observacao;
        ItemResponse(Long id, Long inventarioId, String bemId, String resultado, String observacao) {
            this.id = id; this.inventarioId = inventarioId; this.bemId = bemId;
            this.resultado = resultado; this.observacao = observacao;
        }
    }
}
