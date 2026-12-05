package com.voiceguard.policy.model;

/**
 * Risk severity classification for policies, violations, and audit summaries.
 */
public enum Severity {
    NONE(0, 0),
    LOW(1, 15),
    MEDIUM(2, 35),
    HIGH(3, 65),
    CRITICAL(4, 90);

    private final int rank;
    private final int riskPoints;

    Severity(int rank, int riskPoints) {
        this.rank = rank;
        this.riskPoints = riskPoints;
    }

    public int getRank() {
        return rank;
    }

    public int getRiskPoints() {
        return riskPoints;
    }

    public static Severity max(Severity a, Severity b) {
        return a.rank >= b.rank ? a : b;
    }
}
