package br.com.gmontinny.application.ia;

import br.com.gmontinny.application.identity.LgpdCpfMasker;
import br.com.gmontinny.application.inteligencia.GrafoInteligenciaPort;
import br.com.gmontinny.application.inteligencia.RadarAnomaliasService;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.application.storage.ArquivoStoragePort;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.infrastructure.audit.AiAuditEvent;
import br.com.gmontinny.infrastructure.audit.AiAuditRepository;
import br.com.gmontinny.infrastructure.ia.AiProviderRegistry;
import br.com.gmontinny.infrastructure.integracao.mt.AplicMtPreValidador;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Orquestrador do Agente Patrimonial Inteligente (Fase 18).
 *
 * Guardrails obrigatórios de governança pública (CGE-MT / LGPD):
 * - Human-in-the-Loop: aciona APENAS ferramentas somente leitura (nunca executa mutações no PostgreSQL);
 * - Zero SQL/Cypher livre: utiliza somente consultas pré-aprovadas e parametrizadas;
 * - Mascaramento LGPD: sanitiza todos os CPFs antes de enviar qualquer texto ao provedor de IA;
 * - Rate Limit dedicado de IA por usuário (Redis + fallback em memória);
 * - Auditoria completa na coleção MongoDB {@code ai_audit_events}.
 */
@Service
public class AgentePatrimonialService {

    private static final Logger log = LoggerFactory.getLogger(AgentePatrimonialService.class);

    private static final Pattern CPF_REGEX = Pattern.compile("\\b(\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2})\\b");

    private static final String SYSTEM_PROMPT_COPILOTO = """
            Você é o Agente Patrimonial Oficial do sistema e-Patrimônio (setor público brasileiro / Estado de Mato Grosso).
            Responda em português técnico e objetivo, fundamentando-se estritamente no CONTEXTO VERIFICADO fornecido
            (dados do sistema, subgrafo analítico, alertas do Radar CGE e trechos normativos NBC TSP 07 / MCASP / Decreto MT 194/2015 / APLIC TCE-MT).
            Regras invioláveis:
            1. Nunca invente tombamentos, valores, matrículas ou normas não presentes no contexto.
            2. Nunca execute nem afirme ter executado alterações em banco de dados — você é exclusivamente consultivo (Human-in-the-Loop).
            3. Cite expressamente as referências normativas e os códigos de alerta usados na resposta.
            """;

    private static final String AVISO_HUMAN_IN_THE_LOOP =
            "MINUTA / RECOMENDAÇÃO ASSISTIDA POR IA — SUJEITA A REVISÃO, CONFERÊNCIA DOCUMENTAL E ASSINATURA DE SERVIDOR COMPETENTE.";

    private final AiProviderRegistry providerRegistry;
    private final PatrimonioStore patrimonioStore;
    private final RadarAnomaliasService radarService;
    private final GrafoInteligenciaPort grafo;
    private final AplicMtPreValidador aplicPreValidador;
    private final NormativoRagService normativoRag;
    private final ArquivoStoragePort storage;
    private final AiAuditRepository aiAuditRepository;
    private final RedisTemplate<String, String> redisTemplate;
    private final int rateLimitPerMinute;

    private final Map<String, WindowCounter> localRateLimiter = new ConcurrentHashMap<>();

    public AgentePatrimonialService(
            AiProviderRegistry providerRegistry,
            PatrimonioStore patrimonioStore,
            RadarAnomaliasService radarService,
            GrafoInteligenciaPort grafo,
            AplicMtPreValidador aplicPreValidador,
            NormativoRagService normativoRag,
            ArquivoStoragePort storage,
            AiAuditRepository aiAuditRepository,
            RedisTemplate<String, String> redisTemplate,
            @Value("${ai.rate-limit-per-minute:20}") int rateLimitPerMinute) {
        this.providerRegistry = providerRegistry;
        this.patrimonioStore = patrimonioStore;
        this.radarService = radarService;
        this.grafo = grafo;
        this.aplicPreValidador = aplicPreValidador;
        this.normativoRag = normativoRag;
        this.storage = storage;
        this.aiAuditRepository = aiAuditRepository;
        this.redisTemplate = redisTemplate;
        this.rateLimitPerMinute = Math.max(1, rateLimitPerMinute);
    }

    public StatusInteligencia status() {
        var provider = providerRegistry.activeProvider();
        return new StatusInteligencia(
                providerRegistry.configuredProviderName(),
                provider.providerName(),
                provider.modelName(),
                provider.isAvailable(),
                grafo.isAtivo(),
                grafo.backendNome(),
                rateLimitPerMinute,
                true
        );
    }

    public ChatResultado chat(String pergunta, Long unidadeGestoraId, String bemId, String userId) {
        if (pergunta == null || pergunta.isBlank()) {
            throw new IllegalArgumentException("pergunta obrigatória");
        }
        verificarRateLimit(userId);

        String perguntaMascarada = mascararPii(pergunta.trim());
        List<String> tools = new ArrayList<>();
        List<String> contextos = new ArrayList<>();

        // Tool 1: Resumo somente leitura de patrimônio / UG
        var bens = unidadeGestoraId != null
                ? patrimonioStore.findBensByUg(unidadeGestoraId)
                : patrimonioStore.findAllBens();
        long ativos = bens.stream().filter(b -> !b.isStatusBaixa()).count();
        long baixados = bens.size() - ativos;
        tools.add("patrimonio:resumo_ug");
        contextos.add("RESUMO PATRIMONIAL (UG=" + (unidadeGestoraId != null ? unidadeGestoraId : "TODAS")
                + "): total=" + bens.size() + ", ativos=" + ativos + ", baixados=" + baixados);

        // Tool 2: Detalhe e subgrafo GraphRAG de bem específico (AccessMode.READ)
        if (bemId != null && !bemId.isBlank()) {
            patrimonioStore.findBem(bemId.trim()).ifPresent(b -> {
                tools.add("patrimonio:buscar_bem");
                contextos.add("BEM " + b.getId() + ": situacao=" + b.getSituacao()
                        + ", contaPcasp=" + b.getContaPcasp()
                        + ", baixado=" + b.isStatusBaixa()
                        + ", conservacao=" + b.getEstadoConservacao()
                        + ", dataAquisicao=" + b.getDataAquisicao());
            });
            if (grafo.isAtivo()) {
                var sub = grafo.consultarSubgrafo(bemId.trim(), 2);
                tools.add("neo4j:consultar_subgrafo_read");
                contextos.add("SUBGRAFO NEO4J (bem=" + bemId + "): nos=" + sub.nos().size()
                        + ", arestas=" + sub.arestas().size());
            }
        }

        // Tool 3: Alertas determinísticos do Radar CGE
        var alertas = radarService.detectarAlertas(unidadeGestoraId, null, null);
        tools.add("cge:radar_anomalias");
        if (!alertas.isEmpty()) {
            String topAlertas = alertas.stream().limit(5)
                    .map(a -> "- [" + a.severidade() + "/" + a.categoria() + "] " + a.id() + ": " + a.descricao())
                    .reduce((a, b) -> a + "\n" + b).orElse("");
            contextos.add("ALERTAS RADAR CGE (" + alertas.size() + " no total, top 5):\n" + topAlertas);
        }

        // Tool 4: Pré-validação APLIC TCE-MT quando UG informada e pergunta mencionar TCE/APLIC/remessa
        String low = perguntaMascarada.toLowerCase(Locale.ROOT);
        if (unidadeGestoraId != null && (low.contains("tce") || low.contains("aplic") || low.contains("remessa") || low.contains("critica"))) {
            var criticas = aplicPreValidador.validar(null, unidadeGestoraId, null, RemessaTce.TipoCarga.MENSAL);
            tools.add("tce:pre_validador_aplic");
            contextos.add("PRÉ-VALIDAÇÃO APLIC TCE-MT (UG=" + unidadeGestoraId + "): " + criticas.size() + " críticas encontradas.");
        }

        // Tool 5: RAG Normativo (Decreto MT 194/2015, NBC TSP 07, MCASP, APLIC, Lei 14.133)
        var normas = normativoRag.buscarRelevantes(perguntaMascarada, 3);
        tools.add("rag:normativos_publicos");
        List<String> referenciasNormativas = new ArrayList<>();
        for (var n : normas) {
            referenciasNormativas.add(n.norma() + " (" + n.artigo() + ")");
            contextos.add("NORMATIVO [" + n.codigo() + "] " + n.norma() + " — " + n.artigo() + ": " + n.trecho());
        }

        var resp = providerRegistry.activeProvider().chat(new AiProviderPort.AiChatRequest(
                SYSTEM_PROMPT_COPILOTO,
                perguntaMascarada,
                false,
                contextos
        ));

        registrarAuditoria(userId, unidadeGestoraId, "IA_CHAT", resp, tools, perguntaMascarada);

        return new ChatResultado(
                resp.content(),
                resp.provider(),
                resp.model(),
                resp.fallbackMode(),
                tools,
                referenciasNormativas,
                AVISO_HUMAN_IN_THE_LOOP
        );
    }

    public ClassificacaoPcaspResultado classificarPcasp(String descricaoMaterial, String natureza, String userId) {
        if (descricaoMaterial == null || descricaoMaterial.isBlank()) {
            throw new IllegalArgumentException("descricaoMaterial obrigatória");
        }
        verificarRateLimit(userId);
        String descLimpa = mascararPii(descricaoMaterial.trim());

        // Classificação determinística base alinhada ao MCASP/PCASP + TabelaDepreciacaoPadrao
        SugestaoBase base = inferirPcaspDeterministico(descLimpa, natureza);
        List<String> tools = List.of("pcasp:heuristica_mcasp", "rag:normativos_publicos");

        String justificativa = base.justificativa();
        var provider = providerRegistry.activeProvider();
        AiProviderPort.AiChatResponse aiResp;

        if (!"disabled".equals(provider.providerName())) {
            aiResp = provider.chat(new AiProviderPort.AiChatRequest(
                    "Você é especialista em contabilidade pública (MCASP/PCASP e NBC TSP 07). "
                            + "Valide ou refine em até 3 frases a justificativa técnica para a conta PCASP sugerida.",
                    "Material: " + descLimpa + " | Sugestão base: " + base.contaPcasp()
                            + " (" + base.descricaoConta() + "), vida útil " + base.vidaUtilMeses()
                            + " meses, residual " + base.percentualResidual() + "%.",
                    true,
                    List.of("Ref: MCASP 10ª Ed. Grupo 1.2.3.1.1 / 1.2.3.2.1 e NBC TSP 07.")
            ));
            if (!aiResp.fallbackMode() && aiResp.content() != null && !aiResp.content().isBlank()) {
                justificativa = aiResp.content();
            }
        } else {
            aiResp = new AiProviderPort.AiChatResponse("disabled", "deterministic-only", justificativa, 0, true);
        }

        registrarAuditoria(userId, null, "IA_CLASSIFICAR_PCASP", aiResp, tools, descLimpa);

        return new ClassificacaoPcaspResultado(
                base.contaPcasp(),
                base.descricaoConta(),
                base.vidaUtilMeses(),
                base.percentualResidual(),
                base.depreciavel(),
                base.confianca(),
                justificativa,
                aiResp.provider(),
                aiResp.model(),
                AVISO_HUMAN_IN_THE_LOOP
        );
    }

    public ExtracaoNfResultado extrairNotaFiscal(byte[] fileBytes, String mimeType, Long anexoId, String userId) {
        verificarRateLimit(userId);
        List<String> tools = new ArrayList<>();

        byte[] bytes = fileBytes;
        String mime = mimeType;
        if ((bytes == null || bytes.length == 0) && anexoId != null) {
            BemAnexo anexo = patrimonioStore.findAnexo(anexoId)
                    .orElseThrow(() -> new IllegalArgumentException("anexo não encontrado: " + anexoId));
            var stored = storage.getObject(anexo.getObjectKey())
                    .orElseThrow(() -> new IllegalArgumentException("conteúdo do anexo não encontrado no Silo: " + anexo.getObjectKey()));
            bytes = stored.content();
            mime = anexo.getContentType();
            tools.add("silo:download_anexo");
        }
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("envie um arquivo (PDF/JPG/PNG) ou informe um anexoId válido do Silo");
        }

        tools.add("ia:extracao_multimodal_nf");
        String prompt = """
                Analise o documento fiscal (Nota Fiscal / DANFE) e extraia em JSON os campos disponíveis:
                numeroNotaFiscal, dataEmissao, cnpjFornecedor, razaoSocialFornecedor, valorTotal,
                itens (descricao, quantidade, valorUnitario, numeroSerie, contaPcaspSugerida).
                Não invente dados ilegíveis — use null quando não encontrado.
                """;
        var aiResp = providerRegistry.activeProvider().extractDocument(
                bytes,
                mime != null ? mime : "application/pdf",
                "Você é um extrator estruturado de Notas Fiscais (NF-e/DANFE) para tombamento patrimonial público. Responda em JSON válido.",
                prompt
        );

        registrarAuditoria(userId, null, "IA_EXTRAIR_NF", aiResp, tools,
                "anexoId=" + anexoId + ", mime=" + mime + ", bytes=" + bytes.length);

        return new ExtracaoNfResultado(
                anexoId,
                mime != null ? mime : "application/octet-stream",
                bytes.length,
                aiResp.content(),
                aiResp.provider(),
                aiResp.model(),
                aiResp.fallbackMode(),
                AVISO_HUMAN_IN_THE_LOOP
        );
    }

    public MinutaResultado gerarMinuta(TipoMinuta tipo, String referenciaId, String observacoes, String userId) {
        if (tipo == null) throw new IllegalArgumentException("tipo de minuta obrigatório");
        verificarRateLimit(userId);

        String obsMascarada = mascararPii(observacoes == null ? "" : observacoes.trim());
        List<String> tools = new ArrayList<>();
        List<String> contextos = new ArrayList<>();

        String titulo = switch (tipo) {
            case ATA_INVENTARIO -> "MINUTA DE ATA DE ENCERRAMENTO DE INVENTÁRIO PATRIMONIAL";
            case PARECER_BAIXA -> "MINUTA DE PARECER TÉCNICO DE COMISSÃO PARA BAIXA PATRIMONIAL";
            case NOTA_TECNICA_ANOMALIA -> "MINUTA DE NOTA TÉCNICA DE CONTROLE INTERNO — ANOMALIA PATRIMONIAL";
        };

        if (tipo == TipoMinuta.ATA_INVENTARIO && referenciaId != null && !referenciaId.isBlank()) {
            try {
                Long invId = Long.parseLong(referenciaId.trim());
                patrimonioStore.findInventario(invId).ifPresent(inv -> {
                    var itens = patrimonioStore.findItensByInventario(invId);
                    tools.add("patrimonio:buscar_inventario");
                    contextos.add("Inventário #" + inv.getId() + " | UG=" + inv.getUnidadeGestoraId()
                            + " | Exercício=" + inv.getExercicio()
                            + " | Portaria=" + inv.getNumeroPortaria()
                            + " | Situação=" + inv.getSituacao()
                            + " | Itens conferidos=" + itens.size());
                });
            } catch (NumberFormatException ignored) {}
        } else if (referenciaId != null && !referenciaId.isBlank()) {
            patrimonioStore.findBem(referenciaId.trim()).ifPresent(b -> {
                tools.add("patrimonio:buscar_bem");
                contextos.add("Bem Patrimonial: " + b.getId()
                        + " | Situação=" + b.getSituacao()
                        + " | Conservação=" + b.getEstadoConservacao()
                        + " | Inservibilidade=" + b.getClassificacaoInservibilidade()
                        + " | Conta PCASP=" + b.getContaPcasp()
                        + " | Processo=" + b.getProcessoAdministrativo());
            });
        }

        var normas = normativoRag.buscarRelevantes(tipo.name() + " " + obsMascarada, 3);
        tools.add("rag:normativos_publicos");
        for (var n : normas) {
            contextos.add("NORMA: " + n.norma() + " (" + n.artigo() + ") — " + n.trecho());
        }

        String rascunhoBase = montarMinutaDeterministica(titulo, tipo, referenciaId, obsMascarada, contextos);
        var provider = providerRegistry.activeProvider();
        AiProviderPort.AiChatResponse aiResp;
        String textoFinal;

        if (!"disabled".equals(provider.providerName())) {
            aiResp = provider.chat(new AiProviderPort.AiChatRequest(
                    SYSTEM_PROMPT_COPILOTO + "\nRedija uma minuta formal em Markdown pronta para revisão de servidor público.",
                    "Redija: " + titulo + "\nReferência: " + referenciaId + "\nObservações adicionais: " + obsMascarada,
                    false,
                    contextos
            ));
            textoFinal = (!aiResp.fallbackMode() && aiResp.content() != null && !aiResp.content().isBlank())
                    ? aiResp.content()
                    : rascunhoBase;
        } else {
            aiResp = new AiProviderPort.AiChatResponse("disabled", "deterministic-only", rascunhoBase, 0, true);
            textoFinal = rascunhoBase;
        }

        registrarAuditoria(userId, null, "IA_MINUTA_" + tipo.name(), aiResp, tools,
                "tipo=" + tipo + ", ref=" + referenciaId + ", obs=" + obsMascarada);

        return new MinutaResultado(
                tipo.name(),
                titulo,
                textoFinal,
                aiResp.provider(),
                aiResp.model(),
                aiResp.fallbackMode(),
                AVISO_HUMAN_IN_THE_LOOP
        );
    }

    /**
     * Mascara CPFs (com ou sem pontuação) usando {@link LgpdCpfMasker} antes de enviar texto a qualquer LLM.
     */
    public static String mascararPii(String texto) {
        if (texto == null || texto.isBlank()) return texto;
        Matcher m = CPF_REGEX.matcher(texto);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String masked = LgpdCpfMasker.mask(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(masked != null ? masked : "***.***.***-**"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private void verificarRateLimit(String userId) {
        String keyUser = (userId == null || userId.isBlank()) ? "anon" : userId;
        String redisKey = "ratelimit:ia:" + keyUser;
        try {
            if (redisTemplate != null) {
                Long count = redisTemplate.opsForValue().increment(redisKey);
                if (count != null && count == 1L) {
                    redisTemplate.expire(redisKey, Duration.ofMinutes(1));
                }
                if (count != null && count > rateLimitPerMinute) {
                    throw new AiRateLimitExceededException(
                            "Limite de requisições de IA excedido (" + rateLimitPerMinute + " req/min por usuário).");
                }
                return;
            }
        } catch (AiRateLimitExceededException ex) {
            throw ex;
        } catch (Exception e) {
            log.debug("Redis indisponível para rate limit de IA; aplicando contador local em memória.");
        }

        long minuteBucket = Instant.now().getEpochSecond() / 60;
        WindowCounter wc = localRateLimiter.compute(keyUser, (k, cur) ->
                (cur == null || cur.minute != minuteBucket) ? new WindowCounter(minuteBucket) : cur);
        if (wc.count.incrementAndGet() > rateLimitPerMinute) {
            throw new AiRateLimitExceededException(
                    "Limite de requisições de IA excedido (" + rateLimitPerMinute + " req/min por usuário).");
        }
    }

    private void registrarAuditoria(String userId, Long ugId, String operacao,
                                    AiProviderPort.AiChatResponse resp, List<String> tools, String promptMascarado) {
        try {
            if (aiAuditRepository != null) {
                String corrId = MDC.get("correlationId");
                String promptTrunc = promptMascarado != null && promptMascarado.length() > 1000
                        ? promptMascarado.substring(0, 1000) : promptMascarado;
                aiAuditRepository.save(new AiAuditEvent(
                        userId != null ? userId : "sistema",
                        ugId,
                        corrId,
                        operacao,
                        resp.provider(),
                        resp.model(),
                        resp.fallbackMode(),
                        tools,
                        promptTrunc,
                        resp.estimatedTokens(),
                        Instant.now()
                ));
            }
        } catch (Exception e) {
            log.debug("Falha ao gravar ai_audit_events no MongoDB (ignorado): {}", e.getMessage());
        }
    }

    private static SugestaoBase inferirPcaspDeterministico(String desc, String natureza) {
        String s = (desc + " " + (natureza == null ? "" : natureza)).toLowerCase(Locale.ROOT);
        if (s.contains("terreno") || s.contains("gleba") || s.contains("lote")) {
            return new SugestaoBase("1.2.3.2.1.01.02", "Terrenos e Glebas", 0, BigDecimal.ZERO, false, 0.94,
                    "Imóvel caracterizado como terreno/gleba — conta PCASP 1.2.3.2.1.01.02 (não depreciável conforme NBC TSP 07).");
        }
        if (s.contains("edificio") || s.contains("edifício") || s.contains("predio") || s.contains("prédio")
                || s.contains("imovel") || s.contains("imóvel") || s.contains("escola") || s.contains("hospital")) {
            return new SugestaoBase("1.2.3.2.1.01.01", "Edifícios e Bens de Uso Especial", 600, new BigDecimal("10.00"), true, 0.91,
                    "Edificação de uso especial público — conta PCASP 1.2.3.2.1.01.01, vida útil padrão de 50 anos (600 meses) e residual de 10%.");
        }
        if (s.contains("notebook") || s.contains("computador") || s.contains("desktop") || s.contains("servidor")
                || s.contains("monitor") || s.contains("switch") || s.contains("impressora") || s.contains("scanner") || s.contains("tic")) {
            return new SugestaoBase("1.2.3.1.1.02.01", "Equipamentos de Processamento de Dados (TIC)", 60, new BigDecimal("10.00"), true, 0.95,
                    "Equipamento de Tecnologia da Informação e Comunicação — conta PCASP 1.2.3.1.1.02.01, vida útil padrão de 5 anos (60 meses) e residual de 10% (MCASP/STN).");
        }
        if (s.contains("veiculo") || s.contains("veículo") || s.contains("carro") || s.contains("caminhonete")
                || s.contains("pick-up") || s.contains("hilux") || s.contains("moto") || s.contains("onibus") || s.contains("ônibus") || s.contains("ambulancia")) {
            return new SugestaoBase("1.2.3.1.1.04.02", "Veículos Diversos", 60, new BigDecimal("20.00"), true, 0.93,
                    "Veículo de frota pública — conta PCASP 1.2.3.1.1.04.02, vida útil padrão de 5 anos (60 meses) e valor residual de 20%.");
        }
        if (s.contains("mesa") || s.contains("cadeira") || s.contains("armario") || s.contains("armário")
                || s.contains("estante") || s.contains("mobiliario") || s.contains("mobiliário") || s.contains("balcao")) {
            return new SugestaoBase("1.2.3.1.1.03.01", "Mobiliário em Geral", 120, new BigDecimal("10.00"), true, 0.92,
                    "Mobiliário administrativo permanente — conta PCASP 1.2.3.1.1.03.01, vida útil padrão de 10 anos (120 meses) e residual de 10%.");
        }
        return new SugestaoBase("1.2.3.1.1.01.01", "Máquinas, Aparelhos, Equipamentos e Ferramentas", 120, new BigDecimal("10.00"), true, 0.80,
                "Classificação geral para máquinas, aparelhos e equipamentos permanentes — conta PCASP 1.2.3.1.1.01.01, vida útil padrão de 10 anos (120 meses) e residual de 10%.");
    }

    private static String montarMinutaDeterministica(String titulo, TipoMinuta tipo, String refId,
                                                     String obs, List<String> contextos) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(titulo).append("\n\n");
        sb.append("> **AVISO OBRIGATÓRIO:** ").append(AVISO_HUMAN_IN_THE_LOOP).append("\n\n");
        sb.append("- **Data de Geração:** ").append(LocalDate.now()).append("\n");
        sb.append("- **Tipo:** ").append(tipo.name()).append("\n");
        if (refId != null && !refId.isBlank()) {
            sb.append("- **Referência:** `").append(refId).append("`\n");
        }
        sb.append("\n## 1. Dados e Contexto Verificados\n");
        for (String c : contextos) {
            sb.append("- ").append(c).append("\n");
        }
        if (obs != null && !obs.isBlank()) {
            sb.append("\n## 2. Observações da Unidade\n").append(obs).append("\n");
        }
        sb.append("\n## 3. Encaminhamento Sugerido\n");
        sb.append("Submete-se a presente minuta à revisão técnica, conferência documental e deliberação da autoridade competente.\n\n");
        sb.append("---\n_Assinatura do Presidente da Comissão / Servidor Responsável: ___________________________\n");
        return sb.toString();
    }

    private record SugestaoBase(String contaPcasp, String descricaoConta, int vidaUtilMeses,
                                BigDecimal percentualResidual, boolean depreciavel, double confianca,
                                String justificativa) {}

    private static final class WindowCounter {
        final long minute;
        final AtomicInteger count = new AtomicInteger(0);
        WindowCounter(long minute) { this.minute = minute; }
    }

    public enum TipoMinuta { ATA_INVENTARIO, PARECER_BAIXA, NOTA_TECNICA_ANOMALIA }

    public record StatusInteligencia(
            String providerConfigurado,
            String providerAtivo,
            String modeloAtivo,
            boolean iaDisponivel,
            boolean neo4jAtivo,
            String neo4jBackend,
            int rateLimitIaPorMinuto,
            boolean humanInTheLoopSomenteLeitura
    ) {}

    public record ChatResultado(
            String resposta,
            String provider,
            String model,
            boolean modoDegradado,
            List<String> toolsAcionadas,
            List<String> referenciasNormativas,
            String avisoGovernanca
    ) {}

    public record ClassificacaoPcaspResultado(
            String contaPcaspSugerida,
            String descricaoConta,
            int vidaUtilMesesSugerida,
            BigDecimal percentualResidualSugerido,
            boolean depreciavel,
            double confianca,
            String justificativa,
            String provider,
            String model,
            String avisoGovernanca
    ) {}

    public record ExtracaoNfResultado(
            Long anexoId,
            String mimeType,
            int tamanhoBytes,
            String dadosExtraidosJson,
            String provider,
            String model,
            boolean modoDegradado,
            String avisoGovernanca
    ) {}

    public record MinutaResultado(
            String tipo,
            String titulo,
            String conteudoMarkdown,
            String provider,
            String model,
            boolean modoDegradado,
            String avisoGovernanca
    ) {}

    public static class AiRateLimitExceededException extends RuntimeException {
        public AiRateLimitExceededException(String msg) { super(msg); }
    }
}
