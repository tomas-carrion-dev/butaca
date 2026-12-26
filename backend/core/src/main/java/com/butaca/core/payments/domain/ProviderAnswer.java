package com.butaca.core.payments.domain;

import java.util.UUID;

/** What a provider answered to a request, or why there is no answer. */
public sealed interface ProviderAnswer {

    /** @param authorizationId how the provider calls the reserved funds */
    record Approved(UUID authorizationId) implements ProviderAnswer {}

    record Declined() implements ProviderAnswer {}

    /** The provider did not accept the content of the request, so it did not process it. */
    record Invalid() implements ProviderAnswer {}

    /** The request never left. */
    record NotSent() implements ProviderAnswer {}

    /** The provider did not process the request, and there is no time left for it to arrive. */
    record NotProcessed() implements ProviderAnswer {}

    /** The provider may have processed the request or not. */
    record Unknown() implements ProviderAnswer {}

    /** @param description for the log, without anything that the provider wrote */
    record Unexpected(String description) implements ProviderAnswer {}
}
