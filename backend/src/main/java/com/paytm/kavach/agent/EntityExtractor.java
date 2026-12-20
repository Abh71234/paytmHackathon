package com.paytm.kavach.agent;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure regex extraction of payment entities from text. */
public final class EntityExtractor {

    private static final Pattern URL = Pattern.compile("(https?://[^\\s]+|upi://pay\\?[^\\s]+)", Pattern.CASE_INSENSITIVE);
    /** Links written without a scheme ("bit.ly/x", "paytm-kyc.co/update"), limited to common TLDs. */
    private static final Pattern BARE_URL = Pattern.compile(
            "(?<![@\\w./:-])((?:www\\.)?(?:[a-z0-9-]+\\.)+"
                    + "(?:com|in|co|net|org|ly|me|io|gl|cc|ws|xyz|top|info|online|site|live|club|app|link|shop|biz|vip|icu|buzz|tk|ml|ga|cf|gq)"
                    + "(?:/[^\\s]*)?)(?![\\w@-])",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VPA = Pattern.compile("\\b[a-zA-Z0-9._-]{2,}@[a-zA-Z][a-zA-Z0-9]{1,}\\b");
    private static final Pattern UTR = Pattern.compile("\\b\\d{12}\\b");
    private static final Pattern AMOUNT = Pattern.compile("(?:₹|rs\\.?|inr)\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)", Pattern.CASE_INSENSITIVE);

    private EntityExtractor() {}

    public record Entities(
            List<String> vpas, List<String> webUrls, List<String> upiUris, List<String> utrs,
            List<String> amounts, Map<String, String> upiPayment) {

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("upiIds", vpas);
            m.put("links", webUrls);
            m.put("utrs", utrs);
            m.put("amounts", amounts);
            if (!upiPayment.isEmpty()) {
                m.put("upiPayment", upiPayment);
            }
            return m;
        }
    }

    public static Entities extract(String text) {
        String t = text == null ? "" : text;
        List<String> webUrls = new ArrayList<>();
        List<String> upiUris = new ArrayList<>();
        Matcher u = URL.matcher(t);
        while (u.find()) {
            String url = trimTrailingPunctuation(u.group(1));
            (url.toLowerCase(Locale.ROOT).startsWith("upi://") ? upiUris : webUrls).add(url);
        }
        Matcher b = BARE_URL.matcher(URL.matcher(t).replaceAll(" "));
        while (b.find()) {
            String url = trimTrailingPunctuation(b.group(1));
            if (webUrls.stream().noneMatch(w -> w.contains(url))) {
                webUrls.add(url);
            }
        }

        Map<String, String> upi = new LinkedHashMap<>();
        for (String uri : upiUris) {
            upi.putAll(parseUpiUri(uri));
        }

        LinkedHashSet<String> vpas = new LinkedHashSet<>();
        if (upi.containsKey("payeeVpa")) {
            vpas.add(upi.get("payeeVpa"));
        }
        Matcher v = VPA.matcher(t);
        while (v.find()) {
            String candidate = v.group();
            // Skip e-mail-like matches inside web links (user@domain.com in a URL).
            if (!candidate.contains(".com") && !candidate.endsWith(".in")) {
                vpas.add(candidate);
            }
        }

        LinkedHashSet<String> utrs = new LinkedHashSet<>();
        Matcher r = UTR.matcher(t);
        while (r.find()) {
            utrs.add(r.group());
        }

        LinkedHashSet<String> amounts = new LinkedHashSet<>();
        if (upi.containsKey("amount")) {
            amounts.add("₹" + upi.get("amount"));
        }
        Matcher a = AMOUNT.matcher(t);
        while (a.find()) {
            amounts.add("₹" + a.group(1));
        }

        return new Entities(List.copyOf(vpas), List.copyOf(webUrls), List.copyOf(upiUris),
                List.copyOf(utrs), List.copyOf(amounts), Map.copyOf(upi));
    }

    static Map<String, String> parseUpiUri(String uri) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            String query = URI.create(uri).getRawQuery();
            if (query == null) {
                return out;
            }
            for (String pair : query.split("&")) {
                String[] kv = pair.split("=", 2);
                if (kv.length != 2) {
                    continue;
                }
                String value = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                switch (URLDecoder.decode(kv[0], StandardCharsets.UTF_8)) {
                    case "pa" -> out.put("payeeVpa", value);
                    case "pn" -> out.put("payeeName", value);
                    case "am" -> out.put("amount", value);
                    case "tn" -> out.put("note", value);
                    default -> { }
                }
            }
        } catch (IllegalArgumentException ignored) {
            out.put("malformed", "true");
        }
        return out;
    }

    private static String trimTrailingPunctuation(String url) {
        String s = url;
        while (!s.isEmpty() && ".,;:!?)\"'".indexOf(s.charAt(s.length() - 1)) >= 0) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
