package com.paytm.kavach.service;

import org.springframework.stereotype.Service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Redacts sensitive personal identifiers (Aadhaar, PAN, mobile numbers, bank accounts)
 * before logging or dispatching text to an external LLM, supporting DPDP Act data minimization.
 *
 * <p>UPI UTRs are also 12 digits, so an unformatted 12-digit number is only treated as an
 * Aadhaar number when it passes the Aadhaar (Verhoeff) checksum, or is explicitly labelled
 * as Aadhaar, and is not labelled as a UTR / reference number. Aadhaar written in its
 * printed "XXXX XXXX XXXX" form is always redacted.
 */
@Service
public class PiiRedactorService {

    private static final Pattern CARD_OR_ACC_PATTERN = Pattern.compile("\\b\\d{13,18}\\b");
    private static final Pattern AADHAAR_FORMATTED_PATTERN = Pattern.compile("\\b\\d{4}[\\s-]\\d{4}[\\s-]\\d{4}\\b");
    private static final Pattern TWELVE_DIGIT_PATTERN = Pattern.compile("\\b\\d{12}\\b");
    private static final Pattern PAN_PATTERN = Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?:\\+91[\\s-]?)?\\b[6-9]\\d{9}\\b");

    private static final Pattern AADHAAR_LABEL = Pattern.compile("(?i)(aadhaa?r|uidai|\\buid)\\W{0,5}(no\\.?|number|num)?\\W{0,5}$");
    private static final Pattern UTR_LABEL = Pattern.compile("(?i)(utr|rrn|ref(erence)?|txn|transaction(\\s+id)?|upi\\s+ref)\\W{0,5}(no\\.?|number|id)?\\W{0,5}$");

    private static final int[][] VERHOEFF_D = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9}, {1, 2, 3, 4, 0, 6, 7, 8, 9, 5},
            {2, 3, 4, 0, 1, 7, 8, 9, 5, 6}, {3, 4, 0, 1, 2, 8, 9, 5, 6, 7},
            {4, 0, 1, 2, 3, 9, 5, 6, 7, 8}, {5, 9, 8, 7, 6, 0, 4, 3, 2, 1},
            {6, 5, 9, 8, 7, 1, 0, 4, 3, 2}, {7, 6, 5, 9, 8, 2, 1, 0, 4, 3},
            {8, 7, 6, 5, 9, 3, 2, 1, 0, 4}, {9, 8, 7, 6, 5, 4, 3, 2, 1, 0}
    };
    private static final int[][] VERHOEFF_P = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9}, {1, 5, 7, 6, 2, 8, 3, 0, 9, 4},
            {5, 8, 0, 3, 7, 9, 6, 1, 4, 2}, {8, 9, 1, 6, 0, 4, 3, 5, 2, 7},
            {9, 4, 5, 3, 1, 2, 6, 8, 7, 0}, {4, 2, 8, 6, 5, 7, 3, 9, 0, 1},
            {2, 7, 9, 3, 8, 0, 6, 4, 1, 5}, {7, 0, 4, 6, 9, 1, 3, 2, 5, 8}
    };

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

        var formattedAadhaar = replaceAllWithCount(current, AADHAAR_FORMATTED_PATTERN, "[REDACTED_AADHAAR]");
        current = formattedAadhaar.redactedText();
        count += formattedAadhaar.redactedCount();

        var plainAadhaar = redactUnformattedAadhaar(current);
        current = plainAadhaar.redactedText();
        count += plainAadhaar.redactedCount();

        var panResult = replaceAllWithCount(current, PAN_PATTERN, "[REDACTED_PAN]");
        current = panResult.redactedText();
        count += panResult.redactedCount();

        var phoneResult = replaceAllWithCount(current, PHONE_PATTERN, "[REDACTED_PHONE]");
        current = phoneResult.redactedText();
        count += phoneResult.redactedCount();

        return new RedactionResult(current, count);
    }

    private RedactionResult redactUnformattedAadhaar(String text) {
        Matcher matcher = TWELVE_DIGIT_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        int matches = 0;
        while (matcher.find()) {
            String before = text.substring(Math.max(0, matcher.start() - 30), matcher.start());
            boolean labelledAadhaar = AADHAAR_LABEL.matcher(before).find();
            boolean labelledUtr = UTR_LABEL.matcher(before).find();
            boolean looksLikeAadhaar = labelledAadhaar
                    || (!labelledUtr && matcher.group().charAt(0) >= '2' && isVerhoeffValid(matcher.group()));
            if (looksLikeAadhaar) {
                matches++;
                matcher.appendReplacement(sb, Matcher.quoteReplacement("[REDACTED_AADHAAR]"));
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group()));
            }
        }
        matcher.appendTail(sb);
        return new RedactionResult(sb.toString(), matches);
    }

    static boolean isVerhoeffValid(String digits) {
        int c = 0;
        int len = digits.length();
        for (int i = 0; i < len; i++) {
            int digit = digits.charAt(len - 1 - i) - '0';
            c = VERHOEFF_D[c][VERHOEFF_P[i % 8][digit]];
        }
        return c == 0;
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
