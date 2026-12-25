package com.butaca.provider.domain;

public enum DeclineReason {
    UNKNOWN_TOKEN,
    DECLINED_BY_ISSUER,
    NOT_AUTHORIZED,
    ALREADY_CAPTURED,
    ALREADY_VOIDED,
    NOT_CAPTURED,
    ALREADY_REFUNDED
}
