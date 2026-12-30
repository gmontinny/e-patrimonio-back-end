package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.AjusteValorContabilService;
import br.com.gmontinny.domain.patrimonio.AjusteValorContabil;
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
import jakarta.validation.constraints.Size;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{bemId}/ajustes-valor")
@Tag(name = "Patrimônio — Reavaliação e Impairment (NBC TSP 07)",
        description = "Registro de eventos contábeis prospectivos de Reavaliação, Redução ao Valor Recuperável (Impairment) e Reversão de Impairment sem alterar lançamentos de depreciação passados.")
public class AjusteValorController {

    private final AjusteValorContabilService service;

    public AjusteValorController(AjusteValorContabilService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar histórico de reavaliações e impairments do bem",
            description = "Retorna cronologicamente todos os ajustes de valor contábil registrados para o bem. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Histórico retornado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<CollectionModel<AjusteResponse>> listar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId) {
        var items = service.listarAjustes(bemId).stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(AjusteValorController.class).listar(bemId)).withSelfRel(),
                linkTo(methodOn(BemPatrimonialController.class).buscar(bemId)).withRel("bem"),
                linkTo(methodOn(BemMidiaController.class).listarAnexos(bemId)).withRel("anexos")));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Registrar reavaliação, impairment ou reversão (recálculo prospectivo)",
            description = "Registra ajuste contábil conforme NBC TSP 07 sem alterar lançamentos passados, atualizando prospectivamente a base depreciável/vida útil para competências futuras. Bloqueado para bens baixados (`422`). Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ajuste de valor registrado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do histórico de ajustes.", schema = @Schema(type = "string"))),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Regra contábil violada (ex.: IMPAIRMENT sem redução de valor ou bem baixado).", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<AjusteResponse> registrar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Valid @RequestBody RegistrarAjusteRequest req,
            Authentication auth) {
        AjusteValorContabil.Tipo tipo = AjusteValorContabil.Tipo.valueOf(req.tipo().trim().toUpperCase());
        String usuarioId = auth != null && auth.getPrincipal() != null ? auth.getPrincipal().toString() : "system";
        var salvo = service.registrarAjuste(
                bemId, tipo, req.dataEvento(), req.valorNovo(),
                req.novaVidaUtilMeses(), req.novoValorResidual(),
                req.processoAdministrativo(), req.laudoAvaliacao(),
                req.responsavelTecnico(), usuarioId);
        var uri = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(uri).body(toResponse(salvo));
    }

    private AjusteResponse toResponse(AjusteValorContabil a) {
        var r = new AjusteResponse(
                a.getId(), a.getBemId(), a.getTipo().name(), a.getDataEvento(),
                a.getValorContabilAnterior(), a.getValorNovo(), a.getDiferenca(),
                a.getNovaVidaUtilMeses(), a.getNovoValorResidual(),
                a.getProcessoAdministrativo(), a.getLaudoAvaliacao(),
                a.getResponsavelTecnico(), a.getUsuarioId(), a.getCriadoEm(), a.getVersion());
        r.add(linkTo(methodOn(AjusteValorController.class).listar(a.getBemId())).withRel("ajustes"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(a.getBemId())).withRel("bem"));
        r.add(linkTo(methodOn(BemMidiaController.class).listarAnexos(a.getBemId())).withRel("anexos"));
        return r;
    }

    @Schema(name = "RegistrarAjusteValorRequest", description = "Dados do laudo de Reavaliação, Impairment ou Reversão de Impairment.")
    public record RegistrarAjusteRequest(
            @Schema(description = "Tipo do evento contábil.", example = "REAVALIACAO",
                    allowableValues = {"REAVALIACAO", "IMPAIRMENT", "REVERSAO_IMPAIRMENT"})
            @NotBlank String tipo,
            @Schema(description = "Data do evento/laudo (YYYY-MM-DD).", example = "2026-04-01")
            @NotNull LocalDate dataEvento,
            @Schema(description = "Novo valor contábil líquido apurado no laudo.", example = "15000.00")
            @NotNull BigDecimal valorNovo,
            @Schema(description = "Nova vida útil remanescente em meses (opcional).", example = "48")
            @Positive Integer novaVidaUtilMeses,
            @Schema(description = "Novo valor residual (opcional).", example = "2500.00")
            BigDecimal novoValorResidual,
            @Schema(description = "Processo administrativo que respalda o ajuste.", example = "PROC-2026/01820")
            @NotBlank @Size(max = 100) String processoAdministrativo,
            @Schema(description = "Identificação do laudo técnico de avaliação.", example = "Laudo Engenharia nº 045/2026")
            @NotBlank @Size(max = 255) String laudoAvaliacao,
            @Schema(description = "Nome e registro (CREA/CAU/CRC) do responsável técnico.", example = "Eng. Carlos Mendes — CREA-MT 12345")
            @NotBlank @Size(max = 150) String responsavelTecnico) {}

    @Schema(name = "AjusteValorContabilResponse", description = "Representação HATEOAS de um ajuste de valor contábil (NBC TSP 07).")
    public static class AjusteResponse extends RepresentationModel<AjusteResponse> {
        public final Long id;
        public final String bemId;
        public final String tipo;
        public final LocalDate dataEvento;
        public final BigDecimal valorContabilAnterior;
        public final BigDecimal valorNovo;
        public final BigDecimal diferenca;
        public final Integer novaVidaUtilMeses;
        public final BigDecimal novoValorResidual;
        public final String processoAdministrativo;
        public final String laudoAvaliacao;
        public final String responsavelTecnico;
        public final String usuarioId;
        public final Instant criadoEm;
        public final int version;

        public AjusteResponse(Long id, String bemId, String tipo, LocalDate dataEvento,
                              BigDecimal valorContabilAnterior, BigDecimal valorNovo, BigDecimal diferenca,
                              Integer novaVidaUtilMeses, BigDecimal novoValorResidual,
                              String processoAdministrativo, String laudoAvaliacao,
                              String responsavelTecnico, String usuarioId, Instant criadoEm, int version) {
            this.id = id; this.bemId = bemId; this.tipo = tipo; this.dataEvento = dataEvento;
            this.valorContabilAnterior = valorContabilAnterior; this.valorNovo = valorNovo;
            this.diferenca = diferenca; this.novaVidaUtilMeses = novaVidaUtilMeses;
            this.novoValorResidual = novoValorResidual; this.processoAdministrativo = processoAdministrativo;
            this.laudoAvaliacao = laudoAvaliacao; this.responsavelTecnico = responsavelTecnico;
            this.usuarioId = usuarioId; this.criadoEm = criadoEm; this.version = version;
        }
    }
}
