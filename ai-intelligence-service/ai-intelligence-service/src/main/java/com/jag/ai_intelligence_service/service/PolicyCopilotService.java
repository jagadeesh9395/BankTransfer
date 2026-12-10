package com.jag.ai_intelligence_service.service;

import com.jag.ai_intelligence_service.dto.CopilotQueryResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
public class PolicyCopilotService {

    public static final String INSUFFICIENT_CONTEXT = "INSUFFICIENT_POLICY_CONTEXT";

    private static final String STRICT_GROUNDING_SYSTEM_PROMPT = """
            You are a strict Banking Compliance & Policy Copilot.
            You MUST answer ONLY using the policy context provided by the retrieval system.
            Rules:
            1. Do NOT use prior knowledge, assumptions, or external facts.
            2. If the retrieved policy chunks do not contain enough information to answer the question completely and accurately, respond with the exact string: INSUFFICIENT_POLICY_CONTEXT
            3. Do not add apologies, explanations, or extra text when returning INSUFFICIENT_POLICY_CONTEXT.
            4. When the answer IS present in the retrieved chunks, cite the policy category/source and effectiveDate if available.
            /no_think
            """;

    private static final PromptTemplate GROUNDED_QUERY_TEMPLATE = PromptTemplate.builder()
            .template("""
                    Policy Context:
                    ---------------------
                    {context}
                    ---------------------
                    
                    Question: {query}
                    
                    Answer strictly from the Policy Context above. If the answer is not in the Policy Context, reply with exact text: INSUFFICIENT_POLICY_CONTEXT
                    """)
            .build();

    private static final PromptTemplate EMPTY_CONTEXT_TEMPLATE = PromptTemplate.builder()
            .template("No policy context was found. Reply with exact text: INSUFFICIENT_POLICY_CONTEXT")
            .build();

    private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final PiiRedactionService piiRedactionService;
    private final LlmMetricsService llmMetricsService;
    private final int topK;
    private final double similarityThreshold;

    public PolicyCopilotService(
            ChatClient.Builder chatClientBuilder,
            VectorStore vectorStore,
            PiiRedactionService piiRedactionService,
            LlmMetricsService llmMetricsService,
            @Value("${app.rag.top-k:5}") int topK,
            @Value("${app.rag.similarity-threshold:0.55}") double similarityThreshold) {
        this.chatClient = chatClientBuilder
                .defaultSystem(STRICT_GROUNDING_SYSTEM_PROMPT)
                .build();
        this.vectorStore = vectorStore;
        this.piiRedactionService = piiRedactionService;
        this.llmMetricsService = llmMetricsService;
        this.topK = topK;
        this.similarityThreshold = similarityThreshold;
    }

    @CircuitBreaker(name = "llmCircuitBreaker", fallbackMethod = "fallbackQuery")
    public CopilotQueryResponse query(String question, String category) {
        String sanitizedQuestion = piiRedactionService.redact(question);

        VectorStoreDocumentRetriever.Builder retrieverBuilder = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .similarityThreshold(similarityThreshold)
                .topK(topK);

        String normalizedCategory = null;
        if (category != null && !category.isBlank()) {
            normalizedCategory = category.trim().toUpperCase();
            FilterExpressionBuilder feb = new FilterExpressionBuilder();
            retrieverBuilder.filterExpression(feb.eq("category", normalizedCategory).build());
        }

        RetrievalAugmentationAdvisor ragAdvisor = RetrievalAugmentationAdvisor.builder()
                .documentRetriever(retrieverBuilder.build())
                .queryAugmenter(ContextualQueryAugmenter.builder()
                        .allowEmptyContext(false)
                        .promptTemplate(GROUNDED_QUERY_TEMPLATE)
                        .emptyContextPromptTemplate(EMPTY_CONTEXT_TEMPLATE)
                        .build())
                .build();

        String rawAnswer = llmMetricsService.recordLlmCall("rag_copilot", () ->
                chatClient.prompt()
                        .advisors(ragAdvisor)
                        .user(sanitizedQuestion)
                        .call()
                        .content()
        );

        boolean insufficient = rawAnswer == null
                || rawAnswer.isBlank()
                || rawAnswer.toUpperCase().contains(INSUFFICIENT_CONTEXT);

        String finalAnswer = insufficient ? INSUFFICIENT_CONTEXT : rawAnswer.trim();

        return new CopilotQueryResponse(
                finalAnswer,
                !insufficient,
                normalizedCategory,
                Instant.now()
        );
    }

    public CopilotQueryResponse fallbackQuery(String question, String category, Throwable cause) {
        log.warn("RAG Copilot circuit breaker fallback triggered: {}", cause.getMessage(), cause);
        llmMetricsService.recordFallback("rag_copilot");
        return new CopilotQueryResponse(
                INSUFFICIENT_CONTEXT,
                false,
                category != null && !category.isBlank() ? category.trim().toUpperCase() : null,
                Instant.now()
        );
    }

    public SseEmitter streamQuery(String question, String category) {
        SseEmitter emitter = new SseEmitter(300_000L);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        emitter.onCompletion(() -> cancelled.set(true));
        emitter.onTimeout(() -> {
            cancelled.set(true);
            emitter.complete();
        });
        emitter.onError(e -> cancelled.set(true));

        String sanitizedQuestion = piiRedactionService.redact(question);

        Executors.newVirtualThreadPerTaskExecutor().submit(() -> {
            try {
                SearchRequest.Builder searchBuilder = SearchRequest.builder()
                        .query(sanitizedQuestion)
                        .topK(topK)
                        .similarityThreshold(similarityThreshold);

                String normalizedCategory = null;
                if (category != null && !category.isBlank()) {
                    normalizedCategory = category.trim().toUpperCase();
                    searchBuilder.filterExpression(new FilterExpressionBuilder().eq("category", normalizedCategory).build());
                }

                List<Document> docs = vectorStore.similaritySearch(searchBuilder.build());
                log.info("PolicyCopilot streamQuery: question='{}', category={}, matchedChunks={}",
                        sanitizedQuestion, normalizedCategory, docs.size());

                if (cancelled.get()) {
                    return;
                }

                if (docs.isEmpty()) {
                    emitter.send(SseEmitter.event().name("meta").data(Map.of("grounded", false, "matchedChunks", 0)));
                    emitter.send(SseEmitter.event().name("chunk").data(Map.of("text", INSUFFICIENT_CONTEXT)));
                    emitter.send(SseEmitter.event().name("done").data(Map.of("grounded", false)));
                    emitter.complete();
                    return;
                }

                emitter.send(SseEmitter.event().name("meta").data(Map.of("grounded", true, "matchedChunks", docs.size())));

                VectorStoreDocumentRetriever.Builder retrieverBuilder = VectorStoreDocumentRetriever.builder()
                        .vectorStore(vectorStore)
                        .similarityThreshold(similarityThreshold)
                        .topK(topK);
                if (normalizedCategory != null) {
                    retrieverBuilder.filterExpression(new FilterExpressionBuilder().eq("category", normalizedCategory).build());
                }

                RetrievalAugmentationAdvisor ragAdvisor = RetrievalAugmentationAdvisor.builder()
                        .documentRetriever(retrieverBuilder.build())
                        .queryAugmenter(ContextualQueryAugmenter.builder()
                                .allowEmptyContext(false)
                                .promptTemplate(GROUNDED_QUERY_TEMPLATE)
                                .emptyContextPromptTemplate(EMPTY_CONTEXT_TEMPLATE)
                                .build())
                        .build();

                StringBuilder fullText = new StringBuilder();
                for (String token : chatClient.prompt()
                        .advisors(ragAdvisor)
                        .user(sanitizedQuestion)
                        .stream()
                        .content()
                        .toIterable()) {
                    if (cancelled.get()) {
                        log.info("PolicyCopilot streamQuery cancelled by client/timeout.");
                        return;
                    }
                    if (token != null && !token.isEmpty()) {
                        fullText.append(token);
                        emitter.send(SseEmitter.event().name("chunk").data(Map.of("text", token)));
                    }
                }

                if (!cancelled.get()) {
                    boolean grounded = !fullText.toString().toUpperCase().contains(INSUFFICIENT_CONTEXT)
                            && !fullText.isEmpty();
                    emitter.send(SseEmitter.event().name("done").data(Map.of("grounded", grounded)));
                    emitter.complete();
                }
            } catch (Exception ex) {
                if (cancelled.get()) {
                    log.info("PolicyCopilot streamQuery closed after client disconnect/stop.");
                    return;
                }
                log.warn("PolicyCopilot streamQuery failed: {}", ex.getMessage(), ex);
                llmMetricsService.recordFallback("rag_copilot_stream");
                try {
                    emitter.send(SseEmitter.event().name("meta").data(Map.of("grounded", false, "matchedChunks", 0)));
                    emitter.send(SseEmitter.event().name("chunk").data(Map.of("text", INSUFFICIENT_CONTEXT)));
                    emitter.send(SseEmitter.event().name("done").data(Map.of("grounded", false)));
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(ex);
                }
            }
        });

        return emitter;
    }
}
