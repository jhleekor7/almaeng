package com.almaeng.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ConditionalOnProperty(prefix = "almaeng.ai", name = "enabled", havingValue = "true")
@Component
public class AiClient {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AiClient.class);

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final String apiKey;
    private final String model;

    public AiClient(
            @Value("${almaeng.ai.base-url}") String baseUrl,
            @Value("${almaeng.ai.api-key:}") String apiKey,
            @Value("${almaeng.ai.model:}") String model,
            JsonMapper jsonMapper
    ) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
        this.apiKey = apiKey;
        this.model = model;
        this.jsonMapper = jsonMapper;
    }

    /**
     * OpenAI 호환 Chat Completions API를 호출해 개념 노드와 관계를 생성한다.
     */
    public AiMindmapResult generate(String sourceText, int nodeCount) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI API 키가 설정되지 않았습니다."
            );
        }

        if (model == null || model.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI 모델이 설정되지 않았습니다."
            );
        }

        String systemPrompt = """
                당신은 학습 개념 마인드맵을 만드는 교육용 AI입니다.
                사용자가 입력한 주제를 학습하기 쉽도록 핵심 개념과 개념 사이의 관계로 나누세요.

                반드시 JSON 객체만 반환하세요. 마크다운이나 JSON 외의 설명은 출력하지 마세요.
                다음 형식을 사용하세요.
                {
                  "nodes": [
                    {
                      "conceptName": "개념 이름",
                      "description": "개념에 대한 간결하고 정확한 설명"
                    }
                  ],
                  "edges": [
                    {
                      "sourceConcept": "출발 개념 이름",
                      "targetConcept": "도착 개념 이름",
                      "relationshipLabel": "두 개념의 관계"
                    }
                  ]
                }

                nodes는 정확히 요청한 개수로 생성하세요.
                nodes 배열의 첫 번째 항목은 반드시 사용자가 입력한 학습 주제를 그대로 conceptName에 사용하세요.
                입력 주제를 띄어쓰기, 조사, 표현 등을 바꿔 쓰지 마세요.
                개념 이름은 모두 서로 달라야 합니다.
                각 edge의 sourceConcept과 targetConcept은 nodes에 실제 존재하는 이름이어야 합니다.
                자기 자신을 연결하는 edge는 만들지 마세요.
                """;

        String userPrompt = """
                학습 주제: %s
                생성할 개념 노드 수: %d개

                첫 번째 노드의 conceptName은 아래 학습 주제 문자열과 정확히 같아야 합니다: "%s"
                대학생이 개념의 큰 흐름을 이해할 수 있도록 주제에 맞는 마인드맵을 생성하세요.
                """.formatted(sourceText, nodeCount, sourceText);

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                )
        );

        try {
            JsonNode response = requestCompletion(requestBody);

            if (response == null) {
                throw new IllegalStateException("AI 응답이 비어 있습니다.");
            }

            String content = response
                    .path("choices")
                    .path(0)
                    .path("message")
                    .path("content")
                    .asText("");

            if (content.isBlank()) {
                throw new IllegalStateException("AI 응답에 생성 결과가 없습니다.");
            }

            return parseResult(content, nodeCount);
        } catch (RestClientException exception) {
            if (exception instanceof RestClientResponseException responseException) {
                log.warn("Gemini API request failed: HTTP {}", responseException.getStatusCode().value());
            } else {
                log.warn("Gemini API request failed: {}", exception.getClass().getSimpleName());
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "AI API 호출에 실패했습니다."
            );
        } catch (JacksonException | IllegalStateException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "AI 응답을 마인드맵 데이터로 변환하지 못했습니다."
            );
        }
    }

    public record QuizDraft(String question, String explanation, List<String> options, int correctIndex) { }

    public QuizDraft generateQuiz(String concept, String description) {
        if (apiKey == null || apiKey.isBlank() || model == null || model.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI 설정이 필요합니다.");
        }
        String prompt = """
                다음 학습 개념을 이해했는지 확인하는 한국어 객관식 문제 한 개를 만드세요.
                JSON 객체만 반환하세요. options는 서로 다른 선택지 4개이고 correctIndex는
                정답의 0부터 시작하는 인덱스입니다. explanation에 정답 이유를 쓰세요.
                형식은 {"question":"문제", "explanation":"해설", "options":["가","나","다","라"], "correctIndex":0} 입니다.
                개념: %s
                설명: %s
                """.formatted(concept, description == null ? "" : description);
        try {
            JsonNode response = requestCompletion(Map.of(
                    "model", model,
                    "response_format", Map.of("type", "json_object"),
                    "messages", List.of(Map.of("role", "user", "content", prompt))));
            String content = response == null ? "" : response.path("choices").path(0)
                    .path("message").path("content").asText("");
            JsonNode draft = jsonMapper.readTree(content);
            String question = draft.path("question").asText("").strip();
            String explanation = draft.path("explanation").asText("").strip();
            JsonNode optionsJson = draft.path("options");
            int correctIndex = draft.path("correctIndex").asInt(-1);
            List<String> options = new ArrayList<>();
            if (!optionsJson.isArray() || optionsJson.size() != 4 || correctIndex < 0 || correctIndex >= 4) {
                throw new IllegalStateException("Invalid quiz structure");
            }
            for (JsonNode option : optionsJson) {
                String text = option.asText("").strip();
                if (text.isBlank() || text.length() > 255 || options.contains(text)) {
                    throw new IllegalStateException("Invalid quiz option");
                }
                options.add(text);
            }
            if (question.isBlank() || explanation.isBlank()) {
                throw new IllegalStateException("Invalid quiz content");
            }
            return new QuizDraft(question, explanation, options, correctIndex);
        } catch (RestClientException | JacksonException | IllegalStateException exception) {
            log.warn("Quiz generation failed: {}", exception instanceof RestClientResponseException response
                    ? "HTTP " + response.getStatusCode().value() : exception.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "퀴즈 생성이 잠시 지연되고 있어요. 다시 시도해 주세요.");
        }
    }

    private JsonNode requestCompletion(Map<String, Object> requestBody) {
        for (int attempt = 0; ; attempt++) {
            try {
                return restClient.post()
                        .uri("/chat/completions")
                        .header("Authorization", "Bearer " + apiKey)
                        .body(requestBody)
                        .retrieve()
                        .body(JsonNode.class);
            } catch (RestClientResponseException exception) {
                if (exception.getStatusCode().value() != 503 || attempt >= 2) {
                    throw exception;
                }
                long delay = (1000L << attempt)
                        + java.util.concurrent.ThreadLocalRandom.current().nextLong(250);
                log.warn("Gemini API unavailable; retrying (attempt {})", attempt + 2);
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("AI 요청이 중단되었습니다.", interrupted);
                }
            }
        }
    }

    private AiMindmapResult parseResult(String content, int expectedNodeCount) throws JacksonException {
        JsonNode root = jsonMapper.readTree(content);
        JsonNode nodesJson = root.path("nodes");
        JsonNode edgesJson = root.path("edges");

        if (!nodesJson.isArray()) {
            throw new IllegalStateException("nodes 배열이 없습니다.");
        }

        List<AiMindmapResult.Node> nodes = new ArrayList<>();
        Set<String> conceptNames = new HashSet<>();

        for (JsonNode node : nodesJson) {
            String name = node.path("conceptName").asText("").strip();
            String description = node.path("description").asText("").strip();

            if (name.isBlank() || !conceptNames.add(name)) {
                throw new IllegalStateException("개념 이름이 비어 있거나 중복됩니다.");
            }

            nodes.add(new AiMindmapResult.Node(name, description));
        }

        if (nodes.size() != expectedNodeCount) {
            throw new IllegalStateException("생성된 개념 노드 수가 요청과 다릅니다.");
        }

        if (!edgesJson.isArray()) {
            throw new IllegalStateException("edges 배열이 없습니다.");
        }

        List<AiMindmapResult.Edge> edges = new ArrayList<>();

        for (JsonNode edge : edgesJson) {
            String source = edge.path("sourceConcept").asText("").strip();
            String target = edge.path("targetConcept").asText("").strip();
            String label = edge.path("relationshipLabel").asText("").strip();

            if (source.isBlank()
                    || target.isBlank()
                    || source.equals(target)
                    || label.isBlank()
                    || !conceptNames.contains(source)
                    || !conceptNames.contains(target)) {
                throw new IllegalStateException("노드 연결 정보가 올바르지 않습니다.");
            }

            edges.add(new AiMindmapResult.Edge(source, target, label));
        }

        return new AiMindmapResult(nodes, edges);
    }
}
