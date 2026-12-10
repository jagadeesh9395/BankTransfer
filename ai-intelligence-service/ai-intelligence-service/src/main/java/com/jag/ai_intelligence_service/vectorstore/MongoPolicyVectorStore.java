package com.jag.ai_intelligence_service.vectorstore;

import com.jag.ai_intelligence_service.entity.PolicyVectorDocument;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class MongoPolicyVectorStore implements VectorStore {

    private final MongoTemplate mongoTemplate;
    private final EmbeddingModel embeddingModel;

    @Override
    public String getName() {
        return "MongoPolicyVectorStore";
    }

    @Override
    public void add(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        for (Document doc : documents) {
            float[] embedding = embeddingModel.embed(doc);
            String id = doc.getId() != null ? doc.getId() : UUID.randomUUID().toString();
            Map<String, Object> metadata = doc.getMetadata() != null
                    ? new HashMap<>(doc.getMetadata())
                    : new HashMap<>();

            PolicyVectorDocument entity = PolicyVectorDocument.builder()
                    .id(id)
                    .content(doc.getText())
                    .metadata(metadata)
                    .embedding(embedding)
                    .build();

            mongoTemplate.save(entity);
        }
    }

    @Override
    public void delete(List<String> idList) {
        if (idList == null || idList.isEmpty()) {
            return;
        }
        Query query = Query.query(Criteria.where("_id").in(idList));
        mongoTemplate.remove(query, PolicyVectorDocument.class);
    }

    @Override
    public void delete(Filter.Expression filterExpression) {
        if (filterExpression == null) {
            return;
        }
        Query query = buildMetadataQuery(filterExpression);
        mongoTemplate.remove(query, PolicyVectorDocument.class);
    }

    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        float[] queryVector = embeddingModel.embed(request.getQuery());

        Query mongoQuery = request.hasFilterExpression()
                ? buildMetadataQuery(request.getFilterExpression())
                : new Query();

        List<PolicyVectorDocument> candidates = mongoTemplate.find(mongoQuery, PolicyVectorDocument.class);
        double threshold = request.getSimilarityThreshold();
        int topK = request.getTopK();

        List<ScoredDoc> scoredAll = candidates.stream()
                .map(candidate -> new ScoredDoc(candidate, cosineSimilarity(queryVector, candidate.getEmbedding())))
                .sorted(Comparator.comparingDouble(ScoredDoc::score).reversed())
                .toList();

        double topScore = scoredAll.isEmpty() ? 0.0 : scoredAll.get(0).score();
        List<Document> matched = scoredAll.stream()
                .filter(scored -> scored.score() >= threshold)
                .limit(topK)
                .map(scored -> {
                    Map<String, Object> meta = scored.doc().getMetadata() != null
                            ? new HashMap<>(scored.doc().getMetadata())
                            : new HashMap<>();
                    meta.put("distance", 1.0 - scored.score());
                    return Document.builder()
                            .id(scored.doc().getId())
                            .text(scored.doc().getContent())
                            .metadata(meta)
                            .score(scored.score())
                            .build();
                })
                .toList();

        log.info("VectorStore similaritySearch: query='{}', candidates={}, topScore={}, threshold={}, matched={}",
                request.getQuery(), candidates.size(), String.format("%.4f", topScore), threshold, matched.size());
        return matched;
    }

    private Query buildMetadataQuery(Filter.Expression expression) {
        if (expression == null) {
            return new Query();
        }
        if (expression.type() == Filter.ExpressionType.EQ
                && expression.left() instanceof Filter.Key key
                && expression.right() instanceof Filter.Value val) {
            return Query.query(Criteria.where("metadata." + key.key()).is(val.value()));
        }
        return new Query();
    }

    private double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        return denom == 0.0 ? 0.0 : dot / denom;
    }

    private record ScoredDoc(PolicyVectorDocument doc, double score) {
    }
}
