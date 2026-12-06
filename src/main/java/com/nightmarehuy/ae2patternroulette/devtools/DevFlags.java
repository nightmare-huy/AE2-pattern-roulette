package com.nightmarehuy.ae2patternroulette.devtools;

/** Development-only switches. Enabled only when the environment variable AE2PR_AUTOSHOT=1 is set (CI screenshot job). */
public final class DevFlags {
    public static final boolean AUTOSHOT = "1".equals(System.getenv("AE2PR_AUTOSHOT"));

    private DevFlags() {}
}
