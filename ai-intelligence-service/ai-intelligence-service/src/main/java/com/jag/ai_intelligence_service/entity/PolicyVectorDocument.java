package com.jag.ai_intelligence_service.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "policy_vectors")
public class PolicyVectorDocument {

    @Id
    private String id;

    private String content;

    private Map<String, Object> metadata;

    private float[] embedding;
}
