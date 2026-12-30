package br.com.gmontinny.application.relatorio;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.application.relatorio.RelatorioDtos.*;
import br.com.gmontinny.application.storage.ArquivoStoragePort;
import br.com.gmontinny.domain.catalogo.*;
import br.com.gmontinny.domain.patrimonio.*;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RelatorioService {

    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DateTimeFormatter ARQUIVO_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final PatrimonioStore patrimonioStore;
    private final CatalogoStore catalogoStore;
    private final IdentityStore identityStore;
    private final RelatorioRendererPort renderer;
    private final ArquivoStoragePort storage;

    public RelatorioService(PatrimonioStore patrimonioStore,
                            CatalogoStore catalogoStore,
                            IdentityStore identityStore,
                            RelatorioRendererPort renderer,
                            ArquivoStoragePort storage) {
        this.patrimonioStore = patrimonioStore;
        this.catalogoStore = catalogoStore;
        this.identityStore = identityStore;
        this.renderer = renderer;
        this.storage = storage;
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarPatrimonio(String tipo, Long unidadeGestoraId, Long secretariaId,
                                           Long setorId, Long localId, String situacao,
                                           String contaPcasp, FormatoRelatorio formato, String usuarioId) {
        String tipoNorm = normalizar(tipo);
        if (!Set.of("analitico", "sintetico", "simplificado").contains(tipoNorm)) {
            throw new IllegalArgumentException("Tipo de relatório patrimonial inválido: '" + tipo
                    + "'. Use analitico, sintetico ou simplificado.");
        }

        var ctx = carregarCatalogo();
        Map<String, BigDecimal> valorLiquidoPorBem = carregarValorContabilPorBem();

        List<BemPatrimonial> bens = patrimonioStore.findAllBens().stream()
                .filter(b -> unidadeGestoraId == null || unidadeGestoraId.equals(b.getUnidadeGestoraId()))
                .filter(b -> localId == null || localId.equals(b.getLocalId()))
                .filter(b -> setorId == null || setorId.equals(ctx.setorIdDoLocal(b.getLocalId())))
                .filter(b -> secretariaId == null || secretariaId.equals(ctx.secretariaIdDoLocal(b.getLocalId())))
                .filter(b -> situacao == null || situacao.isBlank() || b.getSituacao().name().equalsIgnoreCase(situacao.trim()))
                .filter(b -> contaPcasp == null || contaPcasp.isBlank() || contaPcasp.trim().equalsIgnoreCase(b.getContaPcasp()))
                .sorted(Comparator.comparing(BemPatrimonial::getId))
                .toList();

        List<String> filtros = new ArrayList<>();
        if (unidadeGestoraId != null) filtros.add("UG=" + unidadeGestoraId);
        if (secretariaId != null) filtros.add("Secretaria=" + ctx.nomeSecretaria(secretariaId));
        if (setorId != null) filtros.add("Setor=" + ctx.nomeSetor(setorId));
        if (localId != null) filtros.add("Local=" + ctx.nomeLocal(localId));
        if (situacao != null && !situacao.isBlank()) filtros.add("Situação=" + situacao.toUpperCase());
        if (contaPcasp != null && !contaPcasp.isBlank()) filtros.add("PCASP=" + contaPcasp);

        String titulo = switch (tipoNorm) {
            case "analitico" -> "Relatório Analítico de Bens Patrimoniais";
            case "sintetico" -> "Relatório Sintético de Bens Patrimoniais";
            default -> "Relatório Simplificado de Bens Patrimoniais";
        };
        String subtitulo = switch (tipoNorm) {
            case "analitico" -> "Detalhamento completo por tombamento, classificação, localização e valor contábil";
            case "sintetico" -> "Consolidação quantitativa e financeira agrupada por Secretaria / Setor";
            default -> "Listagem resumida para conferência rápida em campo";
        };

        Map<String, Object> params = baseParams(titulo, subtitulo, unidadeGestoraId, secretariaId, filtros, usuarioId);
        String template = "patrimonio-" + tipoNorm;

        Collection<?> rows;
        if ("sintetico".equals(tipoNorm)) {
            Map<String, List<BemPatrimonial>> agrupado = bens.stream()
                    .collect(Collectors.groupingBy(
                            b -> ctx.nomeSecretariaDoLocal(b.getLocalId()) + " / " + ctx.nomeSetorDoLocal(b.getLocalId()),
                            TreeMap::new, Collectors.toList()));
            List<PatrimonioSinteticoRow> sint = new ArrayList<>();
            for (var entry : agrupado.entrySet()) {
                int ativos = (int) entry.getValue().stream().filter(b -> !b.isStatusBaixa()).count();
                int baixados = entry.getValue().size() - ativos;
                BigDecimal valor = entry.getValue().stream()
                        .map(b -> valorLiquidoPorBem.getOrDefault(b.getId(), BigDecimal.ZERO))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                sint.add(new PatrimonioSinteticoRow(entry.getKey(), ativos, baixados, entry.getValue().size(), valor));
            }
            rows = sint;
        } else {
            rows = bens.stream().map(b -> new PatrimonioRow(
                    b.getId(),
                    nvl(b.getSerial(), "-"),
                    b.getSituacao().name(),
                    b.isStatusBaixa() ? "BAIXADO" : "ATIVO",
                    nvl(b.getContaPcasp(), "N/I"),
                    ctx.nomeMaterial(b.getMaterialId()),
                    ctx.nomeSubgrupoDoMaterial(b.getMaterialId()),
                    ctx.nomeGrupoDoMaterial(b.getMaterialId()),
                    ctx.nomeMarcaDoModelo(b.getModeloId()),
                    ctx.nomeModelo(b.getModeloId()),
                    ctx.nomeFornecedor(b.getFornecedorId()),
                    ctx.nomeSecretariaDoLocal(b.getLocalId()),
                    ctx.nomeSetorDoLocal(b.getLocalId()),
                    ctx.nomeLocal(b.getLocalId()),
                    b.getEstadoConservacao() != null ? b.getEstadoConservacao().name() : "N/I",
                    valorLiquidoPorBem.getOrDefault(b.getId(), BigDecimal.ZERO),
                    nvl(b.getObservacao(), "")
            )).toList();
        }

        return renderizar(template, params, rows, formato, "patrimonio-" + tipoNorm);
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarTransferencias(String tipo, LocalDate dataInicio, LocalDate dataFim,
                                               String bemId, Long localId, FormatoRelatorio formato,
                                               String usuarioId) {
        String tipoNorm = normalizar(tipo);
        if (!Set.of("analitico", "sintetico").contains(tipoNorm)) {
            throw new IllegalArgumentException("Tipo de relatório de transferências inválido: '" + tipo
                    + "'. Use analitico ou sintetico.");
        }

        var ctx = carregarCatalogo();
        Map<String, BemPatrimonial> bensPorId = patrimonioStore.findAllBens().stream()
                .collect(Collectors.toMap(BemPatrimonial::getId, Function.identity(), (a, b) -> a));
        Map<String, String> usuariosPorId = carregarNomesUsuarios();

        List<Transferencia> lista = patrimonioStore.findAllTransferencias().stream()
                .filter(t -> dataInicio == null || !t.getData().isBefore(dataInicio))
                .filter(t -> dataFim == null || !t.getData().isAfter(dataFim))
                .filter(t -> bemId == null || bemId.isBlank() || bemId.trim().equals(t.getBemId()))
                .filter(t -> localId == null || localId.equals(t.getLocalOrigemId()) || localId.equals(t.getLocalDestinoId()))
                .toList();

        List<String> filtros = new ArrayList<>();
        if (dataInicio != null) filtros.add("De=" + dataInicio.format(DATA_BR));
        if (dataFim != null) filtros.add("Até=" + dataFim.format(DATA_BR));
        if (bemId != null && !bemId.isBlank()) filtros.add("Bem=" + bemId);
        if (localId != null) filtros.add("Local=" + ctx.nomeLocal(localId));

        String titulo = "analitico".equals(tipoNorm)
                ? "Relatório Analítico de Transferências Patrimoniais"
                : "Relatório Sintético de Transferências Patrimoniais";
        String subtitulo = "analitico".equals(tipoNorm)
                ? "Histórico completo de movimentações entre locais físicos e status de aceite"
                : "Totais consolidados por local de destino e situação";

        Map<String, Object> params = baseParams(titulo, subtitulo, null, null, filtros, usuarioId);

        Collection<?> rows;
        if ("sintetico".equals(tipoNorm)) {
            Map<String, List<Transferencia>> agrupado = lista.stream()
                    .collect(Collectors.groupingBy(t -> ctx.nomeLocal(t.getLocalDestinoId()), TreeMap::new, Collectors.toList()));
            List<TransferenciaSinteticoRow> sint = new ArrayList<>();
            for (var e : agrupado.entrySet()) {
                int transito = (int) e.getValue().stream().filter(t -> t.getSituacao() == Transferencia.Situacao.EM_TRANSITO).count();
                int recebidas = (int) e.getValue().stream().filter(t -> t.getSituacao() == Transferencia.Situacao.RECEBIDA).count();
                int recusadas = (int) e.getValue().stream().filter(t -> t.getSituacao() == Transferencia.Situacao.RECUSADA).count();
                sint.add(new TransferenciaSinteticoRow(e.getKey(), transito, recebidas, recusadas, e.getValue().size()));
            }
            rows = sint;
        } else {
            rows = lista.stream().map(t -> {
                BemPatrimonial bem = bensPorId.get(t.getBemId());
                String mat = bem != null ? ctx.nomeMaterial(bem.getMaterialId()) : "-";
                String coords = t.getCoordenadaDestino() != null
                        ? String.format(Locale.US, "%.5f, %.5f", t.getCoordenadaDestino().latitude(), t.getCoordenadaDestino().longitude())
                        : "-";
                return new TransferenciaRow(
                        t.getId(), t.getBemId(), mat,
                        ctx.nomeLocal(t.getLocalOrigemId()),
                        ctx.nomeLocal(t.getLocalDestinoId()),
                        t.getData() != null ? t.getData().format(DATA_BR) : "-",
                        t.getSituacao().name(),
                        nvl(t.getMotivo(), "-"),
                        usuariosPorId.getOrDefault(t.getUsuarioId(), nvl(t.getUsuarioId(), "-")),
                        coords);
            }).toList();
        }

        return renderizar("transferencia-" + tipoNorm, params, rows, formato, "transferencias-" + tipoNorm);
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarTermoTransferencia(Long transferenciaId, FormatoRelatorio formato, String usuarioId) {
        Transferencia t = patrimonioStore.findTransferenciaById(transferenciaId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("Transferência não encontrada: " + transferenciaId));
        var ctx = carregarCatalogo();
        BemPatrimonial bem = patrimonioStore.findBem(t.getBemId()).orElse(null);
        Map<String, String> usuarios = carregarNomesUsuarios();

        String mat = bem != null ? ctx.nomeMaterial(bem.getMaterialId()) : "-";
        String coords = t.getCoordenadaDestino() != null
                ? String.format(Locale.US, "%.5f, %.5f", t.getCoordenadaDestino().latitude(), t.getCoordenadaDestino().longitude())
                : "Não informada";

        var row = new TransferenciaRow(
                t.getId(), t.getBemId(), mat,
                ctx.nomeLocal(t.getLocalOrigemId()),
                ctx.nomeLocal(t.getLocalDestinoId()),
                t.getData() != null ? t.getData().format(DATA_BR) : "-",
                t.getSituacao().name(),
                nvl(t.getMotivo(), "Movimentação patrimonial interna"),
                usuarios.getOrDefault(t.getUsuarioId(), nvl(t.getUsuarioId(), "-")),
                coords);

        Map<String, Object> params = baseParams(
                "Termo de Transferência de Bem Patrimonial",
                "Guia formal de movimentação e aceite entre unidades — Nº " + t.getId(),
                bem != null ? bem.getUnidadeGestoraId() : null,
                ctx.secretariaIdDoLocal(t.getLocalDestinoId()),
                List.of("Transferência #" + t.getId(), "Tombamento=" + t.getBemId()),
                usuarioId);
        params.put("SETOR_ORIGEM", ctx.nomeSetorDoLocal(t.getLocalOrigemId()));
        params.put("SETOR_DESTINO", ctx.nomeSetorDoLocal(t.getLocalDestinoId()));
        params.put("SERIAL_BEM", bem != null ? nvl(bem.getSerial(), "-") : "-");

        return renderizar("termo-transferencia", params, List.of(row), formato, "termo-transferencia-" + transferenciaId);
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarBaixas(String tipo, LocalDate dataInicio, LocalDate dataFim,
                                       String modalidade, FormatoRelatorio formato, String usuarioId) {
        String tipoNorm = normalizar(tipo);
        if (!Set.of("analitico", "sintetico").contains(tipoNorm)) {
            throw new IllegalArgumentException("Tipo de relatório de baixas inválido: '" + tipo
                    + "'. Use analitico ou sintetico.");
        }

        var ctx = carregarCatalogo();
        Map<String, BemPatrimonial> bensPorId = patrimonioStore.findAllBens().stream()
                .collect(Collectors.toMap(BemPatrimonial::getId, Function.identity(), (a, b) -> a));
        Map<String, String> usuarios = carregarNomesUsuarios();

        List<Baixa> baixas = patrimonioStore.findAllBaixas().stream()
                .filter(b -> dataInicio == null || (b.getData() != null && !b.getData().isBefore(dataInicio)))
                .filter(b -> dataFim == null || (b.getData() != null && !b.getData().isAfter(dataFim)))
                .filter(b -> modalidade == null || modalidade.isBlank()
                        || (b.getModalidade() != null && b.getModalidade().name().equalsIgnoreCase(modalidade.trim())))
                .toList();

        List<String> filtros = new ArrayList<>();
        if (dataInicio != null) filtros.add("De=" + dataInicio.format(DATA_BR));
        if (dataFim != null) filtros.add("Até=" + dataFim.format(DATA_BR));
        if (modalidade != null && !modalidade.isBlank()) filtros.add("Modalidade=" + modalidade.toUpperCase());

        String titulo = "analitico".equals(tipoNorm)
                ? "Relatório Analítico de Baixas Patrimoniais"
                : "Relatório Sintético de Baixas Patrimoniais";
        String subtitulo = "analitico".equals(tipoNorm)
                ? "Relação formal de bens baixados com processo administrativo, laudo/ata e valor contábil"
                : "Consolidação de bens baixados por modalidade legal (Decreto nº 9.373/2018 / MT nº 194/2015)";

        Map<String, Object> params = baseParams(titulo, subtitulo, null, null, filtros, usuarioId);

        Collection<?> rows;
        if ("sintetico".equals(tipoNorm)) {
            Map<String, List<Baixa>> agrupado = baixas.stream()
                    .collect(Collectors.groupingBy(
                            b -> b.getModalidade() != null ? b.getModalidade().name() : "NAO_INFORMADA",
                            TreeMap::new, Collectors.toList()));
            List<BaixaSinteticoRow> sint = new ArrayList<>();
            for (var e : agrupado.entrySet()) {
                BigDecimal totalVal = e.getValue().stream()
                        .map(b -> b.getValorContabilBaixado() != null ? b.getValorContabilBaixado() : BigDecimal.ZERO)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                sint.add(new BaixaSinteticoRow(e.getKey(), e.getValue().size(), totalVal));
            }
            rows = sint;
        } else {
            rows = baixas.stream().map(b -> {
                BemPatrimonial bem = bensPorId.get(b.getBemId());
                String mat = bem != null ? ctx.nomeMaterial(bem.getMaterialId()) : "-";
                return new BaixaRow(
                        b.getId(), b.getBemId(), mat,
                        b.getData() != null ? b.getData().format(DATA_BR) : "-",
                        b.getHora() != null ? b.getHora().toString() : "-",
                        b.getModalidade() != null ? b.getModalidade().name() : "NAO_INFORMADA",
                        nvl(b.getProcessoAdministrativo(), "-"),
                        nvl(b.getLaudoAta(), "-"),
                        b.getValorContabilBaixado() != null ? b.getValorContabilBaixado() : BigDecimal.ZERO,
                        usuarios.getOrDefault(b.getUsuarioId(), nvl(b.getUsuarioId(), "-")));
            }).toList();
        }

        return renderizar("baixa-" + tipoNorm, params, rows, formato, "baixas-" + tipoNorm);
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarTermoResponsabilidade(String bemId, FormatoRelatorio formato, String usuarioId) {
        BemPatrimonial bem = patrimonioStore.findBem(bemId)
                .orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        var ctx = carregarCatalogo();
        Map<String, BigDecimal> valores = carregarValorContabilPorBem();

        TermoResponsabilidade termo = patrimonioStore.findTermoVigenteByBem(bemId)
                .or(() -> patrimonioStore.findTermosByBem(bemId).stream().findFirst())
                .orElse(null);

        String guardiaoNome = "Não atribuído";
        String guardiaoCpf = "-";
        String dataEmissao = LocalDate.now().format(DATA_BR);
        String situacaoTermo = "SEM TERMO FORMAL";
        if (termo != null) {
            var uOpt = identityStore.findUser(termo.getGuardiaoUserId());
            guardiaoNome = uOpt.map(IdentityStore.UserRecord::nome).orElse(termo.getGuardiaoUserId());
            guardiaoCpf = uOpt.map(IdentityStore.UserRecord::cpf).orElse("-");
            dataEmissao = termo.getDataEmissao() != null ? termo.getDataEmissao().format(DATA_BR) : dataEmissao;
            situacaoTermo = termo.getSituacao().name();
        }

        String marcaModelo = ctx.nomeMarcaDoModelo(bem.getModeloId()) + " / " + ctx.nomeModelo(bem.getModeloId());
        var row = new TermoResponsabilidadeRow(
                bem.getId(),
                nvl(bem.getSerial(), "-"),
                ctx.nomeMaterial(bem.getMaterialId()),
                marcaModelo,
                ctx.nomeLocal(bem.getLocalId()),
                ctx.nomeSetorDoLocal(bem.getLocalId()),
                ctx.nomeSecretariaDoLocal(bem.getLocalId()),
                bem.getEstadoConservacao() != null ? bem.getEstadoConservacao().name() : "BOM",
                valores.getOrDefault(bem.getId(), BigDecimal.ZERO),
                guardiaoNome,
                guardiaoCpf,
                dataEmissao,
                situacaoTermo);

        Map<String, Object> params = baseParams(
                "Termo de Responsabilidade e Guarda Patrimonial",
                "Instrumento formal de carga patrimonial — Decreto Estadual MT nº 194/2015",
                bem.getUnidadeGestoraId(),
                ctx.secretariaIdDoLocal(bem.getLocalId()),
                List.of("Tombamento=" + bem.getId(), "Situação=" + situacaoTermo),
                usuarioId);
        BufferedImage fotoBem = carregarFotoBem(bem.getImagem());
        if (fotoBem != null) {
            params.put("FOTO_BEM_IMG", fotoBem);
        }

        return renderizar("termo-responsabilidade", params, List.of(row), formato, "termo-responsabilidade-" + bemId);
    }

    private BufferedImage carregarFotoBem(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return null;
        try {
            return storage.getObject(objectKey)
                    .map(obj -> {
                        try {
                            return ImageIO.read(new ByteArrayInputStream(obj.content()));
                        } catch (Exception e) {
                            return null;
                        }
                    })
                    .orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarDepreciacaoPcasp(Long unidadeGestoraId, String competencia,
                                                 FormatoRelatorio formato, String usuarioId) {
        List<BemPatrimonial> bens = (unidadeGestoraId != null)
                ? patrimonioStore.findBensByUg(unidadeGestoraId)
                : patrimonioStore.findAllBens();

        Map<String, ParametroDepreciacao> paramsPorBem = patrimonioStore.findAllParametrosDepreciacao().stream()
                .collect(Collectors.toMap(ParametroDepreciacao::getBemId, Function.identity(), (a, b) -> a));

        List<LancamentoDepreciacao> todosLancamentos = patrimonioStore.findAllLancamentosDepreciacao();
        Map<String, List<LancamentoDepreciacao>> lancPorBem = todosLancamentos.stream()
                .collect(Collectors.groupingBy(LancamentoDepreciacao::getBemId));
        Map<String, List<AjusteValorContabil>> ajustesPorBem = patrimonioStore.findAllAjustesValor().stream()
                .collect(Collectors.groupingBy(AjusteValorContabil::getBemId));

        Map<String, List<BemPatrimonial>> porConta = bens.stream()
                .collect(Collectors.groupingBy(
                        b -> b.getContaPcasp() != null && !b.getContaPcasp().isBlank() ? b.getContaPcasp() : "SEM_CONTA_PCASP",
                        TreeMap::new, Collectors.toList()));

        List<DepreciacaoPcaspRow> rows = new ArrayList<>();
        for (var entry : porConta.entrySet()) {
            BigDecimal aquisicao = BigDecimal.ZERO;
            BigDecimal ajustesTotal = BigDecimal.ZERO;
            BigDecimal periodo = BigDecimal.ZERO;
            BigDecimal acumulada = BigDecimal.ZERO;
            BigDecimal liquido = BigDecimal.ZERO;

            for (BemPatrimonial bem : entry.getValue()) {
                ParametroDepreciacao p = paramsPorBem.get(bem.getId());
                if (p != null) {
                    aquisicao = aquisicao.add(p.getValorAquisicao());
                }
                List<AjusteValorContabil> ajs = ajustesPorBem.getOrDefault(bem.getId(), List.of());
                AjusteValorContabil ultimoAj = null;
                for (AjusteValorContabil aj : ajs) {
                    if (competencia == null || competencia.isBlank()
                            || java.time.YearMonth.from(aj.getDataEvento()).toString().compareTo(competencia.trim()) <= 0) {
                        ajustesTotal = ajustesTotal.add(aj.getDiferenca());
                        ultimoAj = aj;
                    }
                }
                List<LancamentoDepreciacao> ls = lancPorBem.getOrDefault(bem.getId(), List.of());
                LancamentoDepreciacao ref = null;
                if (competencia != null && !competencia.isBlank()) {
                    String comp = competencia.trim();
                    for (LancamentoDepreciacao l : ls) {
                        if (l.getCompetencia().toString().equals(comp)) {
                            periodo = periodo.add(l.getValorDepreciadoPeriodo());
                            ref = l;
                        } else if (l.getCompetencia().toString().compareTo(comp) <= 0) {
                            ref = l;
                        }
                    }
                } else if (!ls.isEmpty()) {
                    ref = ls.getLast();
                    periodo = periodo.add(ref.getValorDepreciadoPeriodo());
                }
                if (ref != null) {
                    acumulada = acumulada.add(ref.getDepreciacaoAcumulada());
                    if (ultimoAj != null && !java.time.YearMonth.from(ultimoAj.getDataEvento()).isBefore(ref.getCompetencia())) {
                        liquido = liquido.add(ultimoAj.getValorNovo());
                    } else {
                        liquido = liquido.add(ref.getValorContabilLiquido());
                    }
                } else if (ultimoAj != null) {
                    liquido = liquido.add(ultimoAj.getValorNovo());
                } else if (p != null) {
                    liquido = liquido.add(p.getValorAquisicao());
                }
            }
            rows.add(new DepreciacaoPcaspRow(
                    entry.getKey(), entry.getValue().size(), aquisicao, ajustesTotal, periodo, acumulada, liquido));
        }

        List<String> filtros = new ArrayList<>();
        if (unidadeGestoraId != null) filtros.add("UG=" + unidadeGestoraId);
        if (competencia != null && !competencia.isBlank()) filtros.add("Competência=" + competencia);

        Map<String, Object> params = baseParams(
                "Demonstrativo Contábil de Depreciação por Conta PCASP",
                "Conciliação patrimonial NBC TSP 07 / MCASP (inclui Reavaliações e Impairment) para FIPLAN e APLIC/TCE-MT",
                unidadeGestoraId, null, filtros, usuarioId);
        params.put("COMPETENCIA_REF", competencia != null && !competencia.isBlank() ? competencia : "Acumulado Geral");

        return renderizar("depreciacao-pcasp", params, rows, formato, "depreciacao-pcasp");
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarImoveisAnalitico(String tipoImovel, String situacaoFundiaria,
                                                 FormatoRelatorio formato, String usuarioId) {
        Map<String, BigDecimal> valores = carregarValorContabilPorBem();
        List<BemImovel> imoveis = patrimonioStore.findAllImoveis().stream()
                .filter(i -> tipoImovel == null || tipoImovel.isBlank()
                        || i.getTipoImovel().name().equalsIgnoreCase(tipoImovel.trim()))
                .filter(i -> situacaoFundiaria == null || situacaoFundiaria.isBlank()
                        || i.getSituacaoFundiaria().name().equalsIgnoreCase(situacaoFundiaria.trim()))
                .toList();

        List<ImovelRow> rows = imoveis.stream().map(i -> new ImovelRow(
                i.getBemId(),
                i.getTipoImovel().name(),
                nvl(i.getMatriculaCartorio(), "-"),
                nvl(i.getComarca(), "-"),
                i.getSituacaoFundiaria().name(),
                i.getEnderecoCompleto(),
                i.getAreaTerrenoM2(),
                i.getAreaConstruidaM2(),
                i.getAreaGeodesicaM2(),
                valores.getOrDefault(i.getBemId(), BigDecimal.ZERO)
        )).toList();

        List<String> filtros = new ArrayList<>();
        if (tipoImovel != null && !tipoImovel.isBlank()) filtros.add("Tipo=" + tipoImovel.toUpperCase());
        if (situacaoFundiaria != null && !situacaoFundiaria.isBlank()) filtros.add("Situação=" + situacaoFundiaria.toUpperCase());

        Map<String, Object> params = baseParams(
                "Relatório Analítico de Bens Imóveis Georreferenciados",
                "Patrimônio imobiliário público com matrícula, situação fundiária, áreas escriturada/geodésica e valor contábil",
                null, null, filtros, usuarioId);

        return renderizar("imoveis-analitico", params, rows, formato, "imoveis-analitico");
    }

    @Auditable(operacao = "EMITIR_RELATORIO", recurso = "relatorios")
    public RelatorioGerado gerarInventarioConclusivo(Long inventarioId, FormatoRelatorio formato, String usuarioId) {
        InventarioAnual inv = patrimonioStore.findInventario(inventarioId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("Inventário não encontrado: " + inventarioId));
        var ctx = carregarCatalogo();
        Map<String, BemPatrimonial> bensPorId = patrimonioStore.findAllBens().stream()
                .collect(Collectors.toMap(BemPatrimonial::getId, Function.identity(), (a, b) -> a));

        List<InventarioAnual.ItemInventario> itens = patrimonioStore.findItensByInventario(inventarioId);
        long encontrados = itens.stream().filter(i -> i.resultado() == InventarioAnual.ResultadoItem.ENCONTRADO).count();
        long naoLocalizados = itens.stream().filter(i -> i.resultado() == InventarioAnual.ResultadoItem.NAO_LOCALIZADO).count();
        long divergencias = itens.size() - encontrados - naoLocalizados;

        List<InventarioItemRow> rows = itens.stream().map(i -> {
            BemPatrimonial bem = bensPorId.get(i.bemId());
            return new InventarioItemRow(
                    i.bemId(),
                    bem != null ? ctx.nomeMaterial(bem.getMaterialId()) : "-",
                    bem != null ? ctx.nomeLocal(bem.getLocalId()) : "-",
                    bem != null ? bem.getSituacao().name() : "-",
                    i.resultado().name(),
                    nvl(i.observacao(), "-"));
        }).toList();

        Map<String, Object> params = baseParams(
                "Relatório Conclusivo de Inventário Físico-Financeiro Anual",
                "Exercício " + inv.getExercicio() + " — " + inv.getNumeroPortaria() + " (" + inv.getSituacao().name() + ")",
                inv.getUnidadeGestoraId(), null,
                List.of("Inventário #" + inv.getId(), "Exercício=" + inv.getExercicio(), "Situação=" + inv.getSituacao().name()),
                usuarioId);
        params.put("INV_PORTARIA", inv.getNumeroPortaria());
        params.put("INV_EXERCICIO", String.valueOf(inv.getExercicio()));
        params.put("INV_SITUACAO", inv.getSituacao().name());
        params.put("INV_PERIODO",
                (inv.getDataInicio() != null ? inv.getDataInicio().format(DATA_BR) : "-")
                + " a "
                + (inv.getDataEncerramento() != null ? inv.getDataEncerramento().format(DATA_BR) : "Em aberto"));
        params.put("INV_TOTAL", itens.size());
        params.put("INV_ENCONTRADOS", (int) encontrados);
        params.put("INV_NAO_LOCALIZADOS", (int) naoLocalizados);
        params.put("INV_DIVERGENCIAS", (int) divergencias);

        return renderizar("inventario-conclusivo", params, rows, formato, "inventario-conclusivo-" + inventarioId);
    }

    // =========================================================================
    // Helpers de montagem institucional e lookup de catálogo
    // =========================================================================

    private RelatorioGerado renderizar(String template, Map<String, Object> params,
                                       Collection<?> rows, FormatoRelatorio formato, String prefixoArquivo) {
        byte[] bytes = renderer.render(template, params, rows, formato);
        String codigo = (String) params.get("CODIGO_VERIFICACAO");
        String nomeArquivo = prefixoArquivo + "-" + LocalDateTime.now().format(ARQUIVO_TS) + "." + formato.getExtensao();
        return new RelatorioGerado(bytes, nomeArquivo, formato, codigo);
    }

    private Map<String, Object> baseParams(String titulo, String subtitulo, Long ugId, Long secretariaId,
                                           List<String> filtros, String usuarioId) {
        Map<String, Object> params = new HashMap<>();
        String enteNome = "GOVERNO DO ESTADO DE MATO GROSSO";
        String ugNome = "Unidade Gestora: Consolidado Geral";

        if (ugId != null) {
            var ugOpt = patrimonioStore.findUnidadeGestora(ugId);
            if (ugOpt.isPresent()) {
                var ug = ugOpt.get();
                ugNome = "UG " + ug.getCodigo() + " — " + ug.getNome();
                var enteOpt = patrimonioStore.findEnte(ug.getEnteId());
                if (enteOpt.isPresent()) {
                    enteNome = enteOpt.get().getNome().toUpperCase(Locale.ROOT) + " (" + enteOpt.get().getUf() + ")";
                }
            }
        } else {
            var primeiroEnte = patrimonioStore.findAllEntes().stream().findFirst();
            if (primeiroEnte.isPresent()) {
                enteNome = primeiroEnte.get().getNome().toUpperCase(Locale.ROOT) + " (" + primeiroEnte.get().getUf() + ")";
            }
        }

        String secNome = "Sistema de Controle Patrimonial (e-Patrimônio)";
        if (secretariaId != null) {
            secNome = catalogoStore.findSecretaria(secretariaId)
                    .map(Secretaria::getDescricao)
                    .orElse(secNome);
        }

        String emissor = resolverEmissor(usuarioId);
        LocalDateTime agora = LocalDateTime.now();
        String dataHora = agora.format(DATA_HORA_BR);
        String resumoFiltros = filtros.isEmpty() ? "Sem filtros (base completa)" : String.join(" | ", filtros);
        String codigoVerificacao = gerarCodigoVerificacao(titulo + "|" + emissor + "|" + dataHora + "|" + resumoFiltros);

        params.put("ENTE_NOME", enteNome);
        params.put("UG_NOME", ugNome);
        params.put("SECRETARIA_NOME", secNome);
        params.put("TITULO_RELATORIO", titulo);
        params.put("SUBTITULO_RELATORIO", subtitulo);
        params.put("FILTROS_RESUMO", resumoFiltros);
        params.put("USUARIO_EMISSOR", emissor);
        params.put("DATA_HORA_EMISSAO", dataHora);
        params.put("CODIGO_VERIFICACAO", codigoVerificacao);
        return params;
    }

    private String resolverEmissor(String usuarioId) {
        if (usuarioId == null || usuarioId.isBlank()) return "Sistema";
        return identityStore.findUser(usuarioId)
                .map(u -> u.nome() + " (CPF: " + br.com.gmontinny.application.identity.LgpdCpfMasker.mask(u.cpf()) + ")")
                .orElse(usuarioId);
    }

    private Map<String, String> carregarNomesUsuarios() {
        return identityStore.findAllUsers().stream()
                .collect(Collectors.toMap(IdentityStore.UserRecord::id, IdentityStore.UserRecord::nome, (a, b) -> a));
    }

    private Map<String, BigDecimal> carregarValorContabilPorBem() {
        Map<String, BigDecimal> valores = new HashMap<>();
        for (ParametroDepreciacao p : patrimonioStore.findAllParametrosDepreciacao()) {
            valores.put(p.getBemId(), p.getValorAquisicao());
        }
        Map<String, java.time.YearMonth> ultimaComp = new HashMap<>();
        for (LancamentoDepreciacao l : patrimonioStore.findAllLancamentosDepreciacao()) {
            valores.put(l.getBemId(), l.getValorContabilLiquido());
            ultimaComp.put(l.getBemId(), l.getCompetencia());
        }
        for (AjusteValorContabil aj : patrimonioStore.findAllAjustesValor()) {
            java.time.YearMonth compAj = java.time.YearMonth.from(aj.getDataEvento());
            java.time.YearMonth compLanc = ultimaComp.get(aj.getBemId());
            if (compLanc == null || !compAj.isBefore(compLanc)) {
                valores.put(aj.getBemId(), aj.getValorNovo());
            }
        }
        return valores;
    }

    private CatalogoLookup carregarCatalogo() {
        return new CatalogoLookup(
                catalogoStore.findAllGrupos().stream().collect(Collectors.toMap(Grupo::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllSubgrupos().stream().collect(Collectors.toMap(Subgrupo::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllMateriais().stream().collect(Collectors.toMap(Material::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllMarcas().stream().collect(Collectors.toMap(Marca::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllModelos().stream().collect(Collectors.toMap(Modelo::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllFornecedores().stream().collect(Collectors.toMap(Fornecedor::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllSecretarias().stream().collect(Collectors.toMap(Secretaria::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllSetores().stream().collect(Collectors.toMap(Setor::getId, Function.identity(), (a, b) -> a)),
                catalogoStore.findAllLocais().stream().collect(Collectors.toMap(Local::getId, Function.identity(), (a, b) -> a))
        );
    }

    private static String gerarCodigoVerificacao(String seed) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().withUpperCase().formatHex(hash).substring(0, 12);
        } catch (Exception e) {
            return UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        }
    }

    private static String normalizar(String v) {
        return v == null ? "" : v.trim().toLowerCase(Locale.ROOT);
    }

    private static String nvl(String v, String fallback) {
        return (v == null || v.isBlank()) ? fallback : v;
    }

    private record CatalogoLookup(
            Map<Long, Grupo> grupos,
            Map<Long, Subgrupo> subgrupos,
            Map<Long, Material> materiais,
            Map<Long, Marca> marcas,
            Map<Long, Modelo> modelos,
            Map<Long, Fornecedor> fornecedores,
            Map<Long, Secretaria> secretarias,
            Map<Long, Setor> setores,
            Map<Long, Local> locais) {

        String nomeMaterial(Long id) {
            var m = id != null ? materiais.get(id) : null;
            return m != null ? m.getDescricao() : "-";
        }
        String nomeSubgrupoDoMaterial(Long matId) {
            var m = matId != null ? materiais.get(matId) : null;
            var s = (m != null && m.getSubgrupoId() != null) ? subgrupos.get(m.getSubgrupoId()) : null;
            return s != null ? s.getDescricao() : "-";
        }
        String nomeGrupoDoMaterial(Long matId) {
            var m = matId != null ? materiais.get(matId) : null;
            var s = (m != null && m.getSubgrupoId() != null) ? subgrupos.get(m.getSubgrupoId()) : null;
            var g = (s != null && s.getGrupoId() != null) ? grupos.get(s.getGrupoId()) : null;
            return g != null ? g.getDescricao() : "-";
        }
        String nomeModelo(Long id) {
            var m = id != null ? modelos.get(id) : null;
            return m != null ? m.getDescricao() : "-";
        }
        String nomeMarcaDoModelo(Long modId) {
            var m = modId != null ? modelos.get(modId) : null;
            var mk = (m != null && m.getMarcaId() != null) ? marcas.get(m.getMarcaId()) : null;
            return mk != null ? mk.getDescricao() : "-";
        }
        String nomeFornecedor(Long id) {
            var f = id != null ? fornecedores.get(id) : null;
            return f != null ? f.getRazaoSocial() : "-";
        }
        String nomeLocal(Long id) {
            var l = id != null ? locais.get(id) : null;
            return l != null ? l.getDescricao() : "-";
        }
        Long setorIdDoLocal(Long localId) {
            var l = localId != null ? locais.get(localId) : null;
            return l != null ? l.getSetorId() : null;
        }
        String nomeSetor(Long id) {
            var s = id != null ? setores.get(id) : null;
            return s != null ? s.getDescricao() : "-";
        }
        String nomeSetorDoLocal(Long localId) {
            return nomeSetor(setorIdDoLocal(localId));
        }
        Long secretariaIdDoLocal(Long localId) {
            Long setorId = setorIdDoLocal(localId);
            var s = setorId != null ? setores.get(setorId) : null;
            return s != null ? s.getSecretariaId() : null;
        }
        String nomeSecretaria(Long id) {
            var sec = id != null ? secretarias.get(id) : null;
            return sec != null ? sec.getDescricao() : "Sem Secretaria";
        }
        String nomeSecretariaDoLocal(Long localId) {
            return nomeSecretaria(secretariaIdDoLocal(localId));
        }
    }
}
