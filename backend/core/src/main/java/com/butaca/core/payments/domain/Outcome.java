package com.butaca.core.payments.domain;

/** How an attempt ended. All of them are definite. */
public enum Outcome {
    APPROVED,
    DECLINED,
    /** The provider did not process the request and never will. */
    NOT_PROCESSED
}
