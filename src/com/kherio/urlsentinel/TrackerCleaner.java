package com.kherio.urlsentinel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes well-known tracking parameters from http(s) URLs.
 * Pure Java (no Android dependencies) so it can be tested on a plain JVM.
 * Parameters that are kept are left byte-for-byte as they were (no re-encoding).
 */
public final class TrackerCleaner {

    private TrackerCleaner() {
    }

    /** Parameters that are tracking-only on every site. */
    private static final Set<String> GLOBAL_PARAMS = new HashSet<String>(Arrays.asList(
            "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "twclid", "yclid",
            "ttclid", "li_fat_id", "mc_eid", "mc_cid", "igshid", "_hsenc", "_hsmi", "__hstc", "__hssc",
            "__hsfp", "hsctatracking", "mkt_tok", "vero_id", "vero_conv", "oly_enc_id", "oly_anon_id",
            "s_cid", "_ga", "_gl", "_openstat", "wickedid", "rb_clickid", "soc_src", "soc_trk"));

    private static final String[] GLOBAL_PREFIXES = {"utm_", "pk_", "mtm_", "hsa_"};

    private static abstract class Rule {
        final Set<String> params;
        final String[] prefixes;

        Rule(String[] params, String... prefixes) {
            this.params = new HashSet<String>(Arrays.asList(params));
            this.prefixes = prefixes;
        }

        abstract boolean applies(String host, String path);

        boolean removes(String key) {
            if (params.contains(key)) return true;
            for (String p : prefixes)
                if (key.startsWith(p)) return true;
            return false;
        }
    }

    private static final Pattern GOOGLE_HOST = Pattern.compile("(.+\\.)?google\\.[a-z]{2,3}(\\.[a-z]{2})?");
    private static final Pattern AMAZON_HOST = Pattern.compile("(.+\\.)?amazon\\.[a-z]{2,3}(\\.[a-z]{2})?");
    private static final Pattern AMAZON_REF_PATH = Pattern.compile("/ref=[^/]*");

    private static final List<Rule> SITE_RULES = new ArrayList<Rule>();

    private static Rule domains(final String[] domains, final String pathContains, String[] params,
                                String... prefixes) {
        return new Rule(params, prefixes) {
            @Override
            boolean applies(String host, String path) {
                if (pathContains != null && !path.contains(pathContains)) return false;
                for (String d : domains)
                    if (hostMatches(host, d)) return true;
                return false;
            }
        };
    }

    static {
        SITE_RULES.add(domains(new String[]{"youtube.com", "youtu.be", "youtube-nocookie.com"}, null,
                new String[]{"si", "feature", "pp", "ab_channel"}));
        SITE_RULES.add(domains(new String[]{"twitter.com", "x.com", "fxtwitter.com", "vxtwitter.com"}, null,
                new String[]{"ref_src", "ref_url", "cxt"}));
        SITE_RULES.add(domains(new String[]{"twitter.com", "x.com", "fxtwitter.com", "vxtwitter.com"}, "/status",
                new String[]{"s", "t"}));
        SITE_RULES.add(domains(new String[]{"spotify.com"}, null, new String[]{"si", "nd", "dlsi"}));
        SITE_RULES.add(domains(new String[]{"instagram.com"}, null, new String[]{"igsh", "igshid"}));
        SITE_RULES.add(domains(new String[]{"reddit.com", "redd.it"}, null,
                new String[]{"share_id", "ref", "ref_source", "correlation_id", "$deep_link", "$3p",
                        "$original_url"}));
        SITE_RULES.add(domains(new String[]{"facebook.com", "fb.com", "fb.watch"}, null,
                new String[]{"mibextid", "refsrc", "fref", "_rdr", "sfnsn"}, "__cft__", "__tn__", "__xts__"));
        SITE_RULES.add(domains(new String[]{"tiktok.com"}, null,
                new String[]{"_t", "_r", "_d", "is_from_webapp", "sender_device", "u_code", "share_app_id",
                        "share_link_id", "share_item_id", "tt_from", "sec_user_id", "social_sharing",
                        "checksum", "share_app_name", "timestamp", "user_id"}));
        SITE_RULES.add(domains(new String[]{"linkedin.com"}, null,
                new String[]{"trk", "trkinfo", "trackingid", "refid", "lipi", "midtoken", "midsig",
                        "trkemail", "eid", "otptoken", "originalsubdomain", "rcm"}));
        SITE_RULES.add(new Rule(new String[]{"ved", "ei", "gs_lcp", "gs_lp", "sxsrf", "sca_esv", "uact",
                "sclient", "oq", "iflsig", "biw", "bih", "dpr"}) {
            @Override
            boolean applies(String host, String path) {
                return GOOGLE_HOST.matcher(host).matches() && path.startsWith("/search");
            }
        });
        SITE_RULES.add(new Rule(new String[]{"ref_", "ref", "linkcode", "linkid", "content-id"},
                "pf_rd_", "pd_rd_") {
            @Override
            boolean applies(String host, String path) {
                return AMAZON_HOST.matcher(host).matches();
            }
        });
        // Search-related parameters are only noise on product pages.
        SITE_RULES.add(new Rule(new String[]{"qid", "sr", "sprefix", "crid", "keywords"}) {
            @Override
            boolean applies(String host, String path) {
                return AMAZON_HOST.matcher(host).matches()
                        && (path.contains("/dp/") || path.contains("/gp/product/"));
            }
        });
    }

    /** True if host is domain or a subdomain of it. */
    public static boolean hostMatches(String host, String domain) {
        if (host == null || domain == null) return false;
        while (domain.endsWith("/")) domain = domain.substring(0, domain.length() - 1);
        host = host.toLowerCase(Locale.ROOT);
        domain = domain.toLowerCase(Locale.ROOT);
        return host.equals(domain) || host.endsWith("." + domain);
    }

    /** True if the string is a single http(s) URL (no whitespace). */
    public static boolean isSingleUrl(String s) {
        if (s == null) return false;
        String l = s.toLowerCase(Locale.ROOT);
        if (!(l.startsWith("http://") || l.startsWith("https://"))) return false;
        for (int i = 0; i < s.length(); i++)
            if (Character.isWhitespace(s.charAt(i))) return false;
        return true;
    }

    private static String hostOf(String authority) {
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        if (!authority.startsWith("[")) {
            int colon = authority.lastIndexOf(':');
            if (colon >= 0) authority = authority.substring(0, colon);
        }
        return authority.toLowerCase(Locale.ROOT);
    }

    /** Returns the URL without tracking parameters, or the same string if nothing was removed. */
    public static String clean(String url) {
        if (!isSingleUrl(url)) return url;

        String fragment = "";
        String rest = url;
        int hash = rest.indexOf('#');
        if (hash >= 0) {
            fragment = rest.substring(hash);
            rest = rest.substring(0, hash);
        }
        String query = null;
        int q = rest.indexOf('?');
        if (q >= 0) {
            query = rest.substring(q + 1);
            rest = rest.substring(0, q);
        }
        int schemeEnd = rest.indexOf("://") + 3;
        int pathStart = rest.indexOf('/', schemeEnd);
        String authority = pathStart >= 0 ? rest.substring(schemeEnd, pathStart) : rest.substring(schemeEnd);
        String path = pathStart >= 0 ? rest.substring(pathStart) : "";
        String host = hostOf(authority);
        if (host.length() == 0) return url;

        List<Rule> rules = new ArrayList<Rule>();
        String lowerPath = path.toLowerCase(Locale.ROOT);
        for (Rule r : SITE_RULES)
            if (r.applies(host, lowerPath)) rules.add(r);

        String newPath = path;
        if (AMAZON_HOST.matcher(host).matches())
            newPath = AMAZON_REF_PATH.matcher(path).replaceAll("");

        StringBuilder kept = new StringBuilder();
        if (query != null) {
            for (String part : query.split("&")) {
                if (part.length() == 0) continue;
                int eq = part.indexOf('=');
                String key = (eq >= 0 ? part.substring(0, eq) : part).toLowerCase(Locale.ROOT);
                if (isTracker(key, rules)) continue;
                if (kept.length() > 0) kept.append('&');
                kept.append(part);
            }
        }

        String result = rest.substring(0, pathStart >= 0 ? pathStart : rest.length()) + newPath
                + (kept.length() > 0 ? "?" + kept : "") + fragment;
        return result.equals(url) ? url : result;
    }

    private static boolean isTracker(String key, List<Rule> rules) {
        if (GLOBAL_PARAMS.contains(key)) return true;
        for (String p : GLOBAL_PREFIXES)
            if (key.startsWith(p)) return true;
        for (Rule r : rules)
            if (r.removes(key)) return true;
        return false;
    }

    private static final Pattern URL_IN_TEXT = Pattern.compile("https?://[^\\s<>\"']+", Pattern.CASE_INSENSITIVE);

    /** Cleans every URL found inside free text, leaving the rest of the text untouched. */
    public static String cleanText(String text) {
        if (text == null) return null;
        Matcher m = URL_IN_TEXT.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String url = m.group();
            int end = url.length();
            while (end > 0 && ".,;:!?)]}".indexOf(url.charAt(end - 1)) >= 0) end--;
            String cleaned = clean(url.substring(0, end)) + url.substring(end);
            m.appendReplacement(out, Matcher.quoteReplacement(cleaned));
        }
        m.appendTail(out);
        return out.toString();
    }
}
