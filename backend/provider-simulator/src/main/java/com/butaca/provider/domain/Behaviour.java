package com.butaca.provider.domain;

public enum Behaviour {
    APPROVE,
    DECLINE,
    /** Processes at once and answers later. */
    SLOW,
    /** Never answers, and processes later. */
    LATE,
    /** Processes at once and never answers. */
    LOSE_ANSWER,
    /** Never processes and never answers. */
    LOSE_REQUEST
}
