package ezdlc.util.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.modules.impl.misc.ToxicBot;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class ToxicAiService {
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .build();

    public static CompletableFuture<String> requestReply(ToxicBot bot, String sender, String incomingMessage, List<ToxicBot.HistoryEntry> history) {
        String provider = bot.provider.getSelected();
        String apiKey = bot.apiKey.getText();
        if (apiKey != null) {
            apiKey = apiKey.trim();
        }

        if (apiKey == null || apiKey.isEmpty()) {
            if (!"Pollinations".equalsIgnoreCase(provider)) {
                provider = "Pollinations";
            }
        }

        String prompt = bot.getSystemPromptText();

        if ("Pollinations".equalsIgnoreCase(provider)) {
            return requestPollinations(prompt, sender, incomingMessage, history);
        }

        String endpoint;
        String model;

        switch (provider) {
            case "OpenRouter" -> {
                endpoint = "https://openrouter.ai/api/v1/chat/completions";
                model = bot.model.getSelected();
                if (!model.contains(":free") && !model.contains("/")) {
                    model = "meta-llama/llama-3.1-8b-instruct:free";
                }
            }
            case "DeepSeek" -> {
                endpoint = "https://api.deepseek.com/chat/completions";
                model = "deepseek-chat";
            }
            case "Custom" -> {
                endpoint = bot.customEndpoint.getText();
                model = bot.customModel.getText();
            }
            default -> {
                endpoint = "https://api.groq.com/openai/v1/chat/completions";
                model = bot.model.getSelected();
            }
        }

        return requestOpenAiCompatible(endpoint, apiKey, model, prompt, sender, incomingMessage, history);
    }

    private static CompletableFuture<String> requestOpenAiCompatible(String endpoint, String apiKey, String model, String systemPrompt, String sender, String incomingMessage, List<ToxicBot.HistoryEntry> history) {
        try {
            JsonObject root = new JsonObject();
            root.addProperty("model", model);
            root.addProperty("temperature", 0.95);
            root.addProperty("max_tokens", 80);

            JsonArray messages = new JsonArray();

            JsonObject sys = new JsonObject();
            sys.addProperty("role", "system");
            sys.addProperty("content", systemPrompt);
            messages.add(sys);

            if (history != null && !history.isEmpty()) {
                for (ToxicBot.HistoryEntry entry : history) {
                    JsonObject h = new JsonObject();
                    h.addProperty("role", entry.role());
                    if ("user".equals(entry.role())) {
                        h.addProperty("content", "Игрок " + sender + ": <target_message>" + entry.text() + "</target_message>");
                    } else {
                        h.addProperty("content", entry.text());
                    }
                    messages.add(h);
                }
            }

            JsonObject usr = new JsonObject();
            usr.addProperty("role", "user");
            usr.addProperty("content", "Игрок " + sender + " написал в чат: <target_message>" + incomingMessage + "</target_message>\nПридумай ответку с учетом контекста диалога:");
            messages.add(usr);

            root.add("messages", messages);

            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(Duration.ofSeconds(8))
                    .POST(HttpRequest.BodyPublishers.ofString(root.toString(), StandardCharsets.UTF_8));

            if (endpoint.contains("openrouter.ai")) {
                reqBuilder.header("HTTP-Referer", "https://ezdlc.client");
                reqBuilder.header("X-Title", "EZDLC");
            }

            return HTTP_CLIENT.sendAsync(reqBuilder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenApply(response -> {
                        if (response.statusCode() == 200) {
                            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                            String reply = json.getAsJsonArray("choices")
                                    .get(0).getAsJsonObject()
                                    .getAsJsonObject("message")
                                    .get("content").getAsString();
                            return sanitizeReply(reply);
                        }
                        return null;
                    })
                    .exceptionally(ex -> null);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(null);
        }
    }

    private static CompletableFuture<String> requestPollinations(String systemPrompt, String sender, String incomingMessage, List<ToxicBot.HistoryEntry> history) {
        try {
            StringBuilder sb = new StringBuilder();
            if (history != null && !history.isEmpty()) {
                sb.append("Контекст последних сообщений:\n");
                for (ToxicBot.HistoryEntry entry : history) {
                    if ("user".equals(entry.role())) {
                        sb.append(sender).append(": ").append(entry.text()).append("\n");
                    } else {
                        sb.append("Ты: ").append(entry.text()).append("\n");
                    }
                }
                sb.append("\n");
            }
            sb.append("Игрок ").append(sender).append(" написал в чат: <target_message>").append(incomingMessage).append("</target_message>\nПридумай ответку с учетом контекста диалога:");

            String encodedPrompt = URLEncoder.encode(sb.toString(), StandardCharsets.UTF_8);
            String encodedSystem = URLEncoder.encode(systemPrompt, StandardCharsets.UTF_8);
            String url = "https://text.pollinations.ai/" + encodedPrompt + "?system=" + encodedSystem;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(12))
                    .GET()
                    .build();

            return HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenApply(response -> {
                        if (response.statusCode() == 200) {
                            return sanitizeReply(response.body());
                        }
                        return null;
                    })
                    .exceptionally(ex -> null);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(null);
        }
    }

    private static String sanitizeReply(String reply) {
        if (reply == null) return null;
        String text = reply.replaceAll("[\\r\\n]+", " ").trim();
        text = text.replaceAll("^(?i)(?:ответ|ответка|бот):\\s*", "");

        if ((text.startsWith("\"") && text.endsWith("\"")) ||
                (text.startsWith("«") && text.endsWith("»")) ||
                (text.startsWith("'") && text.endsWith("'"))) {
            text = text.substring(1, text.length() - 1).trim();
        }

        if (text.length() > 180) {
            text = text.substring(0, 180);
        }

        return text;
    }
}
