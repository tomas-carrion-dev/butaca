package com.butaca.provider.domain;

/**
 * What the merchant asks to authorize.
 *
 * @param reference how the merchant calls this purchase
 */
public record Purchase(String reference, long amountMinorUnits, String currency, PaymentToken token) {}
