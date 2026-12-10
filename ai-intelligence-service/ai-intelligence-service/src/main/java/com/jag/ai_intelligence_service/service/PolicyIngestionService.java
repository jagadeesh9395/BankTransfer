package com.jag.ai_intelligence_service.service;

import com.jag.ai_intelligence_service.dto.IngestResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyIngestionService {

    private final VectorStore vectorStore;

    private final TokenTextSplitter tokenTextSplitter = TokenTextSplitter.builder()
            .withChunkSize(500)
            .withMinChunkSizeChars(120)
            .withMinChunkLengthToEmbed(20)
            .withMaxNumChunks(200)
            .withKeepSeparator(true)
            .build();

    public IngestResponse ingestFile(MultipartFile file, String category, String effectiveDate) {
        String sourceName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "uploaded-policy";
        try {
            byte[] bytes = file.getBytes();
            ByteArrayResource resource = new ByteArrayResource(bytes) {
                @Override
                public String getFilename() {
                    return sourceName;
                }
            };
            TikaDocumentReader reader = new TikaDocumentReader(resource);
            List<Document> rawDocuments = reader.read();
            if (rawDocuments == null || rawDocuments.isEmpty()) {
                throw new IllegalArgumentException("No readable text extracted from file: " + sourceName);
            }
            return chunkAndStore(rawDocuments, sourceName, category, effectiveDate);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded file: " + sourceName, ex);
        }
    }

    public IngestResponse ingestText(String title, String content, String category, String effectiveDate) {
        Document doc = Document.builder()
                .text(content)
                .metadata(Map.of("title", title))
                .build();
        return chunkAndStore(List.of(doc), title, category, effectiveDate);
    }

    private IngestResponse chunkAndStore(List<Document> rawDocuments, String source, String category, String effectiveDate) {
        List<Document> chunks = tokenTextSplitter.apply(rawDocuments);
        String normalizedCategory = category != null ? category.trim().toUpperCase() : "GENERAL";
        String normalizedDate = effectiveDate != null ? effectiveDate.trim() : Instant.now().toString();

        List<Document> enrichedChunks = chunks.stream().map(chunk -> {
            Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());
            metadata.put("category", normalizedCategory);
            metadata.put("effectiveDate", normalizedDate);
            metadata.put("source", source);
            metadata.put("ingestedAt", Instant.now().toString());
            return Document.builder()
                    .id(chunk.getId())
                    .text(chunk.getText())
                    .metadata(metadata)
                    .build();
        }).toList();

        vectorStore.add(enrichedChunks);

        return new IngestResponse(
                source,
                normalizedCategory,
                normalizedDate,
                enrichedChunks.size(),
                Instant.now()
        );
    }
}
