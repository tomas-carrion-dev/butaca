-- As V2, for the messages between Booking and Payments. Until v0.1.1, both received them inside the process.
-- Without this, a purchase that was halfway during the update would never end
UPDATE events.event_publication
SET listener_id = 'org.springframework.modulith.events.support.EventExternalizerModuleListener.externalize(java.lang.Object)'
WHERE listener_id IN (
  'com.butaca.core.payments.infrastructure.PaymentCommandListener.on(com.butaca.contracts.booking.AuthorizePayment)',
  'com.butaca.core.payments.infrastructure.PaymentCommandListener.on(com.butaca.contracts.booking.CapturePayment)',
  'com.butaca.core.payments.infrastructure.PaymentCommandListener.on(com.butaca.contracts.booking.VoidPayment)',
  'com.butaca.core.payments.infrastructure.PaymentCommandListener.on(com.butaca.contracts.booking.RefundPayment)',
  'com.butaca.core.booking.infrastructure.PaymentResultsListener.on(com.butaca.contracts.payments.PaymentAuthorized)',
  'com.butaca.core.booking.infrastructure.PaymentResultsListener.on(com.butaca.contracts.payments.PaymentDeclined)',
  'com.butaca.core.booking.infrastructure.PaymentResultsListener.on(com.butaca.contracts.payments.PaymentUnavailable)',
  'com.butaca.core.booking.infrastructure.PaymentResultsListener.on(com.butaca.contracts.payments.PaymentCaptured)',
  'com.butaca.core.booking.infrastructure.PaymentResultsListener.on(com.butaca.contracts.payments.PaymentCaptureFailed)',
  'com.butaca.core.booking.infrastructure.PaymentResultsListener.on(com.butaca.contracts.payments.PaymentVoided)',
  'com.butaca.core.booking.infrastructure.PaymentResultsListener.on(com.butaca.contracts.payments.PaymentRefunded)'
);
