package com.circularchain.matching;

/** Run with {@code java com.circularchain.matching.Demo} to see the ranking. */
public final class Demo {

    private Demo() {
    }

    public static void main(String[] args) {
        RecyclerMatcher matcher = new RecyclerMatcher();
        var results = matcher.rank(DemoData.sampleRecyclers(), DemoData.sampleLot(), MatchConfig.defaults());
        System.out.println("Lot #" + DemoData.sampleLot().id()
                + " (" + DemoData.sampleLot().totalWeightKg() + " kg) ranked recyclers:");
        for (MatchResult r : results) {
            System.out.printf("  %-24s score=%6s net=Rs %8s dist=%5s km%n",
                    r.recyclerName(), r.score().toPlainString(),
                    r.netReturn().toPlainString(), r.distanceKm().toPlainString());
            System.out.println("      " + r.explanation());
        }
    }
}
