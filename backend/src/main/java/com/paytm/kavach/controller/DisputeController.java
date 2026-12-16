package com.paytm.kavach.controller;

import com.paytm.kavach.model.KavachModels.DisputeAnalyzeRequest;
import com.paytm.kavach.model.KavachModels.DisputeAnalyzeResponse;
import com.paytm.kavach.model.KavachModels.DisputeSubmitRequest;
import com.paytm.kavach.model.KavachModels.DisputeTicket;
import com.paytm.kavach.model.KavachModels.MockTransaction;
import com.paytm.kavach.service.DisputeService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/disputes")
public class DisputeController {

    /** Random per-browser id sent by the frontend, so users only see their own tickets. */
    static final String CLIENT_ID_HEADER = "X-Kavach-Client-Id";

    private final DisputeService disputeService;

    public DisputeController(DisputeService disputeService) {
        this.disputeService = disputeService;
    }

    @GetMapping("/scenarios")
    public List<MockTransaction> scenarios() {
        return disputeService.getMockScenarios();
    }

    @PostMapping("/analyze")
    public DisputeAnalyzeResponse analyze(@RequestBody DisputeAnalyzeRequest request) {
        return disputeService.analyzeDispute(request);
    }

    @PostMapping("/submit")
    public DisputeTicket submit(
            @Valid @RequestBody DisputeSubmitRequest request,
            @RequestHeader(value = CLIENT_ID_HEADER, required = false) String clientId
    ) {
        return disputeService.submitTicket(request, clientId);
    }

    @GetMapping("/tickets")
    public List<DisputeTicket> tickets(@RequestHeader(value = CLIENT_ID_HEADER, required = false) String clientId) {
        return disputeService.listTickets(clientId);
    }
}
