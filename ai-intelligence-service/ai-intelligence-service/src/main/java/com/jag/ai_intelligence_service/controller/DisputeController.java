package com.jag.ai_intelligence_service.controller;

import com.jag.ai_intelligence_service.dto.DisputeDecisionRequest;
import com.jag.ai_intelligence_service.dto.DisputeSubmitRequest;
import com.jag.ai_intelligence_service.entity.DisputeResolutionTicket;
import com.jag.ai_intelligence_service.service.DisputeResolutionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/disputes")
@RequiredArgsConstructor
public class DisputeController {

    private final DisputeResolutionService disputeResolutionService;

    @PostMapping("/submit")
    public ResponseEntity<DisputeResolutionTicket> submitDispute(@Valid @RequestBody DisputeSubmitRequest request) {
        return ResponseEntity.ok(
                disputeResolutionService.submitDispute(request.accountNumber(), request.description())
        );
    }

    @GetMapping
    public ResponseEntity<List<DisputeResolutionTicket>> listDisputes(
            @RequestParam(required = false) String accountNumber) {
        return ResponseEntity.ok(disputeResolutionService.listTickets(accountNumber));
    }

    @PostMapping("/{ticketId}/decision")
    public ResponseEntity<DisputeResolutionTicket> decideTicket(
            @PathVariable String ticketId,
            @RequestBody DisputeDecisionRequest request) {
        return ResponseEntity.ok(
                disputeResolutionService.decideTicket(ticketId, request.approved(), request.reviewerNotes())
        );
    }
}
