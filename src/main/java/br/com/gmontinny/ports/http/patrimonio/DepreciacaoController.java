package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{bemId}/depreciacao")
public class DepreciacaoController {

    private final PatrimonioService service;

    public DepreciacaoController(PatrimonioService service) { this.service = service; }

    @GetMapping("/parametros")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<ParametroResponse> consultarParametros(@PathVariable String bemId) {
        return ResponseEntity.ok(toParamResponse(service.findParametroDepreciacao(bemId), bemId));
    }

    @PutMapping("/parametros")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<ParametroResponse> configurar(@PathVariable String bemId,
                                                  @Valid @RequestBody ParametroRequest req) {
        var p = service.configurarDepreciacao(bemId, req.valorAquisicao(), req.valorResidual(),
                req.vidaUtilMeses(), YearMonth.parse(req.inicioDepreciacao()));
        return ResponseEntity.ok(toParamResponse(p, bemId));
    }

    @PostMapping("/apurar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<LancamentoResponse> apurar(@PathVariable String bemId,
                                               @Valid @RequestBody ApurarRequest req) {
        var l = service.apurarDepreciacao(bemId, YearMonth.parse(req.competencia()));
        return ResponseEntity.ok(toLancamentoResponse(l, bemId));
    }

    @GetMapping("/historico")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<LancamentoResponse>> historico(@PathVariable String bemId) {
        var items = service.historicoDepreciacao(bemId).stream()
                .map(l -> toLancamentoResponse(l, bemId)).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(DepreciacaoController.class).historico(bemId)).withSelfRel()));
    }

    @GetMapping("/simulacao")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<LancamentoResponse>> simular(@PathVariable String bemId) {
        var items = service.simularDepreciacao(bemId).stream()
                .map(l -> toLancamentoResponse(l, bemId)).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(DepreciacaoController.class).simular(bemId)).withSelfRel()));
    }

    private ParametroResponse toParamResponse(ParametroDepreciacao p, String bemId) {
        var r = new ParametroResponse(p.getBemId(), p.getValorAquisicao(), p.getValorResidual(),
                p.getVidaUtilMeses(), p.getInicioDepreciacao().toString(),
                p.taxaMensal(), p.getVersion());
        r.add(linkTo(methodOn(DepreciacaoController.class).consultarParametros(bemId)).withSelfRel());
        r.add(linkTo(methodOn(DepreciacaoController.class).historico(bemId)).withRel("historico"));
        r.add(linkTo(methodOn(DepreciacaoController.class).simular(bemId)).withRel("simulacao"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(bemId)).withRel("bem"));
        return r;
    }

    private LancamentoResponse toLancamentoResponse(LancamentoDepreciacao l, String bemId) {
        var r = new LancamentoResponse(l.getId(), l.getBemId(), l.getCompetencia().toString(),
                l.getValorDepreciadoPeriodo(), l.getDepreciacaoAcumulada(),
                l.getValorContabilLiquido(), l.getVersion());
        r.add(linkTo(methodOn(DepreciacaoController.class).historico(bemId)).withRel("historico"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(bemId)).withRel("bem"));
        return r;
    }

    record ParametroRequest(
            @NotNull @Positive BigDecimal valorAquisicao,
            @NotNull BigDecimal valorResidual,
            @NotNull @Positive Integer vidaUtilMeses,
            @NotNull String inicioDepreciacao) {}

    record ApurarRequest(@NotNull String competencia) {}

    static class ParametroResponse extends RepresentationModel<ParametroResponse> {
        public final String bemId, inicioDepreciacao;
        public final BigDecimal valorAquisicao, valorResidual, taxaMensal;
        public final int vidaUtilMeses, version;

        ParametroResponse(String bemId, BigDecimal valorAquisicao, BigDecimal valorResidual,
                          int vidaUtilMeses, String inicioDepreciacao, BigDecimal taxaMensal, int version) {
            this.bemId = bemId; this.valorAquisicao = valorAquisicao;
            this.valorResidual = valorResidual; this.vidaUtilMeses = vidaUtilMeses;
            this.inicioDepreciacao = inicioDepreciacao; this.taxaMensal = taxaMensal;
            this.version = version;
        }
    }

    static class LancamentoResponse extends RepresentationModel<LancamentoResponse> {
        public final Long id;
        public final String bemId, competencia;
        public final BigDecimal valorDepreciadoPeriodo, depreciacaoAcumulada, valorContabilLiquido;
        public final int version;

        LancamentoResponse(Long id, String bemId, String competencia,
                           BigDecimal valorDepreciadoPeriodo, BigDecimal depreciacaoAcumulada,
                           BigDecimal valorContabilLiquido, int version) {
            this.id = id; this.bemId = bemId; this.competencia = competencia;
            this.valorDepreciadoPeriodo = valorDepreciadoPeriodo;
            this.depreciacaoAcumulada = depreciacaoAcumulada;
            this.valorContabilLiquido = valorContabilLiquido; this.version = version;
        }
    }
}
