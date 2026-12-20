package com.paytm.kavach.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.agent.AgentTool;
import com.paytm.kavach.agent.Evidence;
import com.paytm.kavach.agent.Evidence.UrlCheck;
import com.paytm.kavach.agent.Evidence.UrlVerdict;
import com.paytm.kavach.agent.MockPaytmData;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class CheckLinkTool implements AgentTool {

    private static final Set<String> SHORTENERS = Set.of("bit.ly", "tinyurl.com", "rb.gy", "cutt.ly", "t.ly", "is.gd", "goo.gl", "ow.ly", "shorturl.at");
    private static final Set<String> RISKY_TLDS = Set.of("xyz", "top", "click", "buzz", "icu", "live", "monster", "rest", "cam", "sbs", "cfd", "info", "co");
    private static final Set<String> BRAND_TOKENS = Set.of("paytm", "sbi", "yono", "hdfc", "icici", "axis", "npci", "upi", "bhim", "rbi");
    private static final Set<String> TWO_PART_SUFFIXES = Set.of("co.in", "org.in", "gov.in", "net.in", "ac.in");

    private final MockPaytmData data;

    public CheckLinkTool(MockPaytmData data) {
        this.data = data;
    }

    @Override
    public String name() {
        return "check_link";
    }

    @Override
    public String description() {
        return "Check a web link: official Paytm/bank/government domain, brand lookalike, URL shortener hiding the "
                + "destination, risky top-level domain, or raw IP address.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("url", AgentTool.stringParam("The full link, e.g. https://example.com/path."));
    }

    @Override
    public List<String> required() {
        return List.of("url");
    }

    @Override
    public Output run(JsonNode args, Evidence evidence) {
        String url = args.path("url").asText("").trim();
        UrlCheck check = check(url);
        evidence.urls.add(url);
        evidence.urlChecks.put(url, check);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("url", url);
        out.put("host", check.host());
        out.put("verdict", check.verdict().name());
        out.put("detail", check.detail());
        return new Output(out, check.verdict().name() + " (" + check.host() + "): " + check.detail());
    }

    UrlCheck check(String url) {
        String host;
        try {
            String withScheme = url.matches("(?i)^[a-z]+://.*") ? url : "https://" + url;
            host = URI.create(withScheme).getHost();
        } catch (IllegalArgumentException e) {
            host = null;
        }
        if (host == null || host.isBlank()) {
            return new UrlCheck(url, "", UrlVerdict.RISKY_DOMAIN, "Malformed link");
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return new UrlCheck(url, host, UrlVerdict.IP_ADDRESS, "Link points to a raw IP address, not a named website");
        }
        String registered = registeredDomain(host);
        if (data.officialDomains().contains(registered)) {
            return new UrlCheck(url, host, UrlVerdict.OFFICIAL, "Official domain " + registered);
        }
        if (SHORTENERS.contains(registered)) {
            return new UrlCheck(url, host, UrlVerdict.SHORTENED_LINK, "URL shortener hides the real destination");
        }
        List<String> tokens = Arrays.asList(host.split("[.-]"));
        String brand = tokens.stream().filter(BRAND_TOKENS::contains).findFirst().orElse(null);
        if (brand != null) {
            return new UrlCheck(url, host, UrlVerdict.LOOKALIKE_IMPERSONATION,
                    "Uses the brand name '" + brand + "' on an unofficial domain (" + registered + ")");
        }
        String tld = host.substring(host.lastIndexOf('.') + 1);
        if (RISKY_TLDS.contains(tld)) {
            return new UrlCheck(url, host, UrlVerdict.RISKY_DOMAIN, "Low-cost domain ending (." + tld + ") common in phishing");
        }
        return new UrlCheck(url, host, UrlVerdict.UNVERIFIED, "Not an official domain; no known risk pattern");
    }

    private static String registeredDomain(String host) {
        String[] parts = host.split("\\.");
        if (parts.length >= 3 && TWO_PART_SUFFIXES.contains(parts[parts.length - 2] + "." + parts[parts.length - 1])) {
            return String.join(".", Arrays.copyOfRange(parts, parts.length - 3, parts.length));
        }
        return parts.length >= 2 ? parts[parts.length - 2] + "." + parts[parts.length - 1] : host;
    }
}
