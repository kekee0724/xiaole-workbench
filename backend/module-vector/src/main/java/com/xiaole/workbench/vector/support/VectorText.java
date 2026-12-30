package com.xiaole.workbench.vector.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 与移植源 server/src/actions.ts 一致的脱敏、分词、TF 统计与 cyrb53 哈希。
 * 中文按单字/bigram/trigram 切分，英文数字按词切分；稀疏向量 TF-IDF，不依赖外部 embedding。
 */
public final class VectorText {
    private static final int MAX_TERM_LENGTH = 64;

    private static final Pattern ID_CARD = Pattern.compile("(?<!\\d)\\d{17}[\\dXx](?!\\d)");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<!\\d)\\d{12,}(?!\\d)");

    private static final Pattern LATIN_TOKEN = Pattern.compile("[a-z][a-z0-9+#.\\-]{1,}|[0-9]+k?");
    private static final Pattern CJK_RUN = Pattern.compile("[\\u4e00-\\u9fff]+");

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, Integer>> TF_TYPE =
            new TypeReference<>() {};

    private VectorText() {}

    /** 入库脱敏：身份证、手机号、邮箱、长号码依次打码。 */
    public static String redact(String s) {
        if (s == null) return "";
        String out = ID_CARD.matcher(s).replaceAll("[身份证已打码]");
        out = PHONE.matcher(out).replaceAll("[手机号已打码]");
        out = EMAIL.matcher(out).replaceAll("[邮箱已打码]");
        out = LONG_NUMBER.matcher(out).replaceAll("[长号码已打码]");
        return out;
    }

    /** 中文单字/bigram/trigram + 英文数字词分词，词长截断到 vector_terms.term 的 64。 */
    public static String[] tokenize(String text) {
        String lower = text.toLowerCase();
        java.util.List<String> toks = new java.util.ArrayList<>();
        Matcher latin = LATIN_TOKEN.matcher(lower);
        while (latin.find()) {
            toks.add(cap(latin.group()));
        }
        Matcher cjk = CJK_RUN.matcher(lower);
        while (cjk.find()) {
            String run = cjk.group();
            for (int i = 0; i < run.length(); i++) {
                toks.add(cap(run.substring(i, i + 1)));
            }
            for (int i = 0; i < run.length() - 1; i++) {
                toks.add(cap(run.substring(i, i + 2)));
            }
            for (int i = 0; i < run.length() - 2; i++) {
                toks.add(cap(run.substring(i, i + 3)));
            }
        }
        return toks.toArray(new String[0]);
    }

    private static String cap(String s) {
        return s.length() > MAX_TERM_LENGTH ? s.substring(0, MAX_TERM_LENGTH) : s;
    }

    public static Map<String, Integer> termFreq(String text) {
        Map<String, Integer> tf = new LinkedHashMap<>();
        for (String t : tokenize(text)) {
            tf.merge(t, 1, Integer::sum);
        }
        return tf;
    }

    /** cyrb53 双路哈希，用于 「会话|时间|发送方|正文」 去重键。 */
    public static String hashKey(String str) {
        int h1 = 0xdeadbeef ^ 0;
        int h2 = 0x41c6ce57 ^ 0;
        for (int i = 0; i < str.length(); i++) {
            int ch = str.charAt(i);
            h1 = (h1 ^ ch) * (int) 2654435761L;
            h2 = (h2 ^ ch) * (int) 1597334677L;
        }
        h1 = (h1 ^ (h1 >>> 16)) * (int) 2246822507L ^ (h2 ^ (h2 >>> 13)) * (int) 3266489909L;
        h2 = (h2 ^ (h2 >>> 16)) * (int) 2246822507L ^ (h1 ^ (h1 >>> 13)) * (int) 3266489909L;
        return String.format("%08x%08x%x", h2, h1, str.length());
    }

    public static String writeTf(Map<String, Integer> tf) {
        try {
            return MAPPER.writeValueAsString(tf);
        } catch (Exception ex) {
            throw new IllegalStateException("无法序列化 TF 词频", ex);
        }
    }

    public static Map<String, Integer> readTf(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return MAPPER.readValue(json, TF_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
