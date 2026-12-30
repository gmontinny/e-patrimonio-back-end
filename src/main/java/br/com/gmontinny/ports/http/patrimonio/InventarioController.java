package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.InventarioAnual;
import br.com.gmontinny.ports.http.HateoasPageBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/inventarios")
@Tag(name = "Patrimônio — Inventário Anual", description = "Campanhas anuais de inventário físico-financeiro por Unidade Gestora (`ABERTO` → `EM_ANDAMENTO` → `ENCERRADO`) e conferência *in loco* de itens.")
public class InventarioController {

    private final PatrimonioService service;

    public InventarioController(PatrimonioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar campanhas de inventário anual (paginado)",
            description = "Retorna `PagedModel` HATEOAS com as campanhas de inventário filtráveis por `unidadeGestoraId` e `exercicio`. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Página de inventários retornada com sucesso.")
    public ResponseEntity<PagedModel<InventarioResponse>> listar(
            @Parameter(description = "Filtrar por Unidade Gestora.") @RequestParam(required = false) Long unidadeGestoraId,
            @Parameter(description = "Filtrar por exercício (ano).", example = "2026") @RequestParam(required = false) Integer exercicio,
            @Parameter(description = "Página (0-indexed).", example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Tamanho da página (padrão 20, máx 200).", example = "20") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Ordenação `campo,asc|desc` (ex.: `exercicio,desc`).") @RequestParam(required = false) String sort) {
        var list = service.listarInventarios(unidadeGestoraId, exercicio);
        var sorted = HateoasPageBuilder.sort(list, sort, java.util.Map.of(
                "exercicio", InventarioAnual::getExercicio,
                "dataInicio", InventarioAnual::getDataInicio,
                "situacao", i -> i.getSituacao().name()
        ));
        var items = sorted.stream().map(this::toResponse).toList();
        var q = new java.util.LinkedHashMap<String, Object>();
        q.put("unidadeGestoraId", unidadeGestoraId);
        q.put("exercicio", exercicio);
        return ResponseEntity.ok(HateoasPageBuilder.toPagedModel(items, page, size, sort, q));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Criar campanha de inventário anual",
            description = "Abre um inventário físico-financeiro (status inicial `ABERTO`) para uma Unidade Gestora e exercício, vinculado à portaria da comissão. Requer permissão `patrimonio:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Inventário criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do inventário criado.", schema = @Schema(type = "string", example = "/api/v1/patrimonio/inventarios/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<InventarioResponse> criar(@Valid @RequestBody CriarInventarioRequest req) {
        var inv = service.criarInventario(req.unidadeGestoraId(), req.exercicio(),
                req.numeroPortaria(), req.dataInicio());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(inv.getId()).toUri();
        return ResponseEntity.created(uri).body(toResponse(inv));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Buscar inventário por ID", description = "Retorna os metadados e a situação atual de uma campanha de inventário. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inventário encontrado."),
            @ApiResponse(responseCode = "404", description = "Inventário não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<InventarioResponse> buscar(
            @Parameter(description = "ID do inventário.", example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(toResponse(service.findInventario(id)));
    }

    @PatchMapping("/{id}/iniciar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Iniciar inventário", description = "Transiciona o inventário de `ABERTO` para `EM_ANDAMENTO`. Exige `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inventário iniciado."),
            @ApiResponse(responseCode = "404", description = "Inventário não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Transição inválida (inventário não está `ABERTO`).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<InventarioResponse> iniciar(
            @Parameter(description = "ID do inventário.", example = "1") @PathVariable Long id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        return ResponseEntity.ok(toResponse(service.iniciarInventario(id, version)));
    }

    @PatchMapping("/{id}/encerrar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Encerrar inventário", description = "Finaliza a campanha (`EM_ANDAMENTO` → `ENCERRADO`) registrando a data de encerramento. Exige `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inventário encerrado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Inventário não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Transição inválida ou data de encerramento inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<InventarioResponse> encerrar(
            @Parameter(description = "ID do inventário.", example = "1") @PathVariable Long id,
            @Valid @RequestBody EncerrarRequest req) {
        return ResponseEntity.ok(toResponse(service.encerrarInventario(id, req.dataEncerramento(), req.version())));
    }

    @PostMapping("/{id}/itens")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Registrar item conferido no inventário",
            description = "Registra o resultado da conferência *in loco* de um bem durante a campanha de inventário. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Item registrado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Inventário ou bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Resultado inválido ou inventário já encerrado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<ItemResponse> registrarItem(
            @Parameter(description = "ID do inventário.", example = "1") @PathVariable Long id,
            @Valid @RequestBody ItemRequest req) {
        var item = service.registrarItem(id, req.bemId(),
                InventarioAnual.ResultadoItem.valueOf(req.resultado()), req.observacao());
        return ResponseEntity.ok(toItemResponse(item, id));
    }

    @GetMapping("/{id}/itens")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar itens conferidos do inventário", description = "Lista todos os bens conferidos e suas divergências dentro de um inventário. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de itens retornada com sucesso.")
    ResponseEntity<CollectionModel<ItemResponse>> listarItens(
            @Parameter(description = "ID do inventário.", example = "1") @PathVariable Long id) {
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

    @Schema(name = "CriarInventarioRequest", description = "Dados para abertura de campanha anual de inventário.")
    record CriarInventarioRequest(
            @Schema(description = "ID da Unidade Gestora inventariada.", example = "1") @NotNull @Positive Long unidadeGestoraId,
            @Schema(description = "Ano de exercício do inventário.", example = "2025") @NotNull Integer exercicio,
            @Schema(description = "Número da portaria que designou a Comissão de Inventário.", example = "Portaria nº 142/2025") @NotBlank String numeroPortaria,
            @Schema(description = "Data de início da campanha (ISO-8601).", example = "2025-11-01") @NotNull LocalDate dataInicio) {}

    @Schema(name = "InventarioEncerrarRequest", description = "Dados para encerramento de inventário.")
    record EncerrarRequest(
            @Schema(description = "Data de encerramento da campanha (ISO-8601).", example = "2025-12-15") @NotNull LocalDate dataEncerramento,
            @Schema(description = "Versão atual do registro.", example = "1") @NotNull Integer version) {}

    @Schema(name = "InventarioItemRequest", description = "Resultado da conferência in loco de um bem.")
    record ItemRequest(
            @Schema(description = "Número de tombamento do bem conferido.", example = "PAT-2025-0001") @NotBlank String bemId,
            @Schema(description = "Resultado da conferência física.", example = "ENCONTRADO",
                    allowableValues = {"ENCONTRADO", "NAO_LOCALIZADO", "OUTRO_SETOR", "SEM_TOMBAMENTO"}) @NotBlank String resultado,
            @Schema(description = "Observações sobre o estado ou divergência encontrada.", example = "Plaqueta legível, em uso normal") String observacao) {}

    @Schema(name = "InventarioResponse", description = "Representação HATEOAS de uma campanha de inventário.")
    static class InventarioResponse extends RepresentationModel<InventarioResponse> {
        @Schema(description = "ID do inventário.", example = "1") public final Long id;
        @Schema(description = "ID da Unidade Gestora.", example = "1") public final Long unidadeGestoraId;
        @Schema(description = "Exercício (ano).", example = "2025") public final int exercicio;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;
        @Schema(description = "Número da portaria.", example = "Portaria nº 142/2025") public final String numeroPortaria;
        @Schema(description = "Situação da campanha.", example = "ABERTO", allowableValues = {"ABERTO", "EM_ANDAMENTO", "ENCERRADO"}) public final String situacao;
        @Schema(description = "Data de início.", example = "2025-11-01") public final LocalDate dataInicio;
        @Schema(description = "Data de encerramento.", example = "2025-12-15") public final LocalDate dataEncerramento;

        InventarioResponse(Long id, Long unidadeGestoraId, int exercicio, String numeroPortaria,
                           String situacao, LocalDate dataInicio, LocalDate dataEncerramento, int version) {
            this.id = id; this.unidadeGestoraId = unidadeGestoraId; this.exercicio = exercicio;
            this.numeroPortaria = numeroPortaria; this.situacao = situacao;
            this.dataInicio = dataInicio; this.dataEncerramento = dataEncerramento; this.version = version;
        }
    }

    @Schema(name = "InventarioItemResponse", description = "Representação HATEOAS de um item conferido no inventário.")
    static class ItemResponse extends RepresentationModel<ItemResponse> {
        @Schema(description = "ID do item de inventário.", example = "1") public final Long id;
        @Schema(description = "ID da campanha de inventário.", example = "1") public final Long inventarioId;
        @Schema(description = "Número de tombamento do bem.", example = "PAT-2025-0001") public final String bemId;
        @Schema(description = "Resultado da conferência.", example = "ENCONTRADO",
                allowableValues = {"ENCONTRADO", "NAO_LOCALIZADO", "OUTRO_SETOR", "SEM_TOMBAMENTO"}) public final String resultado;
        @Schema(description = "Observações.") public final String observacao;

        ItemResponse(Long id, Long inventarioId, String bemId, String resultado, String observacao) {
            this.id = id; this.inventarioId = inventarioId; this.bemId = bemId;
            this.resultado = resultado; this.observacao = observacao;
        }
    }
}

