package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.DepreciacaoLoteService;
import br.com.gmontinny.domain.patrimonio.TabelaDepreciacaoPadrao;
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
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/depreciacao")
@Tag(name = "Patrimônio — Depreciação em Lote e Tabelas Padrão",
        description = "Apuração mensal em lote por Unidade Gestora (com trava distribuída no Redis e idempotência) e gestão da tabela parametrizável de vida útil/valor residual por Ente + Conta PCASP.")
public class DepreciacaoLoteController {

    private final DepreciacaoLoteService service;

    public DepreciacaoLoteController(DepreciacaoLoteService service) {
        this.service = service;
    }

    @PostMapping("/lote")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Apurar depreciação em lote por Unidade Gestora",
            description = "Executa a apuração mensal de todos os bens elegíveis de uma UG (com filtro opcional por Secretaria), utilizando trava distribuída no Redis para evitar execução concorrente duplicada e registrando auditoria no MongoDB. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Apuração em lote concluída com resumo detalhado."),
            @ApiResponse(responseCode = "404", description = "Unidade Gestora não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Competência inválida ou lote já em execução para a UG/competência.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<ResumoLoteResponse> apurarLote(@Valid @RequestBody ApurarLoteRequest req) {
        var r = service.apurarLote(req.unidadeGestoraId(), YearMonth.parse(req.competencia()), req.secretariaId());
        var resp = new ResumoLoteResponse(
                r.unidadeGestoraId(), r.competencia(), r.secretariaId(),
                r.totalElegiveis(), r.apurados(), r.jaApurados(),
                r.ignoradosNaoDepreciaveis(), r.ignoradosBaixados(),
                r.semParametro(), r.valorTotalDepreciado());
        resp.add(linkTo(methodOn(DepreciacaoLoteController.class).listarTabelasPadrao(null)).withRel("tabelas-padrao"));
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/tabelas-padrao")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar parâmetros padrão de depreciação por Ente/PCASP",
            description = "Lista a tabela parametrizável de vida útil e percentual residual por Ente e Conta PCASP. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista retornada com sucesso.")
    public ResponseEntity<CollectionModel<TabelaPadraoResponse>> listarTabelasPadrao(
            @Parameter(description = "Filtrar por ID do Ente.") @RequestParam(required = false) Long enteId) {
        var items = service.listarTabelasPadrao(enteId).stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(DepreciacaoLoteController.class).listarTabelasPadrao(enteId)).withSelfRel()));
    }

    @PutMapping("/tabelas-padrao")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Configurar parâmetro padrão por Ente + Conta PCASP",
            description = "Cria ou atualiza a regra padrão de depreciação (vida útil, percentual residual e flag depreciável) para uma conta PCASP do Ente. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Parâmetro padrão salvo com sucesso."),
            @ApiResponse(responseCode = "404", description = "Ente não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<TabelaPadraoResponse> salvarTabelaPadrao(@Valid @RequestBody TabelaPadraoRequest req) {
        var salvo = service.salvarTabelaPadrao(
                req.enteId(), req.contaPcasp(), req.vidaUtilMeses(),
                req.percentualResidual(), req.depreciavel() == null || req.depreciavel());
        return ResponseEntity.ok(toResponse(salvo));
    }

    private TabelaPadraoResponse toResponse(TabelaDepreciacaoPadrao t) {
        var r = new TabelaPadraoResponse(t.getId(), t.getEnteId(), t.getContaPcasp(),
                t.getVidaUtilMeses(), t.getPercentualResidual(), t.isDepreciavel(), t.getVersion());
        r.add(linkTo(methodOn(DepreciacaoLoteController.class).listarTabelasPadrao(t.getEnteId())).withRel("tabelas-padrao"));
        return r;
    }

    @Schema(name = "ApurarLoteRequest", description = "Parâmetros para execução da apuração de depreciação em lote.")
    public record ApurarLoteRequest(
            @Schema(description = "ID da Unidade Gestora.", example = "1") @NotNull @Positive Long unidadeGestoraId,
            @Schema(description = "Competência no formato YYYY-MM.", example = "2026-04") @NotBlank String competencia,
            @Schema(description = "ID da Secretaria (opcional, para filtrar o lote).") Long secretariaId) {}

    @Schema(name = "TabelaDepreciacaoPadraoRequest", description = "Configuração padrão de depreciação por Ente + Conta PCASP.")
    public record TabelaPadraoRequest(
            @Schema(description = "ID do Ente.", example = "1") @NotNull @Positive Long enteId,
            @Schema(description = "Conta contábil PCASP.", example = "1.2.3.1.1.01.02") @NotBlank String contaPcasp,
            @Schema(description = "Vida útil padrão em meses (ex.: 60 = 5 anos).", example = "60") @NotNull @Positive Integer vidaUtilMeses,
            @Schema(description = "Percentual residual padrão (0 a 99.99).", example = "10.00") @NotNull BigDecimal percentualResidual,
            @Schema(description = "Indica se bens nesta conta são depreciáveis.", example = "true") Boolean depreciavel) {}

    @Schema(name = "ResumoDepreciacaoLoteResponse", description = "Resumo operacional e contábil da apuração em lote.")
    public static class ResumoLoteResponse extends RepresentationModel<ResumoLoteResponse> {
        public final Long unidadeGestoraId;
        public final String competencia;
        public final Long secretariaId;
        public final int totalElegiveis;
        public final int apurados;
        public final int jaApurados;
        public final int ignoradosNaoDepreciaveis;
        public final int ignoradosBaixados;
        public final int semParametro;
        public final BigDecimal valorTotalDepreciado;

        public ResumoLoteResponse(Long unidadeGestoraId, String competencia, Long secretariaId,
                                  int totalElegiveis, int apurados, int jaApurados,
                                  int ignoradosNaoDepreciaveis, int ignoradosBaixados,
                                  int semParametro, BigDecimal valorTotalDepreciado) {
            this.unidadeGestoraId = unidadeGestoraId;
            this.competencia = competencia;
            this.secretariaId = secretariaId;
            this.totalElegiveis = totalElegiveis;
            this.apurados = apurados;
            this.jaApurados = jaApurados;
            this.ignoradosNaoDepreciaveis = ignoradosNaoDepreciaveis;
            this.ignoradosBaixados = ignoradosBaixados;
            this.semParametro = semParametro;
            this.valorTotalDepreciado = valorTotalDepreciado;
        }
    }

    @Schema(name = "TabelaDepreciacaoPadraoResponse", description = "Representação HATEOAS de uma regra padrão de depreciação.")
    public static class TabelaPadraoResponse extends RepresentationModel<TabelaPadraoResponse> {
        public final Long id;
        public final Long enteId;
        public final String contaPcasp;
        public final int vidaUtilMeses;
        public final BigDecimal percentualResidual;
        public final boolean depreciavel;
        public final int version;

        public TabelaPadraoResponse(Long id, Long enteId, String contaPcasp, int vidaUtilMeses,
                                    BigDecimal percentualResidual, boolean depreciavel, int version) {
            this.id = id; this.enteId = enteId; this.contaPcasp = contaPcasp;
            this.vidaUtilMeses = vidaUtilMeses; this.percentualResidual = percentualResidual;
            this.depreciavel = depreciavel; this.version = version;
        }
    }
}
