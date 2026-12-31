package br.com.gmontinny.application.inteligencia;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort.CicloTransferencia;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort.RedeBaixaFornecedor;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.catalogo.Fornecedor;
import br.com.gmontinny.domain.catalogo.Local;
import br.com.gmontinny.domain.catalogo.Material;
import br.com.gmontinny.domain.patrimonio.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Radar determinístico de anomalias patrimoniais (controle interno CGE-MT).
 * Combina regras contábeis/espaciais no PostgreSQL/PostGIS com consultas em grafos (Neo4j),
 * com fallback determinístico em memória quando o Neo4j estiver desabilitado.
 */
@Service
public class RadarAnomaliasService {

    public enum Severidade { CRITICA, ALTA, MEDIA, BAIXA }
    public enum Categoria { BAIXA, MOVIMENTACAO, AQUISICAO, IMOVEL, INVENTARIO }

    private static final double DISTANCIA_MAXIMA_METROS = 500.0;
    private static final long DIAS_TRANSITO_LIMITE = 30L;

    private final PatrimonioStore patrimonioStore;
    private final CatalogoStore catalogoStore;
    private final IdentityStore identityStore;
    private final GrafoInteligenciaPort grafo;

    public RadarAnomaliasService(PatrimonioStore patrimonioStore,
                                 CatalogoStore catalogoStore,
                                 IdentityStore identityStore,
                                 GrafoInteligenciaPort grafo) {
        this.patrimonioStore = patrimonioStore;
        this.catalogoStore = catalogoStore;
        this.identityStore = identityStore;
        this.grafo = grafo;
    }

    public List<AlertaAnomalia> detectarAlertas(Long unidadeGestoraId, Severidade severidadeFiltro, Categoria categoriaFiltro) {
        List<AlertaAnomalia> alertas = new ArrayList<>();

        List<BemPatrimonial> bens = (unidadeGestoraId != null)
                ? patrimonioStore.findBensByUg(unidadeGestoraId)
                : patrimonioStore.findAllBens();
        Map<String, BemPatrimonial> bemPorId = bens.stream()
                .collect(Collectors.toMap(BemPatrimonial::getId, Function.identity(), (a, b) -> a));
        Set<String> bemIds = bemPorId.keySet();

        Map<Long, Local> locais = catalogoStore.findAllLocais().stream()
                .collect(Collectors.toMap(Local::getId, Function.identity(), (a, b) -> a));
        Map<Long, Fornecedor> fornecedores = catalogoStore.findAllFornecedores().stream()
                .collect(Collectors.toMap(Fornecedor::getId, Function.identity(), (a, b) -> a));
        Map<Long, Material> materiais = catalogoStore.findAllMateriais().stream()
                .collect(Collectors.toMap(Material::getId, Function.identity(), (a, b) -> a));
        Map<String, ParametroDepreciacao> paramsPorBem = patrimonioStore.findAllParametrosDepreciacao().stream()
                .collect(Collectors.toMap(ParametroDepreciacao::getBemId, Function.identity(), (a, b) -> b));

        // 1. Trilha de Baixas (baixas precoces + redes Fornecedor x Servidor x Baixa)
        analisarBaixas(alertas, bemPorId, paramsPorBem, fornecedores, unidadeGestoraId);

        // 2. Trilha de Movimentações e Geoespacial (ciclos, trânsito expirado, divergência GPS > 500m)
        analisarMovimentacoesEGeo(alertas, bens, bemIds, locais);

        // 3. Trilha de Aquisições (outliers de preço por material + concentração de fornecedor)
        analisarAquisicoes(alertas, bens, paramsPorBem, materiais, fornecedores);

        // 4. Trilha de Imóveis e Inventários (sobreposição PostGIS, divergência área > 10%, não localizados recorrentes)
        analisarImoveisEInventarios(alertas, bemIds, unidadeGestoraId);

        return alertas.stream()
                .filter(a -> severidadeFiltro == null || a.severidade() == severidadeFiltro)
                .filter(a -> categoriaFiltro == null || a.categoria() == categoriaFiltro)
                .sorted(Comparator.comparingInt((AlertaAnomalia a) -> a.severidade().ordinal())
                        .thenComparing(AlertaAnomalia::id))
                .toList();
    }

    public List<CicloTransferencia> detectarCiclosTransferencia() {
        if (grafo.isAtivo()) {
            return grafo.detectarCiclosTransferencia();
        }
        return detectarCiclosEmMemoria(patrimonioStore.findAllTransferencias(),
                catalogoStore.findAllLocais().stream()
                        .collect(Collectors.toMap(Local::getId, Local::getDescricao, (a, b) -> a)));
    }

    public List<RedeBaixaFornecedor> detectarRedesBaixaFornecedor(int minimoBaixas) {
        if (grafo.isAtivo()) {
            return grafo.detectarRedesBaixaFornecedor(minimoBaixas);
        }
        return detectarRedesBaixaEmMemoria(minimoBaixas);
    }

    private void analisarBaixas(List<AlertaAnomalia> alertas,
                                Map<String, BemPatrimonial> bemPorId,
                                Map<String, ParametroDepreciacao> paramsPorBem,
                                Map<Long, Fornecedor> fornecedores,
                                Long ugId) {
        List<Baixa> baixas = (ugId != null)
                ? patrimonioStore.findBaixasByUg(ugId)
                : patrimonioStore.findAllBaixas();

        for (Baixa bx : baixas) {
            BemPatrimonial bem = bemPorId.get(bx.getBemId());
            if (bem == null) continue;
            ParametroDepreciacao p = paramsPorBem.get(bem.getId());

            if (bem.getDataAquisicao() != null && bx.getData() != null) {
                long diasUso = ChronoUnit.DAYS.between(bem.getDataAquisicao(), bx.getData());
                long vidaUtilDias = (p != null && p.getVidaUtilMeses() > 0) ? p.getVidaUtilMeses() * 30L : 1800L;
                double percentualUso = vidaUtilDias > 0 ? (double) diasUso / vidaUtilDias : 1.0;

                if (diasUso >= 0 && (diasUso < 180 || percentualUso < 0.25)) {
                    alertas.add(new AlertaAnomalia(
                            "BAIXA-PRECOCE-" + bem.getId(),
                            Severidade.ALTA,
                            Categoria.BAIXA,
                            "Baixa patrimonial precoce detectada",
                            "Bem %s baixado com apenas %d dias de uso (%.1f%% da vida útil estimada). Modalidade: %s."
                                    .formatted(bem.getId(), diasUso, percentualUso * 100.0,
                                            bx.getModalidade() != null ? bx.getModalidade().name() : "N/I"),
                            bem.getId(),
                            Map.of("diasUso", diasUso,
                                    "percentualVidaUtil", Math.round(percentualUso * 1000.0) / 10.0,
                                    "modalidade", bx.getModalidade() != null ? bx.getModalidade().name() : "N/I",
                                    "valorContabilBaixado", bx.getValorContabilBaixado() != null ? bx.getValorContabilBaixado() : BigDecimal.ZERO)
                    ));
                }
            }
        }

        for (RedeBaixaFornecedor rede : detectarRedesBaixaFornecedor(2)) {
            if (ugId != null && rede.bensIds().stream().noneMatch(bemPorId::containsKey)) {
                continue;
            }
            alertas.add(new AlertaAnomalia(
                    "REDE-BAIXA-F" + rede.fornecedorId() + "-S" + rede.servidorId(),
                    rede.quantidadeBaixas() >= 3 ? Severidade.CRITICA : Severidade.ALTA,
                    Categoria.BAIXA,
                    "Rede recorrente Fornecedor × Servidor em baixas",
                    "O servidor %s autorizou %d baixas de bens oriundos do fornecedor %s."
                            .formatted(rede.servidorNome(), rede.quantidadeBaixas(), rede.fornecedorNome()),
                    rede.bensIds().isEmpty() ? null : rede.bensIds().getFirst(),
                    Map.of("fornecedorId", rede.fornecedorId(),
                            "fornecedor", rede.fornecedorNome(),
                            "servidorId", rede.servidorId(),
                            "quantidadeBaixas", rede.quantidadeBaixas(),
                            "bens", rede.bensIds())
            ));
        }
    }

    private void analisarMovimentacoesEGeo(List<AlertaAnomalia> alertas,
                                           List<BemPatrimonial> bens,
                                           Set<String> bemIds,
                                           Map<Long, Local> locais) {
        // Ciclos A -> B -> C -> A
        for (CicloTransferencia ciclo : detectarCiclosTransferencia()) {
            if (!bemIds.contains(ciclo.bemId())) continue;
            alertas.add(new AlertaAnomalia(
                    "CICLO-TRANSF-" + ciclo.bemId(),
                    Severidade.CRITICA,
                    Categoria.MOVIMENTACAO,
                    "Ciclo de transferências patrimoniais (vai-e-volta)",
                    "Bem %s percorreu ciclo fechado de %d movimentações entre locais: %s."
                            .formatted(ciclo.bemId(), ciclo.saltos(), String.join(" → ", ciclo.locaisDescricoes())),
                    ciclo.bemId(),
                    Map.of("saltos", ciclo.saltos(), "locaisIds", ciclo.locaisIds(), "locais", ciclo.locaisDescricoes())
            ));
        }

        // Transferências EM_TRANSITO expiradas (> 30 dias)
        LocalDate limite = LocalDate.now().minusDays(DIAS_TRANSITO_LIMITE);
        for (Transferencia t : patrimonioStore.findAllTransferencias()) {
            if (!bemIds.contains(t.getBemId())) continue;
            if (t.getSituacao() == Transferencia.Situacao.EM_TRANSITO
                    && t.getData() != null && t.getData().isBefore(limite)) {
                long dias = ChronoUnit.DAYS.between(t.getData(), LocalDate.now());
                alertas.add(new AlertaAnomalia(
                        "TRANSITO-EXPIRADO-" + t.getId(),
                        Severidade.ALTA,
                        Categoria.MOVIMENTACAO,
                        "Transferência em trânsito acima de 30 dias sem aceite",
                        "Transferência #%d do bem %s está EM_TRANSITO há %d dias."
                                .formatted(t.getId(), t.getBemId(), dias),
                        t.getBemId(),
                        Map.of("transferenciaId", t.getId(), "diasEmTransito", dias,
                                "localDestinoId", t.getLocalDestinoId() != null ? t.getLocalDestinoId() : 0L)
                ));
            }
        }

        // Divergência espacial GPS: bem.coordenada vs local.coordenada (> 500m)
        for (BemPatrimonial b : bens) {
            if (b.getCoordenada() == null || b.getLocalId() == null) continue;
            Local local = locais.get(b.getLocalId());
            if (local == null || local.getCoordenada() == null) continue;
            double distM = haversineMetros(
                    b.getCoordenada().latitude(), b.getCoordenada().longitude(),
                    local.getCoordenada().latitude(), local.getCoordenada().longitude());
            if (distM > DISTANCIA_MAXIMA_METROS) {
                alertas.add(new AlertaAnomalia(
                        "GEO-DIVERGENCIA-" + b.getId(),
                        distM > 2000.0 ? Severidade.ALTA : Severidade.MEDIA,
                        Categoria.MOVIMENTACAO,
                        "Divergência geoespacial entre bem e local de lotação",
                        "Bem %s registrado a %.0f m de distância do local '%s' (limite: %.0f m)."
                                .formatted(b.getId(), distM, local.getDescricao(), DISTANCIA_MAXIMA_METROS),
                        b.getId(),
                        Map.of("distanciaMetros", Math.round(distM), "localId", local.getId(), "local", local.getDescricao())
                ));
            }
        }
    }

    private void analisarAquisicoes(List<AlertaAnomalia> alertas,
                                    List<BemPatrimonial> bens,
                                    Map<String, ParametroDepreciacao> paramsPorBem,
                                    Map<Long, Material> materiais,
                                    Map<Long, Fornecedor> fornecedores) {
        // Outlier de valor de aquisição por material (> 2x média da classe, min 2 bens)
        Map<Long, List<BemPatrimonial>> porMaterial = bens.stream()
                .filter(b -> b.getMaterialId() != null && paramsPorBem.containsKey(b.getId()))
                .collect(Collectors.groupingBy(BemPatrimonial::getMaterialId));

        for (var entry : porMaterial.entrySet()) {
            List<BemPatrimonial> grupo = entry.getValue();
            if (grupo.size() < 2) continue;
            BigDecimal soma = grupo.stream()
                    .map(b -> paramsPorBem.get(b.getId()).getValorAquisicao())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal media = soma.divide(BigDecimal.valueOf(grupo.size()), 2, RoundingMode.HALF_UP);
            BigDecimal limiar = media.multiply(BigDecimal.valueOf(2));
            String nomeMat = materiais.containsKey(entry.getKey())
                    ? materiais.get(entry.getKey()).getDescricao() : "Material #" + entry.getKey();

            for (BemPatrimonial b : grupo) {
                BigDecimal valor = paramsPorBem.get(b.getId()).getValorAquisicao();
                if (valor.compareTo(limiar) > 0) {
                    alertas.add(new AlertaAnomalia(
                            "PRECO-OUTLIER-" + b.getId(),
                            Severidade.ALTA,
                            Categoria.AQUISICAO,
                            "Valor de aquisição atípico (outlier estatístico)",
                            "Bem %s (%s) adquirido por R$ %s, mais de 2x acima da média da classe (R$ %s)."
                                    .formatted(b.getId(), nomeMat, valor, media),
                            b.getId(),
                            Map.of("valorAquisicao", valor, "mediaClasse", media, "material", nomeMat)
                    ));
                }
            }
        }

        // Concentração atípica de fornecedor (> 60% com mínimo de 5 bens na amostra)
        List<BemPatrimonial> comFornecedor = bens.stream().filter(b -> b.getFornecedorId() != null).toList();
        if (comFornecedor.size() >= 5) {
            Map<Long, Long> contagem = comFornecedor.stream()
                    .collect(Collectors.groupingBy(BemPatrimonial::getFornecedorId, Collectors.counting()));
            for (var e : contagem.entrySet()) {
                double pct = (double) e.getValue() / comFornecedor.size();
                if (pct > 0.60) {
                    String nomeForn = fornecedores.containsKey(e.getKey())
                            ? fornecedores.get(e.getKey()).getRazaoSocial() : "Fornecedor #" + e.getKey();
                    alertas.add(new AlertaAnomalia(
                            "CONCENTRACAO-FORN-" + e.getKey(),
                            Severidade.MEDIA,
                            Categoria.AQUISICAO,
                            "Concentração atípica de fornecedor",
                            "Fornecedor '%s' concentra %d de %d bens analisados (%.1f%%)."
                                    .formatted(nomeForn, e.getValue(), comFornecedor.size(), pct * 100.0),
                            null,
                            Map.of("fornecedorId", e.getKey(), "fornecedor", nomeForn,
                                    "quantidadeBens", e.getValue(), "totalAnalisado", comFornecedor.size(),
                                    "percentual", Math.round(pct * 1000.0) / 10.0)
                    ));
                }
            }
        }
    }

    private void analisarImoveisEInventarios(List<AlertaAnomalia> alertas,
                                             Set<String> bemIds,
                                             Long ugId) {
        // Imóveis: sobreposição PostGIS + divergência área declarada vs geodésica (> 10%)
        for (BemImovel im : patrimonioStore.findAllImoveis()) {
            if (!bemIds.contains(im.getBemId())) continue;
            if (im.getAreaTerrenoM2() != null && im.getAreaGeodesicaM2() != null
                    && im.getAreaTerrenoM2().compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal diff = im.getAreaTerrenoM2().subtract(im.getAreaGeodesicaM2()).abs();
                double pct = diff.divide(im.getAreaTerrenoM2(), 4, RoundingMode.HALF_UP).doubleValue();
                if (pct > 0.10) {
                    alertas.add(new AlertaAnomalia(
                            "IMOVEL-AREA-DIV-" + im.getBemId(),
                            Severidade.MEDIA,
                            Categoria.IMOVEL,
                            "Divergência entre área declarada e área geodésica do imóvel",
                            "Imóvel %s apresenta diferença de %.1f%% entre área cartorial (%s m²) e polígono PostGIS (%s m²)."
                                    .formatted(im.getBemId(), pct * 100.0, im.getAreaTerrenoM2(), im.getAreaGeodesicaM2()),
                            im.getBemId(),
                            Map.of("areaDeclaradaM2", im.getAreaTerrenoM2(),
                                    "areaGeodesicaM2", im.getAreaGeodesicaM2(),
                                    "divergenciaPercentual", Math.round(pct * 1000.0) / 10.0)
                    ));
                }
            }
            try {
                var sobreposicoes = patrimonioStore.findSobreposicoesImovel(im.getBemId());
                for (var s : sobreposicoes) {
                    alertas.add(new AlertaAnomalia(
                            "IMOVEL-SOBREPOSICAO-" + im.getBemId() + "-" + s.bemIdSobreposto(),
                            Severidade.CRITICA,
                            Categoria.IMOVEL,
                            "Sobreposição geométrica entre imóveis públicos (PostGIS)",
                            "Imóvel %s sobrepõe fisicamente o imóvel %s em %s m²."
                                    .formatted(im.getBemId(), s.bemIdSobreposto(), s.areaIntersecaoM2()),
                            im.getBemId(),
                            Map.of("bemSobreposto", s.bemIdSobreposto(),
                                    "areaIntersecaoM2", s.areaIntersecaoM2() != null ? s.areaIntersecaoM2() : BigDecimal.ZERO)
                    ));
                }
            } catch (Exception ignored) {
                // Em H2 (testes unitários sem PostGIS) ou sem geometria, ignora consulta espacial
            }
        }

        // Inventários: bens recorrentemente NAO_LOCALIZADO (>= 2 inventários)
        Map<String, List<Integer>> naoLocalizadosPorBem = new HashMap<>();
        for (InventarioAnual inv : patrimonioStore.findAllInventarios()) {
            if (ugId != null && !ugId.equals(inv.getUnidadeGestoraId())) continue;
            for (var item : patrimonioStore.findItensByInventario(inv.getId())) {
                if (item.resultado() == InventarioAnual.ResultadoItem.NAO_LOCALIZADO) {
                    naoLocalizadosPorBem.computeIfAbsent(item.bemId(), k -> new ArrayList<>())
                            .add(inv.getExercicio());
                }
            }
        }
        for (var e : naoLocalizadosPorBem.entrySet()) {
            if (e.getValue().size() >= 2) {
                alertas.add(new AlertaAnomalia(
                        "INV-NAO-LOCALIZADO-" + e.getKey(),
                        Severidade.CRITICA,
                        Categoria.INVENTARIO,
                        "Bem recorrentemente não localizado em inventários anuais",
                        "Bem %s não foi localizado em %d exercícios (%s). Recomenda-se sindicância/apuração."
                                .formatted(e.getKey(), e.getValue().size(), e.getValue()),
                        e.getKey(),
                        Map.of("ocorrencias", e.getValue().size(), "exercicios", e.getValue())
                ));
            }
        }
    }

    private List<CicloTransferencia> detectarCiclosEmMemoria(List<Transferencia> transferencias,
                                                             Map<Long, String> nomesLocais) {
        Map<String, List<Transferencia>> porBem = transferencias.stream()
                .filter(t -> t.getLocalOrigemId() != null && t.getLocalDestinoId() != null)
                .collect(Collectors.groupingBy(Transferencia::getBemId));

        List<CicloTransferencia> ciclos = new ArrayList<>();
        for (var entry : porBem.entrySet()) {
            List<Transferencia> seq = entry.getValue().stream()
                    .sorted(Comparator.comparing(Transferencia::getData, Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(t -> t.getId() != null ? t.getId() : 0L))
                    .toList();
            if (seq.size() < 2) continue;

            List<Long> caminho = new ArrayList<>();
            caminho.add(seq.getFirst().getLocalOrigemId());
            for (Transferencia t : seq) {
                Long dest = t.getLocalDestinoId();
                int idx = caminho.indexOf(dest);
                if (idx >= 0) {
                    List<Long> cicloIds = new ArrayList<>(caminho.subList(idx, caminho.size()));
                    cicloIds.add(dest);
                    if (cicloIds.size() >= 3) {
                        List<String> descs = cicloIds.stream()
                                .map(id -> nomesLocais.getOrDefault(id, "Local #" + id))
                                .toList();
                        ciclos.add(new CicloTransferencia(entry.getKey(), cicloIds, descs, cicloIds.size() - 1));
                        break;
                    }
                }
                caminho.add(dest);
            }
        }
        return ciclos;
    }

    private List<RedeBaixaFornecedor> detectarRedesBaixaEmMemoria(int minimoBaixas) {
        int min = Math.max(2, minimoBaixas);
        Map<String, BemPatrimonial> bens = patrimonioStore.findAllBens().stream()
                .collect(Collectors.toMap(BemPatrimonial::getId, Function.identity(), (a, b) -> a));
        Map<Long, String> fornNomes = catalogoStore.findAllFornecedores().stream()
                .collect(Collectors.toMap(Fornecedor::getId, Fornecedor::getRazaoSocial, (a, b) -> a));
        Map<String, String> userNomes = identityStore.findAllUsers().stream()
                .collect(Collectors.toMap(IdentityStore.UserRecord::id, IdentityStore.UserRecord::nome, (a, b) -> a));

        Map<String, List<String>> agrupado = new LinkedHashMap<>();
        Map<String, Long> fornPorChave = new HashMap<>();
        Map<String, String> servPorChave = new HashMap<>();

        for (Baixa bx : patrimonioStore.findAllBaixas()) {
            BemPatrimonial bem = bens.get(bx.getBemId());
            if (bem == null || bem.getFornecedorId() == null || bx.getUsuarioId() == null) continue;
            String chave = bem.getFornecedorId() + "|" + bx.getUsuarioId();
            agrupado.computeIfAbsent(chave, k -> new ArrayList<>()).add(bem.getId());
            fornPorChave.put(chave, bem.getFornecedorId());
            servPorChave.put(chave, bx.getUsuarioId());
        }

        List<RedeBaixaFornecedor> redes = new ArrayList<>();
        for (var e : agrupado.entrySet()) {
            if (e.getValue().size() >= min) {
                Long fornId = fornPorChave.get(e.getKey());
                String servId = servPorChave.get(e.getKey());
                redes.add(new RedeBaixaFornecedor(
                        fornId,
                        fornNomes.getOrDefault(fornId, "Fornecedor #" + fornId),
                        servId,
                        userNomes.getOrDefault(servId, servId),
                        e.getValue().size(),
                        e.getValue()
                ));
            }
        }
        redes.sort(Comparator.comparingInt(RedeBaixaFornecedor::quantidadeBaixas).reversed());
        return redes;
    }

    static double haversineMetros(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6_371_000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public record AlertaAnomalia(
            String id,
            Severidade severidade,
            Categoria categoria,
            String titulo,
            String descricao,
            String bemId,
            Map<String, Object> evidencias
    ) {}
}
