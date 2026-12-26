package com.heritage.food.knowledge;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dependency-free hybrid retrieval for the curated heritage corpus.
 * BM25 provides precise lexical matching; signed feature-hash vectors add
 * fuzzy n-gram recall. Reciprocal Rank Fusion avoids incomparable raw scores.
 */
@Component
public class HybridRetriever {
    private static final int VECTOR_DIMENSIONS = 256;
    private static final double K1 = 1.5;
    private static final double B = 0.75;
    private static final double RRF_K = 60.0;

    public Index buildIndex(List<KnowledgeDocument> documents) {
        List<IndexedDocument> indexed = new ArrayList<>();
        Map<String, Integer> documentFrequency = new HashMap<>();
        double totalLength = 0;
        for (KnowledgeDocument document : documents) {
            if (document == null || document.content() == null || document.content().isBlank()) {
                continue;
            }
            List<String> terms = tokenize(document.searchableText());
            if (terms.isEmpty()) {
                continue;
            }
            Set<String> uniqueTerms = new HashSet<>(terms);
            uniqueTerms.forEach(term -> documentFrequency.merge(term, 1, Integer::sum));
            indexed.add(new IndexedDocument(document, terms, vectorize(terms)));
            totalLength += terms.size();
        }
        double averageLength = indexed.isEmpty() ? 1 : totalLength / indexed.size();
        return new Index(List.copyOf(indexed), Map.copyOf(documentFrequency), averageLength, Instant.now());
    }

    public List<RetrievedDocument> search(Index index, String query, int limit) {
        if (index == null || index.documents.isEmpty() || query == null || query.isBlank() || limit <= 0) {
            return List.of();
        }
        List<String> queryTerms = tokenize(query);
        if (queryTerms.isEmpty()) {
            return List.of();
        }
        Set<String> uniqueQueryTerms = new LinkedHashSet<>(queryTerms);
        double[] queryVector = vectorize(queryTerms);
        Map<String, Double> bm25Scores = new HashMap<>();
        Map<String, Double> vectorScores = new HashMap<>();

        for (IndexedDocument indexed : index.documents) {
            double bm25 = bm25(index, indexed, uniqueQueryTerms);
            double vector = cosine(queryVector, indexed.vector);
            if (bm25 > 0) {
                bm25Scores.put(indexed.document.id(), bm25);
            }
            if (vector > 0) {
                vectorScores.put(indexed.document.id(), vector);
            }
        }

        Map<String, Integer> bm25Ranks = ranks(index, bm25Scores);
        Map<String, Integer> vectorRanks = ranks(index, vectorScores);
        String normalizedQuery = normalize(query).replaceAll("[^\\p{IsHan}a-z0-9]", "");
        List<ScoredDocument> fused = new ArrayList<>();
        for (IndexedDocument indexed : index.documents) {
            String id = indexed.document.id();
            double score = 0;
            if (bm25Ranks.containsKey(id)) {
                score += 0.68 / (RRF_K + bm25Ranks.get(id));
            }
            if (vectorRanks.containsKey(id)) {
                score += 0.32 / (RRF_K + vectorRanks.get(id));
            }
            String normalizedName = normalize(indexed.document.foodName()).replaceAll("[^\\p{IsHan}a-z0-9]", "");
            if (!normalizedName.isEmpty() && (normalizedQuery.contains(normalizedName) || normalizedName.contains(normalizedQuery))) {
                score += 0.02;
            }
            if (score > 0) {
                fused.add(new ScoredDocument(indexed.document, score,
                        bm25Scores.getOrDefault(id, 0.0), vectorScores.getOrDefault(id, 0.0)));
            }
        }
        Set<String> mentionedFoods = new HashSet<>();
        for (IndexedDocument indexed : index.documents) {
            String foodName = indexed.document.foodName();
            String normalizedName = normalize(foodName).replaceAll("[^\\p{IsHan}a-z0-9]", "");
            if (!normalizedName.isEmpty() && normalizedQuery.contains(normalizedName)) {
                mentionedFoods.add(foodName);
            }
        }
        if (!mentionedFoods.isEmpty()) {
            fused = fused.stream()
                    .filter(item -> mentionedFoods.contains(item.document().foodName()))
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        }

        List<String> preferredSections = preferredSections(query);
        if (!preferredSections.isEmpty()) {
            List<ScoredDocument> intentMatches = fused.stream()
                    .filter(item -> preferredSections.contains(item.document().section()))
                    .toList();
            if (!intentMatches.isEmpty()) {
                fused = new ArrayList<>(intentMatches);
            }
        }
        fused.sort(Comparator.comparingDouble(ScoredDocument::score).reversed());
        double best = fused.isEmpty() ? 1 : fused.getFirst().score();
        return fused.stream().limit(limit)
                .map(item -> new RetrievedDocument(item.document, round(item.score / best), round(item.bm25), round(item.vector)))
                .toList();
    }

    public List<String> tokenize(String value) {
        String normalized = normalize(value);
        List<String> terms = new ArrayList<>();
        for (String word : normalized.split("[^a-z0-9]+")) {
            if (!word.isBlank()) {
                terms.add(word);
            }
        }
        int[] han = normalized.codePoints()
                .filter(codePoint -> Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN)
                .toArray();
        for (int i = 0; i < han.length; i++) {
            terms.add(new String(han, i, 1));
            if (i + 1 < han.length) {
                terms.add(new String(han, i, 2));
            }
        }
        return terms;
    }

    private double bm25(Index index, IndexedDocument document, Set<String> queryTerms) {
        double score = 0;
        for (String term : queryTerms) {
            int frequency = 0;
            for (String documentTerm : document.terms) {
                if (documentTerm.equals(term)) {
                    frequency++;
                }
            }
            if (frequency == 0) {
                continue;
            }
            int documentFrequency = index.documentFrequency.getOrDefault(term, 0);
            double inverseDocumentFrequency = Math.log(1 + (index.documents.size() - documentFrequency + 0.5)
                    / (documentFrequency + 0.5));
            double lengthNormalization = 1 - B + B * document.terms.size() / index.averageLength;
            score += inverseDocumentFrequency * frequency * (K1 + 1)
                    / (frequency + K1 * lengthNormalization);
        }
        return score;
    }

    private Map<String, Integer> ranks(Index index, Map<String, Double> scores) {
        List<IndexedDocument> sorted = index.documents.stream()
                .filter(document -> scores.containsKey(document.document.id()))
                .sorted(Comparator.comparingDouble((IndexedDocument document) ->
                        scores.get(document.document.id())).reversed())
                .toList();
        Map<String, Integer> ranks = new HashMap<>();
        for (int i = 0; i < sorted.size(); i++) {
            ranks.put(sorted.get(i).document.id(), i + 1);
        }
        return ranks;
    }

    private double[] vectorize(List<String> terms) {
        double[] vector = new double[VECTOR_DIMENSIONS];
        for (String term : terms) {
            int hash = term.hashCode();
            int slot = Math.floorMod(hash, VECTOR_DIMENSIONS);
            vector[slot] += (hash & 0x40000000) == 0 ? 1 : -1;
        }
        double norm = 0;
        for (double value : vector) {
            norm += value * value;
        }
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] /= norm;
            }
        }
        return vector;
    }

    private double cosine(double[] left, double[] right) {
        double result = 0;
        for (int i = 0; i < left.length; i++) {
            result += left[i] * right[i];
        }
        return Math.max(0, result);
    }

    private List<String> preferredSections(String question) {
        String normalized = normalize(question);
        List<String> sections = new ArrayList<>();
        if (normalized.contains("起源") || normalized.contains("历史") || normalized.contains("故事")
                || normalized.contains("文化") || normalized.contains("背景")) {
            sections.add("history");
        }
        if (normalized.contains("食材") || normalized.contains("配料") || normalized.contains("原料")
                || normalized.contains("材料")) {
            sections.add("ingredients");
        }
        if (normalized.contains("工艺") || normalized.contains("制作") || normalized.contains("步骤")
                || normalized.contains("流程")) {
            sections.add("process");
        }
        return sections;
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT).trim()
                .replace("怎么做", "制作工艺")
                .replace("如何做", "制作工艺")
                .replace("由来", "起源历史")
                .replace("来历", "起源历史")
                .replace("有什么故事", "文化历史");
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    public static final class Index {
        private final List<IndexedDocument> documents;
        private final Map<String, Integer> documentFrequency;
        private final double averageLength;
        private final Instant builtAt;

        private Index(List<IndexedDocument> documents, Map<String, Integer> documentFrequency,
                      double averageLength, Instant builtAt) {
            this.documents = documents;
            this.documentFrequency = documentFrequency;
            this.averageLength = averageLength;
            this.builtAt = builtAt;
        }

        public int documentCount() {
            return documents.size();
        }

        public Instant builtAt() {
            return builtAt;
        }
    }

    private record IndexedDocument(KnowledgeDocument document, List<String> terms, double[] vector) { }
    private record ScoredDocument(KnowledgeDocument document, double score, double bm25, double vector) { }
    public record RetrievedDocument(KnowledgeDocument document, double score, double bm25, double vector) { }
}
