package com.butaca.core.payments.domain;

import com.butaca.core.payments.domain.ProviderAnswer.Approved;
import com.butaca.core.payments.domain.ProviderAnswer.Declined;
import com.butaca.core.payments.domain.ProviderAnswer.Invalid;
import com.butaca.core.payments.domain.ProviderAnswer.NotProcessed;
import com.butaca.core.payments.domain.ProviderAnswer.NotSent;
import com.butaca.core.payments.domain.ProviderAnswer.Unexpected;
import com.butaca.core.payments.domain.ProviderAnswer.Unknown;
import com.butaca.core.payments.domain.Verdict.Alarming;
import com.butaca.core.payments.domain.Verdict.Settled;
import com.butaca.core.payments.domain.Verdict.Unresolved;

/** What Payments asks a provider to do. */
public enum Operation {
    /** Without an answer it can end as not processed, because nothing was charged. */
    AUTHORIZE {
        @Override
        public Verdict verdictOn(ProviderAnswer answer) {
            return switch (answer) {
                case Approved _ -> new Settled(Outcome.APPROVED);
                case Declined _, Invalid _ -> new Settled(Outcome.DECLINED);
                case NotSent _, NotProcessed _ -> new Settled(Outcome.NOT_PROCESSED);
                case Unknown _ -> new Unresolved();
                case Unexpected(var description) -> new Alarming(description);
            };
        }
    },

    CAPTURE {
        @Override
        public Verdict verdictOn(ProviderAnswer answer) {
            return answer instanceof Declined ? new Settled(Outcome.DECLINED) : untilApproved(answer);
        }
    },

    VOID {
        @Override
        public Verdict verdictOn(ProviderAnswer answer) {
            return untilApproved(answer);
        }
    },

    REFUND {
        @Override
        public Verdict verdictOn(ProviderAnswer answer) {
            return untilApproved(answer);
        }
    };

    public abstract Verdict verdictOn(ProviderAnswer answer);

    /** Once there are funds, the request is repeated until the provider does it. */
    private static Verdict untilApproved(ProviderAnswer answer) {
        return switch (answer) {
            case Approved _ -> new Settled(Outcome.APPROVED);
            case NotSent _, NotProcessed _, Unknown _ -> new Unresolved();
            case Declined _ -> new Alarming("the provider declined it");
            case Invalid _ -> new Alarming("the provider did not accept the request");
            case Unexpected(var description) -> new Alarming(description);
        };
    }
}
