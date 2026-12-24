package com.butaca.contracts;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.ConfirmedTicket;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.NumberedSection;
import com.butaca.contracts.catalog.SalesPolicy;
import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.shared.BuyerId;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Valid examples of every message of stage 1. */
final class Examples {

    static final String ATTENDEE = "Ada Example";
    static final String PAYMENT_TOKEN = "test-token-approve";

    static final MessageHeaders HEADERS =
            new MessageHeaders(id(1), Instant.parse("2027-01-10T18:30:00.123456Z"), id(2));
    static final OrderId ORDER = new OrderId(id(3));
    static final ShowId SHOW = new ShowId(id(4));
    static final Instant STARTS_AT = Instant.parse("2027-03-20T21:00:00Z");
    static final Money PRICE = new Money(4500, Currency.getInstance("EUR"));
    static final SalesPolicy POLICY = new SalesPolicy(1, Instant.parse("2027-02-01T10:00:00Z"), 4);
    static final Seat SEAT = new Seat(new SeatId(id(5)), "A", 12);
    static final NumberedSection STALLS = new NumberedSection(new SectionId(id(6)), "Stalls", PRICE, List.of(SEAT));
    static final GeneralAdmissionSection FLOOR = new GeneralAdmissionSection(new SectionId(id(7)), "Floor", PRICE, 500);

    static final ConfirmedTicket SEATED = new ConfirmedTicket(ATTENDEE, SEAT);
    static final ConfirmedTicket STANDING = new ConfirmedTicket(ATTENDEE, null);

    static final AuthorizePayment AUTHORIZE_PAYMENT = new AuthorizePayment(HEADERS, ORDER, SHOW, PRICE, PAYMENT_TOKEN);

    private Examples() {}

    static Stream<Record> messages() {
        return Stream.of(
                showPublished(List.of(STALLS), List.of(FLOOR)),
                new SalesPolicyChanged(HEADERS, SHOW, POLICY),
                AUTHORIZE_PAYMENT,
                new CapturePayment(HEADERS, ORDER, SHOW),
                new VoidPayment(HEADERS, ORDER, SHOW),
                new RefundPayment(HEADERS, ORDER, SHOW),
                orderConfirmed(List.of(SEATED)),
                orderConfirmed(List.of(STANDING, STANDING)),
                new PaymentAuthorized(HEADERS, ORDER),
                new PaymentDeclined(HEADERS, ORDER),
                new PaymentUnavailable(HEADERS, ORDER),
                new PaymentCaptured(HEADERS, ORDER),
                new PaymentCaptureFailed(HEADERS, ORDER),
                new PaymentVoided(HEADERS, ORDER),
                new PaymentRefunded(HEADERS, ORDER),
                new TicketsIssued(HEADERS, ORDER),
                new TicketIssueFailed(HEADERS, ORDER));
    }

    static Stream<Record> messagesAndTheirParts() {
        return Stream.concat(messages(), Stream.of(HEADERS, SEAT, POLICY, STALLS, FLOOR, SEATED));
    }

    static ShowPublished showPublished(
            List<NumberedSection> numberedSections, List<GeneralAdmissionSection> generalAdmissionSections) {
        return new ShowPublished(
                HEADERS,
                SHOW,
                "Example Show",
                "Example Hall",
                STARTS_AT,
                POLICY,
                numberedSections,
                generalAdmissionSections);
    }

    static OrderConfirmed orderConfirmed(List<ConfirmedTicket> tickets) {
        return new OrderConfirmed(
                HEADERS, ORDER, new BuyerId(id(8)), SHOW, "Example Show", "Example Hall", STARTS_AT, "Stalls", tickets);
    }

    private static UUID id(int number) {
        return new UUID(0, number);
    }
}
