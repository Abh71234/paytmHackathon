package com.paytm.kavach.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Keyword matching on whole words, so "trai" does not match "train" and "otp" does not
 * match "footprint". Boundaries are only enforced on sides where the keyword starts or
 * ends with a letter or digit, so ".apk" still matches "Support.apk".
 */
public final class KeywordMatcher {

    private static final Map<String, Pattern> CACHE = new ConcurrentHashMap<>();

    private KeywordMatcher() {}

    public static boolean containsAny(String haystack, String... keywords) {
        if (haystack == null || haystack.isEmpty()) {
            return false;
        }
        for (String keyword : keywords) {
            if (CACHE.computeIfAbsent(keyword, KeywordMatcher::compile).matcher(haystack).find()) {
                return true;
            }
        }
        return false;
    }

    private static Pattern compile(String keyword) {
        StringBuilder regex = new StringBuilder();
        if (Character.isLetterOrDigit(keyword.charAt(0))) {
            regex.append("(?<![\\p{L}\\p{N}])");
        }
        regex.append(Pattern.quote(keyword));
        if (Character.isLetterOrDigit(keyword.charAt(keyword.length() - 1))) {
            regex.append("(?![\\p{L}\\p{N}])");
        }
        return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
