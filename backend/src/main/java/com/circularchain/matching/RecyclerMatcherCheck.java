package com.circularchain.matching;

import java.util.List;

/**
 * Tiny executable check kept from the original plain-Java work.
 * Run with {@code java com.circularchain.matching.RecyclerMatcherCheck}.
 */
public final class RecyclerMatcherCheck {

    private RecyclerMatcherCheck() {
    }

    public static void main(String[] args) {
        List<MatchResult> results = new RecyclerMatcher()
                .rank(DemoData.sampleRecyclers(), DemoData.sampleLot(), MatchConfig.defaults());

        check(!results.isEmpty(), "at least one recycler is ranked");
        check(results.size() == 2, "unverified and non-accepting recyclers are filtered out");
        check(results.get(0).recyclerId() == 1L, "the best net return with reliability ranks first");
        check(results.stream().allMatch(r -> r.score().doubleValue() >= 0 && r.score().doubleValue() <= 100),
                "every score is within 0..100");
        check(results.stream().allMatch(r -> r.explanation() != null && !r.explanation().isBlank()),
                "every result has an explanation");
        check(results.get(0).netReturn().compareTo(results.get(1).netReturn()) >= 0,
                "the top result has the highest net return");

        System.out.println("RecyclerMatcherCheck: all checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("FAILED: " + message);
        }
    }
}
