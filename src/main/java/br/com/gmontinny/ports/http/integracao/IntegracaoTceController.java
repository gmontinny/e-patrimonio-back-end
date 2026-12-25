package br.com.gmontinny.ports.http.integracao;

import br.com.gmontinny.application.integracao.IntegracaoTceService;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.infrastructure.integracao.TceExporterRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/integracao/tce")
public class IntegracaoTceController {

    private final IntegracaoTceService service;

    public IntegracaoTceController(IntegracaoTceService service) {
        this.service = service;
    }

    @GetMapping("/layouts")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<CollectionModel<LayoutResponse>> listarLayouts() {
        var items = service.listarLayouts().stream().map(this::toLayoutResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(IntegracaoTceController.class).listarLayouts()).withSelfRel()));
    }

    @PostMapping("/remessas/pre-validar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<List<CriticaResponse>> preValidar(@Valid @RequestBody GerarRemessaRequest req) {
        var criticas = service.preValidar(
                req.enteId(), req.unidadeGestoraId(),
                req.tceCodigo(), req.layoutVersao(),
                req.competencia(), RemessaTce.TipoCarga.valueOf(req.tipoCarga()));
        return ResponseEntity.ok(criticas.stream()
                .map(c -> new CriticaResponse(c.getSeveridade().name(), c.getMensagem(),
                        c.getCampo(), c.getLinkCorrecao()))
                .toList());
    }

    @PostMapping("/remessas")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    ResponseEntity<RemessaResponse> gerarRemessa(@Valid @RequestBody GerarRemessaRequest req) {
        var remessa = service.gerarRemessa(
                req.enteId(), req.unidadeGestoraId(),
                req.tceCodigo(), req.layoutVersao(),
                req.competencia(), RemessaTce.TipoCarga.valueOf(req.tipoCarga()));
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(remessa.getId()).toUri();
        return ResponseEntity.created(uri).body(toRemessaResponse(remessa));
    }

    @GetMapping("/remessas/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<RemessaResponse> buscarRemessa(@PathVariable Long id) {
        return ResponseEntity.ok(toRemessaResponse(service.findRemessa(id)));
    }

    @GetMapping("/remessas/{id}/arquivo")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    ResponseEntity<byte[]> downloadArquivo(@PathVariable Long id) {
        var remessa = service.findRemessa(id);
        byte[] conteudo = remessa.getConteudoArquivo();
        if (conteudo == null || conteudo.length == 0) {
            return ResponseEntity.noContent().build();
        }
        String nomeArquivo = remessa.getNomeArquivo() != null ? remessa.getNomeArquivo() : "remessa_" + id;
        String contentType = remessa.getContentType() != null ? remessa.getContentType() : "application/octet-stream";
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(nomeArquivo).build());
        return ResponseEntity.ok().headers(headers).body(conteudo);
    }

    @PatchMapping("/remessas/{id}/protocolo")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    ResponseEntity<RemessaResponse> registrarProtocolo(@PathVariable Long id,
                                                        @Valid @RequestBody ProtocoloRequest req) {
        return ResponseEntity.ok(toRemessaResponse(
                service.registrarProtocolo(id, req.protocolo(), req.version())));
    }

    // --- mapeamento ---

    private LayoutResponse toLayoutResponse(TceExporterRegistry.LayoutDisponivel l) {
        var r = new LayoutResponse(l.tceCodigo(), l.layoutVersao());
        r.add(linkTo(methodOn(IntegracaoTceController.class).listarLayouts()).withRel("layouts"));
        return r;
    }

    private RemessaResponse toRemessaResponse(RemessaTce r) {
        var resp = new RemessaResponse(r.getId(), r.getEnteId(), r.getUnidadeGestoraId(),
                r.getTceCodigo(), r.getLayoutVersao(), r.getCompetencia(),
                r.getTipoCarga().name(), r.getStatus().name(),
                r.getGeradoEm(), r.getHashSha256(), r.getProtocolo(), r.getVersion());
        resp.add(linkTo(methodOn(IntegracaoTceController.class).buscarRemessa(r.getId())).withSelfRel());
        resp.add(linkTo(methodOn(IntegracaoTceController.class).listarLayouts()).withRel("layouts"));
        return resp;
    }

    // --- DTOs ---

    record GerarRemessaRequest(
            @NotNull @Positive Long enteId,
            @NotNull @Positive Long unidadeGestoraId,
            @NotBlank String tceCodigo,
            @NotBlank String layoutVersao,
            @NotBlank String competencia,
            @NotBlank String tipoCarga) {}

    record ProtocoloRequest(
            @NotBlank String protocolo,
            @NotNull Integer version) {}

    record CriticaResponse(String severidade, String mensagem, String campo, String linkCorrecao) {}

    static class LayoutResponse extends RepresentationModel<LayoutResponse> {
        public final String tceCodigo, layoutVersao;
        LayoutResponse(String tceCodigo, String layoutVersao) {
            this.tceCodigo = tceCodigo;
            this.layoutVersao = layoutVersao;
        }
    }

    static class RemessaResponse extends RepresentationModel<RemessaResponse> {
        public final Long id, enteId, unidadeGestoraId;
        public final String tceCodigo, layoutVersao, competencia, tipoCarga, status;
        public final LocalDateTime geradoEm;
        public final String hashSha256, protocolo;
        public final int version;

        RemessaResponse(Long id, Long enteId, Long unidadeGestoraId,
                        String tceCodigo, String layoutVersao, String competencia,
                        String tipoCarga, String status, LocalDateTime geradoEm,
                        String hashSha256, String protocolo, int version) {
            this.id = id; this.enteId = enteId; this.unidadeGestoraId = unidadeGestoraId;
            this.tceCodigo = tceCodigo; this.layoutVersao = layoutVersao;
            this.competencia = competencia; this.tipoCarga = tipoCarga; this.status = status;
            this.geradoEm = geradoEm; this.hashSha256 = hashSha256;
            this.protocolo = protocolo; this.version = version;
        }
    }
}
