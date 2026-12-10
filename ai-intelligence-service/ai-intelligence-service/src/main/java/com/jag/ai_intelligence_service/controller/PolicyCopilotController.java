package com.jag.ai_intelligence_service.controller;

import com.jag.ai_intelligence_service.dto.CopilotQueryRequest;
import com.jag.ai_intelligence_service.dto.CopilotQueryResponse;
import com.jag.ai_intelligence_service.dto.IngestResponse;
import com.jag.ai_intelligence_service.dto.TextIngestRequest;
import com.jag.ai_intelligence_service.service.PolicyCopilotService;
import com.jag.ai_intelligence_service.service.PolicyIngestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/copilot")
@RequiredArgsConstructor
public class PolicyCopilotController {

    private final PolicyIngestionService policyIngestionService;
    private final PolicyCopilotService policyCopilotService;

    @PostMapping(value = "/ingest", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<IngestResponse> ingestDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam("category") String category,
            @RequestParam("effectiveDate") String effectiveDate) {
        return ResponseEntity.ok(policyIngestionService.ingestFile(file, category, effectiveDate));
    }

    @PostMapping("/ingest/text")
    public ResponseEntity<IngestResponse> ingestText(@Valid @RequestBody TextIngestRequest request) {
        return ResponseEntity.ok(policyIngestionService.ingestText(
                request.title(),
                request.content(),
                request.category(),
                request.effectiveDate()
        ));
    }

    @PostMapping("/query")
    public ResponseEntity<CopilotQueryResponse> queryPolicy(@Valid @RequestBody CopilotQueryRequest request) {
        return ResponseEntity.ok(policyCopilotService.query(request.question(), request.category()));
    }

    @PostMapping(value = "/query/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamQueryPolicy(@Valid @RequestBody CopilotQueryRequest request) {
        return policyCopilotService.streamQuery(request.question(), request.category());
    }
}
