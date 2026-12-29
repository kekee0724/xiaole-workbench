package com.xiaole.workbench.knowledge.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 演示版向量与检索打分工具（零外部依赖、可复现）。
 * - embed: 中文 bigram + 英文/数字词经 FNV-1a 映射到 24 维并 L2 归一化，作为演示 embedding；
 * - cosine: 归一化向量的余弦相似度；
 * - keywordScore: BM25 近似（词频饱和 + 覆盖率 + IDF 近似），归一化到 0..1；
 * - 生产版应将 embed 换成真实 embedding 模型并将向量列换为 pgvector vector(1536)。
 */
public final class VectorMath {

    public static final int DIM = 128;
    private static final double K1 = 1.5;
    private static final double B = 0.75;
    private static final double AVG_DL = 260.0;
    private static final Map<Long, double[]> EMBEDDING_CACHE = new ConcurrentHashMap<>();

    private VectorMath() {}

    /** 缓存 chunk 的向量，避免每次检索重复解析 JSON。 */
    public static void cacheEmbedding(long chunkId, String json) {
        double[] vector = parseVector(json);
        if (vector != null) {
            EMBEDDING_CACHE.put(chunkId, vector);
        }
    }

    public static void clearCache() {
        EMBEDDING_CACHE.clear();
    }

    public static String toJson(double[] vector) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.ROOT, "%.6f", vector[i]));
        }
        return sb.append(']').toString();
    }

    public static double[] parseVector(String json) {
        if (json == null || json.isBlank()) return null;
        String body = json.trim();
        if (body.startsWith("[")) body = body.substring(1);
        if (body.endsWith("]")) body = body.substring(0, body.length() - 1);
        String[] parts = body.split(",");
        double[] out = new double[DIM];
        for (int i = 0; i < Math.min(parts.length, DIM); i++) {
            try {
                out[i] = Double.parseDouble(parts[i].trim());
            } catch (NumberFormatException ignored) {
                out[i] = 0;
            }
        }
        return out;
    }

    public static double[] embeddingOf(long chunkId, String content, String embeddingJson) {
        double[] cached = EMBEDDING_CACHE.get(chunkId);
        if (cached != null) return cached;
        double[] parsed = parseVector(embeddingJson);
        if (parsed != null) {
            EMBEDDING_CACHE.put(chunkId, parsed);
            return parsed;
        }
        return embed(content);
    }

    /** 确定性 24 维主题向量。 */
    public static double[] embed(String text) {
        double[] vec = new double[DIM];
        for (String term : tokenize(text)) {
            int idx = Math.floorMod(fnva(term), DIM);
            vec[idx] += 1.0 + Math.log(1.0 + term.length());
        }
        double norm = 0;
        for (double v : vec) norm += v * v;
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < DIM; i++) vec[i] /= norm;
        }
        return vec;
    }

    public static double cosine(double[] a, double[] b) {
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na == 0 || nb == 0) return 0;
        return Math.max(0, Math.min(1, dot / Math.sqrt(na * nb)));
    }

    /** BM25 近似关键词分：IDF 加权命中覆盖率 × 词频饱和，归一化到 0..1，避免长文本词频虚高。 */
    public static double keywordScore(String query, String content) {
        List<String> qTerms = distinct(tokenize(query));
        if (qTerms.isEmpty()) return 0;
        Map<String, Integer> tf = new HashMap<>();
        int dl = 0;
        for (String term : tokenize(content)) {
            tf.merge(term, 1, Integer::sum);
            dl++;
        }
        if (dl == 0) return 0;
        double matchedIdf = 0;
        double totalIdf = 0;
        for (String term : qTerms) {
            double df = 8 + Math.floorMod(fnva(term), 60);
            double idf = Math.log(1.0 + 3200.0 / df);
            totalIdf += idf;
            int freq = tf.getOrDefault(term, 0);
            if (freq > 0) {
                double saturation = (freq * (K1 + 1.0)) / (freq + K1 * (1.0 - B + B * dl / AVG_DL));
                matchedIdf += idf * saturation / (K1 + 1.0);
            }
        }
        double coverage = qTerms.stream().filter(tf::containsKey).count() / (double) qTerms.size();
        return totalIdf > 0 ? (matchedIdf / totalIdf) * (0.4 + 0.6 * coverage) : 0;
    }

    /** 中文 bigram + 英文/数字词切分，滤掉常见停用单字。 */
    public static List<String> tokenize(String text) {
        List<String> terms = new ArrayList<>();
        if (text == null) return terms;
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder cjk = new StringBuilder();
        StringBuilder latin = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c) && c < 0x2e80) {
                latin.append(c);
            } else {
                flushLatin(latin, terms);
                if (Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN) {
                    cjk.append(c);
                } else {
                    flushCjk(cjk, terms);
                }
            }
        }
        flushLatin(latin, terms);
        flushCjk(cjk, terms);
        return terms;
    }

    private static void flushLatin(StringBuilder latin, List<String> terms) {
        if (latin.length() >= 2) {
            terms.add(latin.toString());
        } else if (latin.length() == 1 && Character.isDigit(latin.charAt(0))) {
            terms.add(latin.toString());
        }
        latin.setLength(0);
    }

    private static void flushCjk(StringBuilder cjk, List<String> terms) {
        for (int i = 0; i + 1 < cjk.length(); i++) {
            String bigram = cjk.substring(i, i + 2);
            if (!bigram.equals("的是") && !bigram.equals("了什") && !bigram.equals("如何")) {
                terms.add(bigram);
            }
        }
        cjk.setLength(0);
    }

    public static List<String> distinctTerms(String text) {
        return distinct(tokenize(text));
    }

    private static List<String> distinct(List<String> terms) {
        return new ArrayList<>(new java.util.LinkedHashSet<>(terms));
    }

    /** 中文约 1.5 字符/token，英文按空格词计，用于 chunk 500-800 token 策略校验。 */
    public static int estimateTokens(String text) {
        if (text == null || text.isEmpty()) return 0;
        int han = 0;
        for (int i = 0; i < text.length(); i++) {
            if (Character.UnicodeScript.of(text.charAt(i)) == Character.UnicodeScript.HAN) han++;
        }
        int latinWords = text.replaceAll("[\\u4e00-\\u9fff]", " ").trim().split("\\s+").length;
        return (int) Math.ceil(han / 1.5) + latinWords;
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static int fnva(String s) {
        int hash = 0x811c9dc5;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            hash ^= (b & 0xff);
            hash *= 0x01000193;
        }
        return hash;
    }
}
