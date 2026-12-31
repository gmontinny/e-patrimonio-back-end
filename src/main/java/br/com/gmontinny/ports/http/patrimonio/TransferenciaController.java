package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.MovimentacaoService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import br.com.gmontinny.ports.http.HateoasPageBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{bemId}/transferencias")
@Tag(name = "Patrimônio — Transferências", description = "Movimentação georreferenciada de bens entre locais físicos, com workflow de aceite (`EM_TRANSITO` → `RECEBIDA` / `RECUSADA`) e autoria extraída automaticamente do JWT.")
public class TransferenciaController {

    private final MovimentacaoService service;

    public TransferenciaController(MovimentacaoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar histórico de transferências (paginado)",
            description = "Retorna `PagedModel` HATEOAS com todas as movimentações de um bem, ordenáveis por `data` ou `situacao`. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página do histórico retornada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<PagedModel<TransferenciaResponse>> historico(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Parameter(description = "Página (0-indexed).", example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Tamanho da página (padrão 20, máx 200).", example = "20") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Ordenação `campo,asc|desc` (ex.: `data,desc`).", example = "data,desc") @RequestParam(required = false) String sort) {
        var list = service.historicoTransferencias(bemId);
        var sorted = HateoasPageBuilder.sort(list, sort, java.util.Map.of(
                "data", Transferencia::getData,
                "situacao", t -> t.getSituacao().name()
        ));
        var items = sorted.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(HateoasPageBuilder.toPagedModel(items, page, size, sort, null));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Transferir bem para outro local",
            description = "Registra a movimentação do bem para um novo local físico (origem deve ser diferente do destino; bens baixados não podem ser transferidos). O `usuarioId` é extraído exclusivamente do token JWT. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Transferência registrada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Local de destino igual à origem, bem baixado ou coordenadas inválidas.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<TransferenciaResponse> transferir(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Valid @RequestBody TransferirRequest req,
            Authentication auth) {
        CoordenadaGeografica coordDestino = (req.latitudeDestino() != null && req.longitudeDestino() != null)
                ? new CoordenadaGeografica(req.latitudeDestino(), req.longitudeDestino()) : null;
        String usuarioId = resolveUsuarioId(auth);
        var t = service.transferirBem(bemId, req.localDestinoId(), coordDestino,
                req.data() != null ? req.data() : LocalDate.now(), usuarioId);
        return ResponseEntity.ok(toResponse(t));
    }

    @PatchMapping("/{transferenciaId}/receber")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Confirmar recebimento da transferência",
            description = "Altera a situação de uma transferência `EM_TRANSITO` para `RECEBIDA`. Exige `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recebimento confirmado."),
            @ApiResponse(responseCode = "404", description = "Transferência não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Transferência não está `EM_TRANSITO`.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<TransferenciaResponse> receber(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Parameter(description = "ID da transferência.", example = "1") @PathVariable Long transferenciaId,
            @Parameter(description = "Versão atual da transferência.", example = "0") @RequestParam int version) {
        return ResponseEntity.ok(toResponse(service.aceitarTransferencia(transferenciaId, version)));
    }

    @PatchMapping("/{transferenciaId}/recusar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Recusar recebimento da transferência",
            description = "Altera a situação de uma transferência `EM_TRANSITO` para `RECUSADA`. Exige `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Transferência recusada."),
            @ApiResponse(responseCode = "404", description = "Transferência não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Transferência não está `EM_TRANSITO`.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<TransferenciaResponse> recusar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Parameter(description = "ID da transferência.", example = "1") @PathVariable Long transferenciaId,
            @Parameter(description = "Versão atual da transferência.", example = "0") @RequestParam int version) {
        return ResponseEntity.ok(toResponse(service.recusarTransferencia(transferenciaId, version)));
    }

    private String resolveUsuarioId(Authentication auth) {
        return auth != null ? auth.getPrincipal().toString() : null;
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
        r.add(linkTo(methodOn(TransferenciaController.class).historico(t.getBemId(), 0, 20, null)).withRel("historico"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(t.getBemId())).withRel("bem"));
        return r;
    }

    @Schema(name = "TransferirRequest", description = "Dados para movimentação de um bem para novo local.")
    record TransferirRequest(
            @Schema(description = "ID do local físico de destino (deve ser diferente do local atual).", example = "2")
            @NotNull @Positive Long localDestinoId,
            @Schema(description = "Latitude do destino (WGS 84, opcional).", example = "-15.598900")
            @DecimalMin("-90.0") @DecimalMax("90.0") Double latitudeDestino,
            @Schema(description = "Longitude do destino (WGS 84, opcional).", example = "-56.094900")
            @DecimalMin("-180.0") @DecimalMax("180.0") Double longitudeDestino,
            @Schema(description = "Data da transferência (ISO-8601). Se omitida, usa a data atual.", example = "2025-05-10")
            LocalDate data) {}

    @Schema(name = "TransferenciaResponse", description = "Representação HATEOAS de uma transferência patrimonial.")
    static class TransferenciaResponse extends RepresentationModel<TransferenciaResponse> {
        @Schema(description = "ID da transferência.", example = "1") public final Long id;
        @Schema(description = "Número de tombamento do bem.", example = "PAT-2025-0001") public final String bemId;
        @Schema(description = "Situação da transferência.", example = "EM_TRANSITO", allowableValues = {"EM_TRANSITO", "RECEBIDA", "RECUSADA"}) public final String situacao;
        @Schema(description = "Motivo da movimentação.") public final String motivo;
        @Schema(description = "ID do local de origem.", example = "1") public final Long localOrigemId;
        @Schema(description = "ID do local de destino.", example = "2") public final Long localDestinoId;
        @Schema(description = "Latitude de origem (WGS 84).", example = "-15.601411") public final Double latOrigem;
        @Schema(description = "Longitude de origem (WGS 84).", example = "-56.097892") public final Double lonOrigem;
        @Schema(description = "Latitude de destino (WGS 84).", example = "-15.598900") public final Double latDestino;
        @Schema(description = "Longitude de destino (WGS 84).", example = "-56.094900") public final Double lonDestino;
        @Schema(description = "Data da movimentação.", example = "2025-05-10") public final LocalDate data;
        @Schema(description = "UUID do operador autenticado que executou a transferência.") public final String usuarioId;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        TransferenciaResponse(Long id, String bemId, Long localOrigemId, Long localDestinoId,
                               Double latOrigem, Double lonOrigem, Double latDestino, Double lonDestino,
                               LocalDate data, String usuarioId, String situacao, String motivo, int version) {
            this.id = id; this.bemId = bemId;
            this.localOrigemId = localOrigemId; this.localDestinoId = localDestinoId;
            this.latOrigem = latOrigem; this.lonOrigem = lonOrigem;
            this.latDestino = latDestino; this.lonDestino = lonDestino;
            this.data = data; this.usuarioId = usuarioId;
            this.situacao = situacao; this.motivo = motivo; this.version = version;
        }
    }
}

