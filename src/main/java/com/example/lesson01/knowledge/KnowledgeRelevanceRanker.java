package com.example.lesson01.knowledge;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class KnowledgeRelevanceRanker {
    private static final Pattern LATIN_TERM = Pattern.compile("[a-z0-9][a-z0-9._+-]*");
    private static final Pattern HAN_RUN = Pattern.compile("[\\p{IsHan}]+");
    private static final Pattern NON_TERM = Pattern.compile("[^a-z0-9\\p{IsHan}]+");
    private static final String HAN_STOP_CHARACTERS = "的了是在和与及或有为请问怎如何什么这那一";
    private static final Set<String> STOP_TERMS = Set.of(
            "什么", "怎么", "如何", "是否", "可以", "请问", "一下", "这个", "那个",
            "the", "what", "how", "why", "is", "are", "please", "about"
    );

    private final KnowledgeProperties.Relevance properties;

    public KnowledgeRelevanceRanker(KnowledgeProperties.Relevance properties) {
        this.properties = properties == null
                ? KnowledgeProperties.Relevance.defaults()
                : properties;
    }

    public Assessment assess(String query, List<KnowledgeSearchResult> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return new Assessment(List.of(), List.of(), "NO_CANDIDATES", 0);
        }

        Set<String> queryTerms = extractTerms(query);
        List<RankedCandidate> ranked = candidates.stream()
                .map(candidate -> rank(query, queryTerms, candidate))
                .sorted(Comparator.comparingDouble(RankedCandidate::finalScore)
                        .thenComparingDouble(item -> item.result().score())
                        .reversed())
                .toList();
        List<RankedCandidate> eligible = ranked.stream()
                .filter(RankedCandidate::eligible)
                .toList();
        if (eligible.isEmpty()) {
            return new Assessment(List.of(), ranked, "LOW_CONFIDENCE", topScoreGap(ranked));
        }

        double scoreGap = topScoreGap(eligible);
        RankedCandidate top = eligible.getFirst();
        boolean strongVectorMatch = top.result().score() >= properties.strongVectorThreshold();
        boolean weakAmbiguousMatch = !strongVectorMatch
                && eligible.size() > 1
                && top.finalScore() < properties.weakAmbiguityCeiling()
                && top.lexicalScore() < properties.minLexicalScore() * 2
                && scoreGap < properties.minTopScoreGap();
        if (weakAmbiguousMatch) {
            return new Assessment(List.of(), ranked, "AMBIGUOUS_WEAK_MATCH", scoreGap);
        }

        List<KnowledgeSearchResult> accepted = eligible.stream()
                .map(RankedCandidate::result)
                .toList();
        return new Assessment(
                accepted,
                ranked,
                strongVectorMatch ? "ACCEPTED_STRONG_VECTOR" : "ACCEPTED_HYBRID",
                scoreGap
        );
    }

    private RankedCandidate rank(
            String query,
            Set<String> queryTerms,
            KnowledgeSearchResult candidate
    ) {
        double vectorScore = clamp(candidate.score());
        double lexicalScore = lexicalScore(query, queryTerms, candidate);
        double totalWeight = properties.vectorWeight() + properties.lexicalWeight();
        double finalScore = totalWeight <= 0
                ? vectorScore
                : (vectorScore * properties.vectorWeight()
                        + lexicalScore * properties.lexicalWeight()) / totalWeight;
        boolean eligible = vectorScore >= properties.strongVectorThreshold()
                || (lexicalScore >= properties.minLexicalScore()
                        && finalScore >= properties.minFinalScore());
        return new RankedCandidate(candidate, lexicalScore, clamp(finalScore), eligible);
    }

    private double lexicalScore(
            String query,
            Set<String> queryTerms,
            KnowledgeSearchResult candidate
    ) {
        if (queryTerms.isEmpty()) {
            return 0;
        }
        String excerpt = normalize(candidate.excerpt());
        String metadata = normalize(String.join(" ",
                valueOrEmpty(candidate.fileName()),
                valueOrEmpty(candidate.sectionTitle())
        ));
        long excerptMatches = queryTerms.stream().filter(excerpt::contains).count();
        long metadataMatches = queryTerms.stream().filter(metadata::contains).count();
        double excerptCoverage = (double) excerptMatches / queryTerms.size();
        double metadataCoverage = (double) metadataMatches / queryTerms.size();
        double score = excerptCoverage + metadataCoverage * 0.25;

        String compactQuery = NON_TERM.matcher(normalize(query)).replaceAll("");
        String compactCandidate = NON_TERM.matcher(excerpt + metadata).replaceAll("");
        if (compactQuery.length() >= 2
                && compactQuery.length() <= 32
                && compactCandidate.contains(compactQuery)) {
            score += 0.2;
        }
        return clamp(score);
    }

    private Set<String> extractTerms(String query) {
        String normalized = normalize(query);
        Set<String> terms = new LinkedHashSet<>();

        Matcher latinMatcher = LATIN_TERM.matcher(normalized);
        while (latinMatcher.find()) {
            addTerm(terms, latinMatcher.group());
        }

        Matcher hanMatcher = HAN_RUN.matcher(normalized);
        while (hanMatcher.find()) {
            String run = hanMatcher.group();
            for (int index = 0; index < run.length(); index++) {
                String character = run.substring(index, index + 1);
                if (!HAN_STOP_CHARACTERS.contains(character)) {
                    terms.add(character);
                }
            }
            for (int index = 0; index < run.length() - 1; index++) {
                addTerm(terms, run.substring(index, index + 2));
            }
        }
        return terms;
    }

    private void addTerm(Set<String> terms, String term) {
        if (term.length() >= 2 && !STOP_TERMS.contains(term)) {
            terms.add(term);
        }
    }

    private double topScoreGap(List<RankedCandidate> ranked) {
        if (ranked.isEmpty()) {
            return 0;
        }
        if (ranked.size() == 1) {
            return ranked.getFirst().finalScore();
        }
        return Math.max(0, ranked.getFirst().finalScore() - ranked.get(1).finalScore());
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    private String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    public record RankedCandidate(
            KnowledgeSearchResult result,
            double lexicalScore,
            double finalScore,
            boolean eligible
    ) {
        private Map<String, Object> traceDetails(boolean accepted) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("chunkId", result.chunkId());
            details.put("fileName", result.fileName());
            details.put("vectorScore", rounded(result.score()));
            details.put("lexicalScore", rounded(lexicalScore));
            details.put("finalScore", rounded(finalScore));
            details.put("accepted", accepted);
            return details;
        }
    }

    public record Assessment(
            List<KnowledgeSearchResult> accepted,
            List<RankedCandidate> ranked,
            String decision,
            double topScoreGap
    ) {
        public Map<String, Object> traceDetails() {
            Set<Long> acceptedChunkIds = accepted.stream()
                    .map(KnowledgeSearchResult::chunkId)
                    .collect(java.util.stream.Collectors.toSet());
            List<Map<String, Object>> rankings = new ArrayList<>();
            for (RankedCandidate candidate : ranked) {
                rankings.add(candidate.traceDetails(
                        acceptedChunkIds.contains(candidate.result().chunkId())
                ));
            }
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("decision", decision);
            details.put("topScoreGap", rounded(topScoreGap));
            details.put("rankings", rankings);
            return details;
        }
    }

    private static double rounded(double value) {
        return Math.round(value * 10_000d) / 10_000d;
    }
}
