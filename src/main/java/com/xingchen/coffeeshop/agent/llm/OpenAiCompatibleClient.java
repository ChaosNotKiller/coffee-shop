package com.xingchen.coffeeshop.agent.llm;

import com.xingchen.coffeeshop.common.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class OpenAiCompatibleClient {
    private final ObjectMapper json;
    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${coffee.agent.enabled}") private boolean enabled;
    @Value("${coffee.agent.provider:auto}") private String provider;
    @Value("${coffee.agent.base-url}") private String baseUrl;
    @Value("${coffee.agent.api-key}") private String apiKey;
    @Value("${coffee.agent.model}") private String model;
    @Value("${coffee.agent.timeout-seconds}") private int timeoutSeconds;
    @Value("${coffee.agent.send-thinking-flag:true}") private boolean sendThinkingFlag;



    public OpenAiCompatibleClient(ObjectMapper json) {
        this.json = json;
    }


    public JsonNode complete(List<Object> messages, List<Map<String, Object>> tools) {
        if (!enabled) {
            throw new BizException(503, "Agent已关闭");
        }
        if (apiKey.isBlank()) {
            throw new BizException(503, "未配置 OPENAI_API_KEY");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("tools", tools);
        body.put("tool_choice", "auto");
        body.put("stream", false);

        if (useBailianExtensions() && sendThinkingFlag) {
            body.put("enable_thinking", false);
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(chatCompletionsUri())
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Authorization", "Bearer " + apiKey.strip())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw failure(response.statusCode(), response.body());
            }
            JsonNode root = json.readTree(response.body());
            if (root.hasNonNull("error")) {
                throw failure(200, root.path("error").toString());
            }
            JsonNode answer = root.path("choices").path(0).path("message");
            if (!answer.isObject() || !"assistant".equals(answer.path("role").asString(""))) {
                throw new BizException(502, "模型服务返回的消息格式异常");
            }
            return answer;
        } catch (HttpTimeoutException e) {
            throw new BizException(504, "模型服务调用超时，请稍后再试");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(503, "模型服务调用中断，请重试");
        } catch (IOException e) {
            throw new BizException(502, "模型服务调用失败，请检查网络与接口地址");
        } catch (BizException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BizException(502, "模型服务调用失败，请检查提供商、模型配置或稍后重试");
        }


    }


    private URI chatCompletionsUri() {
        String url = baseUrl.strip().replaceAll("/+$", "");
        if (!url.endsWith("/chat/completions")) {
            url += "/chat/completions";
        }
        return URI.create(url);
    }

    private boolean useBailianExtensions() {
        String selected = provider == null ? "auto" : provider.strip().toLowerCase(Locale.ROOT);
        return switch (selected) {
            case "bailian", "dashscope" -> true;
            case "auto", "" -> isBailianBaseUrl(baseUrl);
            default -> false;
        };
    }
    //根据url判断模型
    static boolean isBailianBaseUrl(String value) {
        try {
            String host = URI.create(value.strip()).getHost();
            if (host == null) {
                return false;
            }
            host = host.toLowerCase(Locale.ROOT);
            return "dashscope.aliyuncs.com".equals(host) || "dashscope-intl.aliyuncs.com".equals(host);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private BizException failure(int status, String body) {
        String error = body == null ? "" : body.toLowerCase(Locale.ROOT);
        String reason;
        if (status == 401 || error.contains("invalidapikey") || error.contains("invalid_api_key")) {
            reason = "API Key 无效或已失效";
        } else if (status == 402 || error.contains("quota") || error.contains("arrear")
                || error.contains("overdue") || error.contains("balance") || error.contains("欠费")) {
            reason = "账户欠费或额度不足，请检查余额与可用额度";
        } else if (status == 403 || status == 404) {
            reason = "请检查模型名称、访问权限和接口地址";
        } else if (status == 429) {
            reason = "请求过于频繁，请稍后再试";
        } else if (status == 408 || status == 504) {
            reason = "请求超时，请稍后再试";
        } else {
            reason = "请检查请求参数或稍后重试";
        }
        return new BizException(502, "模型服务调用失败（HTTP " + status + "），" + reason);
    }
}
