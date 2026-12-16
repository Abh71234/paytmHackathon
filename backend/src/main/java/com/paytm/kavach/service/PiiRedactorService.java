package com.paytm.kavach.service;

import org.springframework.stereotype.Service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Redacts sensitive personal identifiers (Aadhaar, PAN, mobile numbers, bank accounts)
 * before logging or dispatching text to an external LLM, supporting DPDP Act data minimization.
 */
@Service
public class PiiRedactorService {

    private static final Pattern AADHAAR_PATTERN = Pattern.compile("\\b\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}\\b");
    private static final Pattern PAN_PATTERN = Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?:\\+91[\\s-]?)?\\b[6-9]\\d{9}\\b");
    private static final Pattern CARD_OR_ACC_PATTERN = Pattern.compile("\\b\\d{13,18}\\b");

    public record RedactionResult(String redactedText, int redactedCount) {}

    public RedactionResult redact(String input) {
        if (input == null || input.isBlank()) {
            return new RedactionResult("", 0);
        }

        int count = 0;
        String current = input;

        var cardResult = replaceAllWithCount(current, CARD_OR_ACC_PATTERN, "[REDACTED_ACCOUNT]");
        current = cardResult.redactedText();
        count += cardResult.redactedCount();

        var aadhaarResult = replaceAllWithCount(current, AADHAAR_PATTERN, "[REDACTED_AADHAAR]");
        current = aadhaarResult.redactedText();
        count += aadhaarResult.redactedCount();

        var panResult = replaceAllWithCount(current, PAN_PATTERN, "[REDACTED_PAN]");
        current = panResult.redactedText();
        count += panResult.redactedCount();

        var phoneResult = replaceAllWithCount(current, PHONE_PATTERN, "[REDACTED_PHONE]");
        current = phoneResult.redactedText();
        count += phoneResult.redactedCount();

        return new RedactionResult(current, count);
    }

    private RedactionResult replaceAllWithCount(String text, Pattern pattern, String replacement) {
        Matcher matcher = pattern.matcher(text);
        StringBuilder sb = new StringBuilder();
        int matches = 0;
        while (matcher.find()) {
            matches++;
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return new RedactionResult(sb.toString(), matches);
    }
}
