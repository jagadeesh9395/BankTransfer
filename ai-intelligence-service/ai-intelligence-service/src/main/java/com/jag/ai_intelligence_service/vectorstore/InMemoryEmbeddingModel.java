package com.jag.ai_intelligence_service.vectorstore;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Zero-download, ultra-fast in-memory EmbeddingModel using L2-normalized
 * unigram, bigram, and character-trigram feature hashing (384 dimensions).
 */
@Primary
@Component
public class InMemoryEmbeddingModel implements EmbeddingModel {

    private static final int DIMENSIONS = 384;
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "were", "be", "been",
            "how", "much", "many", "what", "when", "where", "which", "who",
            "do", "does", "did", "can", "could", "will", "would", "should",
            "for", "of", "in", "on", "at", "to", "from", "by", "with", "and", "or", "my", "i"
    );

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> inputs = request.getInstructions();
        List<Embedding> embeddings = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            embeddings.add(new Embedding(embed(inputs.get(i)), i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText() != null ? document.getText() : "");
    }

    @Override
    public float[] embed(String text) {
        float[] vec = new float[DIMENSIONS];
        if (text == null || text.isBlank()) {
            return vec;
        }

        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9₹\\s]", " ");
        String[] tokens = cleaned.trim().split("\\s+");

        List<String> filtered = new ArrayList<>();
        for (String t : tokens) {
            if (!t.isEmpty() && !STOP_WORDS.contains(t)) {
                filtered.add(t);
            }
        }
        if (filtered.isEmpty()) {
            for (String t : tokens) {
                if (!t.isEmpty()) filtered.add(t);
            }
        }

        for (int i = 0; i < filtered.size(); i++) {
            String tok = filtered.get(i);
            addFeature(vec, tok, 1.5f);

            if (tok.length() >= 4) {
                for (int c = 0; c <= tok.length() - 3; c++) {
                    addFeature(vec, "#" + tok.substring(c, c + 3), 0.45f);
                }
            }

            if (i + 1 < filtered.size()) {
                addFeature(vec, tok + "_" + filtered.get(i + 1), 1.2f);
            }
        }

        double normSq = 0.0;
        for (float v : vec) {
            normSq += (double) v * v;
        }
        double norm = Math.sqrt(normSq);
        if (norm > 0.0) {
            for (int i = 0; i < DIMENSIONS; i++) {
                vec[i] = (float) (vec[i] / norm);
            }
        }
        return vec;
    }

    private void addFeature(float[] vec, String feature, float weight) {
        int hash = feature.hashCode();
        int idx = Math.floorMod(hash, DIMENSIONS);
        float sign = ((hash & 1) == 0) ? 1.0f : -1.0f;
        vec[idx] += sign * weight;
    }
}
