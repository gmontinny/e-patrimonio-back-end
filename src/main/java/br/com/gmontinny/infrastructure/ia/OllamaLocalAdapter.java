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
 * Adaptador Ollama (On-Premise / Self-Hosted) via API REST nativa {@code /api/chat}.
 * Garante soberania total dos dados públicos (zero dados enviados à nuvem externa).
 */
@Component("ollamaAiProvider")
public class OllamaLocalAdapter implements AiProviderPort {

    private static final Logger log = LoggerFactory.getLogger(OllamaLocalAdapter.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String chatModel;
    private final String visionModel;

    public OllamaLocalAdapter(
            ObjectMapper objectMapper,
            @Value("${ai.ollama.base-url:http://localhost:11434}") String baseUrl,
            @Value("${ai.ollama.chat-model:qwen2.5:14b}") String chatModel,
            @Value("${ai.ollama.vision-model:qwen2.5vl:7b}") String visionModel) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(120));
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.chatModel = chatModel;
        this.visionModel = visionModel;
    }

    @Override
    public String providerName() {
        return "ollama";
    }

    @Override
    public String modelName() {
        return chatModel;
    }

    @Override
    public boolean isAvailable() {
        try {
            var shortFactory = new SimpleClientHttpRequestFactory();
            shortFactory.setConnectTimeout(Duration.ofSeconds(2));
            shortFactory.setReadTimeout(Duration.ofSeconds(2));
            String resp = RestClient.builder().requestFactory(shortFactory).build()
                    .get().uri(baseUrl + "/api/tags").retrieve().body(String.class);
            return resp != null && resp.contains("models");
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public AiChatResponse chat(AiChatRequest request) {
        String userContent = buildUserPromptWithContext(request.userPrompt(), request.contextBlocks());
        Map<String, Object> payload = Map.of(
                "model", chatModel,
                "stream", false,
                "messages", List.of(
                        Map.of("role", "system", "content", request.systemPrompt()),
                        Map.of("role", "user", "content", userContent)
                )
        );
        return invokeOllama(chatModel, payload, userContent);
    }

    @Override
    public AiChatResponse extractDocument(byte[] fileBytes, String mimeType, String systemPrompt, String userPrompt) {
        String b64 = Base64.getEncoder().encodeToString(fileBytes);
        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", userPrompt);
        if (mimeType != null && mimeType.startsWith("image/")) {
            userMsg.put("images", List.of(b64));
        }
        Map<String, Object> payload = Map.of(
                "model", visionModel,
                "stream", false,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        userMsg
                )
        );
        return invokeOllama(visionModel, payload, userPrompt);
    }

    private AiChatResponse invokeOllama(String model, Map<String, Object> payload, String promptRef) {
        try {
            String raw = restClient.post()
                    .uri(baseUrl + "/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(raw);
            String text = root.path("message").path("content").asString("");
            int evalTokens = root.path("eval_count").asInt(0) + root.path("prompt_eval_count").asInt(0);
            int tokens = evalTokens > 0 ? evalTokens : Math.max(1, (promptRef.length() + text.length()) / 4);
            return new AiChatResponse("ollama", model, text, tokens, false);
        } catch (Exception e) {
            log.warn("Falha ao consultar Ollama em {}: {}", baseUrl, e.getMessage());
            return new AiChatResponse("ollama", model,
                    "Ollama indisponível em " + baseUrl + " (" + e.getMessage()
                            + "). Resposta gerada em modo degradado com base apenas nas evidências determinísticas.",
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
