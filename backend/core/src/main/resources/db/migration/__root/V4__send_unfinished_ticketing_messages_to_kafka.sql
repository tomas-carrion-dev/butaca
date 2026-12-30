-- As V2 and V3, for the messages between Booking and Ticketing. Until v0.1.1, both received them inside the
-- process. Without this, an order that was paid during the update would never have its tickets
UPDATE events.event_publication
SET listener_id = 'org.springframework.modulith.events.support.EventExternalizerModuleListener.externalize(java.lang.Object)'
WHERE listener_id IN (
  'com.butaca.core.ticketing.infrastructure.OrderConfirmedListener.on(com.butaca.contracts.booking.OrderConfirmed)',
  'com.butaca.core.booking.infrastructure.IssueResultsListener.on(com.butaca.contracts.ticketing.TicketsIssued)',
  'com.butaca.core.booking.infrastructure.IssueResultsListener.on(com.butaca.contracts.ticketing.TicketIssueFailed)'
);
