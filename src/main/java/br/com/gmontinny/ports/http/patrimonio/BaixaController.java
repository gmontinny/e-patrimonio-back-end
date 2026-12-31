package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.MovimentacaoService;
import br.com.gmontinny.domain.patrimonio.Baixa;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Patrimônio — Baixas", description = "Formalização de saída definitiva de bens patrimoniais com registro de modalidade, processo administrativo, laudo/ata e valor contábil baixado (unicidade por bem).")
public class BaixaController {

    private final MovimentacaoService service;

    public BaixaController(MovimentacaoService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar baixa do bem",
            description = "Retorna os detalhes da baixa formal registrada para o bem informado. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Registro de baixa encontrado."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado ou ainda não possui baixa.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<BaixaResponse> consultar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId) {
        return ResponseEntity.ok(toResponse(service.findBaixaByBem(bemId)));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Executar baixa formal do bem",
            description = "Registra a baixa definitiva de um bem ativo. Impede baixa duplicada (`409`/`422`), captura data/hora automaticamente e extrai o `usuarioId` do token JWT. Operação auditada no MongoDB. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Baixa registrada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Bem já possui baixa registrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Modalidade inválida ou bem já baixado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<BaixaResponse> baixar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Valid @RequestBody(required = false) BaixarRequest req,
            Authentication auth) {
        String usuarioId = resolveUsuarioId(auth);
        Baixa.Modalidade modalidade = (req != null && req.modalidade() != null)
                ? Baixa.Modalidade.valueOf(req.modalidade()) : null;
        var baixa = service.baixarBem(bemId, usuarioId, modalidade,
                req != null ? req.processoAdministrativo() : null,
                req != null ? req.laudoAta() : null,
                req != null ? req.valorContabilBaixado() : null);
        return ResponseEntity.ok(toResponse(baixa));
    }

    private String resolveUsuarioId(Authentication auth) {
        return auth != null ? auth.getPrincipal().toString() : null;
    }

    @Schema(name = "BaixarRequest", description = "Dados formais da baixa patrimonial (corpo opcional para baixas simples).")
    record BaixarRequest(
            @Schema(description = "Modalidade legal da baixa.", example = "DOACAO",
                    allowableValues = {"ALIENACAO_LEILAO", "DOACAO", "PERMUTA", "INUTILIZACAO", "EXTRAVIO_FURTO", "SINISTRO", "TRANSFERENCIA_EXTERNA"})
            String modalidade,
            @Schema(description = "Número do processo administrativo que autorizou a baixa.", example = "PROC-2025/00412")
            String processoAdministrativo,
            @Schema(description = "Referência do laudo técnico ou ata da comissão de desfazimento.", example = "Ata Comissão Desfazimento nº 07/2025")
            String laudoAta,
            @Schema(description = "Valor contábil líquido baixado (em reais).", example = "450.00")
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

    @Schema(name = "BaixaResponse", description = "Representação HATEOAS da baixa formal de um bem.")
    static class BaixaResponse extends RepresentationModel<BaixaResponse> {
        @Schema(description = "ID do registro de baixa.", example = "1") public final Long id;
        @Schema(description = "Número de tombamento do bem.", example = "PAT-2025-0001") public final String bemId;
        @Schema(description = "Modalidade da baixa.", example = "DOACAO",
                allowableValues = {"ALIENACAO_LEILAO", "DOACAO", "PERMUTA", "INUTILIZACAO", "EXTRAVIO_FURTO", "SINISTRO", "TRANSFERENCIA_EXTERNA"})
        public final String modalidade;
        @Schema(description = "Processo administrativo.", example = "PROC-2025/00412") public final String processoAdministrativo;
        @Schema(description = "Laudo ou ata da comissão.", example = "Ata Comissão Desfazimento nº 07/2025") public final String laudoAta;
        @Schema(description = "Data da baixa.", example = "2025-06-20") public final LocalDate data;
        @Schema(description = "Hora da baixa.", example = "14:35:00") public final LocalTime hora;
        @Schema(description = "UUID do operador autenticado que realizou a baixa.") public final String usuarioId;
        @Schema(description = "Valor contábil baixado.", example = "450.00") public final BigDecimal valorContabilBaixado;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        BaixaResponse(Long id, String bemId, LocalDate data, LocalTime hora,
                      String usuarioId, String modalidade, String processoAdministrativo,
                      String laudoAta, BigDecimal valorContabilBaixado, int version) {
            this.id = id; this.bemId = bemId; this.data = data;
            this.hora = hora; this.usuarioId = usuarioId; this.modalidade = modalidade;
            this.processoAdministrativo = processoAdministrativo; this.laudoAta = laudoAta;
            this.valorContabilBaixado = valorContabilBaixado; this.version = version;
        }
    }
}

