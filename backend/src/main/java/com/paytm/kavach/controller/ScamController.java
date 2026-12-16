package com.paytm.kavach.controller;

import com.paytm.kavach.model.KavachModels.ScamAnalyzeRequest;
import com.paytm.kavach.model.KavachModels.ScamAnalyzeResponse;
import com.paytm.kavach.service.ScamAnalyzerService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/scam")
public class ScamController {

    private final ScamAnalyzerService scamAnalyzerService;

    public ScamController(ScamAnalyzerService scamAnalyzerService) {
        this.scamAnalyzerService = scamAnalyzerService;
    }

    @PostMapping("/analyze")
    public ScamAnalyzeResponse analyze(@Valid @RequestBody ScamAnalyzeRequest request) {
        return scamAnalyzerService.analyze(request);
    }
}
