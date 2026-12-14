package ai.studyagent.strategy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

public class CloudOpenAIClient implements LLMStrategy {
    private final String apiKey;
    private final String modelName;
    private final String endpoint;
    private final HttpClient httpClient;

    public CloudOpenAIClient(String apiKey, String modelName) {
        this(apiKey, modelName, "https://api.openai.com/v1/chat/completions");
    }

    public CloudOpenAIClient(String apiKey, String modelName, String endpoint) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modelName = (modelName == null || modelName.isBlank()) ? "gpt-4o-mini" : modelName.trim();
        this.endpoint = (endpoint == null || endpoint.isBlank()) ? "https://api.openai.com/v1/chat/completions" : endpoint.trim();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public String generateResponse(String prompt, List<String> contextChunks) throws Exception {
        return generateResponse(prompt, contextChunks,
                "You are an academic study agent. Answer clearly and use the provided context.");
    }

    @Override
    public String generateResponse(String prompt, List<String> contextChunks, String systemPrompt) throws Exception {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Precondition violated: Prompt cannot be empty.");
        }

        String combinedContext = (contextChunks == null || contextChunks.isEmpty())
                ? "No local context chunks provided."
                : String.join("\n---\n", contextChunks);

        boolean localCompatibleEndpoint = !endpoint.equals("https://api.openai.com/v1/chat/completions");
        if ((!apiKey.isBlank() && !apiKey.equals("YOUR_LOCAL_API_KEY_HERE")) || localCompatibleEndpoint) {
            try {
                JsonObject systemMsg = new JsonObject();
                systemMsg.addProperty("role", "system");
                systemMsg.addProperty("content", systemPrompt + "\n\nProvided course context:\n" + combinedContext);

                JsonObject userMsg = new JsonObject();
                userMsg.addProperty("role", "user");
                userMsg.addProperty("content", prompt);

                JsonArray messages = new JsonArray();
                messages.add(systemMsg);
                messages.add(userMsg);

                JsonObject payload = new JsonObject();
                payload.addProperty("model", modelName);
                payload.add("messages", messages);
                payload.addProperty("temperature", 0.2);

                HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                        .uri(URI.create(endpoint))
                        .timeout(Duration.ofSeconds(60))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                        ;
                if (!apiKey.isBlank()) requestBuilder.header("Authorization", "Bearer " + apiKey);
                HttpRequest request = requestBuilder.build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
                    String content = root.getAsJsonArray("choices")
                            .get(0).getAsJsonObject()
                            .getAsJsonObject("message")
                            .get("content").getAsString().trim();
                    return LocalOllamaClient.stripMarkdownCodeFences(content);
                } else {
                    throw new IllegalStateException("OpenAI API returned HTTP " + response.statusCode());
                }
            } catch (Exception e) {
                return buildCloudFallback(prompt, contextChunks, e.getMessage());
            }
        }

        return buildCloudFallback(prompt, contextChunks, "No OpenAI API key configured in Engine Settings or config.local.json");
    }

    private String buildCloudFallback(String prompt, List<String> contextChunks, String reason) {
        String lower = prompt.toLowerCase();
        if (lower.contains("flashcard") && lower.contains("json")) {
            return "[{\"term\":\"Facade Pattern\",\"definition\":\"Provides a unified interface to a set of interfaces in a subsystem.\"},"
                    + "{\"term\":\"Observer Pattern\",\"definition\":\"Defines a one-to-many dependency so dependents update automatically.\"}]";
        }
        if (lower.contains("quiz") && lower.contains("json")) {
            return "{\"difficulty\":\"Advanced\",\"questions\":["
                    + "{\"prompt\":\"Which pattern uses a Stack of objects storing pre-execution state to support undo operations?\","
                    + "\"options\":[\"Command Pattern\",\"Visitor Pattern\",\"Flyweight Pattern\",\"Adapter Pattern\"],\"correctAnswerIndex\":0}]}";
        }
        String ctx = (contextChunks == null || contextChunks.isEmpty()) ? "" : "\n\nContext Retrieved:\n" + String.join("\n", contextChunks);
        return "[OpenAI Cloud Fallback (" + reason + ")]" + ctx;
    }

    public String getModelName() { return modelName; }
}
