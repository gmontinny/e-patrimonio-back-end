package br.com.gmontinny.infrastructure.ia;

import br.com.gmontinny.application.ia.AiProviderPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.*;

/**
 * Adaptador Google Gemini API / Vertex AI via Spring {@link RestClient} (zero conflito Jackson 2/3).
 * Suporta modelos {@code gemini-2.5-pro} (raciocínio complexo/minutas) e {@code gemini-2.5-flash}
 * (classificação PCASP e extração multimodal de PDF/imagens de Notas Fiscais).
 */
@Component("geminiAiProvider")
public class GeminiVertexAdapter implements AiProviderPort {

    private static final Logger log = LoggerFactory.getLogger(GeminiVertexAdapter.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String chatModel;
    private final String fastModel;

    public GeminiVertexAdapter(
            ObjectMapper objectMapper,
            @Value("${ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${ai.gemini.api-key:}") String apiKey,
            @Value("${ai.gemini.chat-model:gemini-2.5-pro}") String chatModel,
            @Value("${ai.gemini.fast-model:gemini-2.5-flash}") String fastModel) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(90));
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.chatModel = chatModel;
        this.fastModel = fastModel;
    }

    @Override
    public String providerName() {
        return "gemini";
    }

    @Override
    public String modelName() {
        return chatModel;
    }

    @Override
    public boolean isAvailable() {
        return !apiKey.isBlank();
    }

    @Override
    public AiChatResponse chat(AiChatRequest request) {
        String model = request.fastModel() ? fastModel : chatModel;
        if (!isAvailable()) {
            return new AiChatResponse("gemini", model,
                    "Provedor Gemini selecionado, porém GEMINI_API_KEY não configurada (configure via Vault ou .env).",
                    0, true);
        }
        String userContent = buildUserPromptWithContext(request.userPrompt(), request.contextBlocks());
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", request.systemPrompt()))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userContent))))
        );
        return invokeGemini(model, body, userContent);
    }

    @Override
    public AiChatResponse extractDocument(byte[] fileBytes, String mimeType, String systemPrompt, String userPrompt) {
        if (!isAvailable()) {
            return new AiChatResponse("gemini", fastModel,
                    "Provedor Gemini selecionado, porém GEMINI_API_KEY não configurada (configure via Vault ou .env).",
                    0, true);
        }
        String safeMime = (mimeType == null || mimeType.isBlank()) ? "application/pdf" : mimeType;
        String b64 = Base64.getEncoder().encodeToString(fileBytes);
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(
                                Map.of("inlineData", Map.of("mimeType", safeMime, "data", b64)),
                                Map.of("text", userPrompt)
                        )
                ))
        );
        return invokeGemini(fastModel, body, userPrompt);
    }

    private AiChatResponse invokeGemini(String model, Map<String, Object> body, String promptRef) {
        try {
            String uri = baseUrl + "/models/" + model + ":generateContent";
            String raw = restClient.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-goog-api-key", apiKey)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(raw);
            StringBuilder text = new StringBuilder();
            JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
            if (parts.isArray()) {
                for (JsonNode p : parts) {
                    if (p.has("text")) text.append(p.get("text").asString());
                }
            }
            int totalTokens = root.path("usageMetadata").path("totalTokenCount").asInt(0);
            int tokens = totalTokens > 0 ? totalTokens : Math.max(1, (promptRef.length() + text.length()) / 4);
            return new AiChatResponse("gemini", model, text.toString(), tokens, false);
        } catch (Exception e) {
            log.warn("Falha ao consultar Google Gemini ({}): {}", model, e.getMessage());
            return new AiChatResponse("gemini", model,
                    "Falha na comunicação com Google Gemini (" + e.getMessage()
                            + "). Retornando evidências determinísticas locais.",
                    Math.max(1, promptRef.length() / 4), true);
        }
    }

    private static String buildUserPromptWithContext(String userPrompt, List<String> contextBlocks) {
        if (contextBlocks == null || contextBlocks.isEmpty()) return userPrompt;
        return "CONTEXTO VERIFICADO DO SISTEMA (SOMENTE LEITURA):\n"
                + String.join("\n---\n", contextBlocks)
                + "\n\nSOLICITAÇÃO DO SERVIDOR:\n" + userPrompt;
    }
}
