package com.circularchain.ai;

/** Outcome of one inference request. Only OK carries a usable label. */
public enum InferenceStatus {
    OK,
    UNCERTAIN,
    UNSUPPORTED_CATEGORY,
    UNAVAILABLE,
    TIMEOUT,
    INVALID
}
