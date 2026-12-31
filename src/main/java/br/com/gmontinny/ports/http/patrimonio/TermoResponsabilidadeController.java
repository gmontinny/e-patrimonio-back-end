package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.TermoResponsabilidadeService;
import br.com.gmontinny.domain.patrimonio.TermoResponsabilidade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Patrimônio — Termos de Responsabilidade", description = "Controle da guarda patrimonial: vinculação do bem a um servidor guardião (`VIGENTE` → `ENCERRADO`) com histórico completo.")
public class TermoResponsabilidadeController {

    private final TermoResponsabilidadeService service;

    public TermoResponsabilidadeController(TermoResponsabilidadeService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar histórico de termos de responsabilidade",
            description = "Lista todos os termos (vigente e encerrados) emitidos para o bem informado. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Histórico de termos retornado com sucesso.")
    ResponseEntity<CollectionModel<TermoResponse>> historico(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId) {
        var items = service.historicoTermos(bemId).stream().map(t -> toResponse(t, bemId)).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(TermoResponsabilidadeController.class).historico(bemId)).withSelfRel()));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Emitir termo de responsabilidade",
            description = "Vincula o bem a um servidor guardião emitindo um termo `VIGENTE`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Termo emitido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Bem já possui termo vigente ou dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<TermoResponse> emitir(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Valid @RequestBody EmitirRequest req) {
        var termo = service.emitirTermo(bemId, req.guardiaoUserId(),
                req.dataEmissao() != null ? req.dataEmissao() : LocalDate.now());
        return ResponseEntity.ok(toResponse(termo, bemId));
    }

    @PatchMapping("/vigente/encerrar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Encerrar termo de responsabilidade vigente",
            description = "Encerra o termo `VIGENTE` do bem registrando a data de encerramento. Exige `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Termo encerrado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Nenhum termo vigente encontrado para o bem.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Data de encerramento inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<TermoResponse> encerrar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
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

    @Schema(name = "TermoEmitirRequest", description = "Dados para emissão de termo de responsabilidade.")
    record EmitirRequest(
            @Schema(description = "UUID do servidor guardião responsável pelo bem.", example = "550e8400-e29b-41d4-a716-446655440000")
            @NotBlank String guardiaoUserId,
            @Schema(description = "Data de emissão do termo (ISO-8601). Se omitida, usa a data atual.", example = "2025-05-01")
            LocalDate dataEmissao) {}

    @Schema(name = "TermoEncerrarRequest", description = "Dados para encerramento de termo vigente.")
    record EncerrarRequest(
            @Schema(description = "Data de encerramento da guarda (ISO-8601).", example = "2025-11-30")
            @NotNull LocalDate dataEncerramento,
            @Schema(description = "Versão atual do registro.", example = "0")
            @NotNull Integer version) {}

    @Schema(name = "TermoResponse", description = "Representação HATEOAS de um termo de responsabilidade.")
    static class TermoResponse extends RepresentationModel<TermoResponse> {
        @Schema(description = "ID do termo.", example = "1") public final Long id;
        @Schema(description = "Número de tombamento do bem.", example = "PAT-2025-0001") public final String bemId;
        @Schema(description = "UUID do servidor guardião.", example = "550e8400-e29b-41d4-a716-446655440000") public final String guardiaoUserId;
        @Schema(description = "Situação do termo.", example = "VIGENTE", allowableValues = {"VIGENTE", "ENCERRADO"}) public final String situacao;
        @Schema(description = "Data de emissão.", example = "2025-05-01") public final LocalDate dataEmissao;
        @Schema(description = "Data de encerramento (se encerrado).", example = "2025-11-30") public final LocalDate dataEncerramento;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        TermoResponse(Long id, String bemId, String guardiaoUserId,
                      LocalDate dataEmissao, String situacao,
                      LocalDate dataEncerramento, int version) {
            this.id = id; this.bemId = bemId; this.guardiaoUserId = guardiaoUserId;
            this.dataEmissao = dataEmissao; this.situacao = situacao;
            this.dataEncerramento = dataEncerramento; this.version = version;
        }
    }
}

