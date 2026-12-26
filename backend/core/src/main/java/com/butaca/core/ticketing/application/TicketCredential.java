package com.butaca.core.ticketing.application;

/**
 * What a QR code says.
 *
 * @param version only the current one of the ticket lets someone enter
 */
public record TicketCredential(TicketId ticket, int version) {}
