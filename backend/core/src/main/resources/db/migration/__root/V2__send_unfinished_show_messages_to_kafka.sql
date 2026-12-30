-- Until v0.1.1, Booking received these messages inside the process. Its listeners no longer do it, so
-- nobody would deliver what they left unfinished. Now the listener that sends to Kafka does it
UPDATE events.event_publication
SET listener_id = 'org.springframework.modulith.events.support.EventExternalizerModuleListener.externalize(java.lang.Object)'
WHERE listener_id IN (
  'com.butaca.core.booking.infrastructure.ShowPublishedListener.on(com.butaca.contracts.catalog.ShowPublished)',
  'com.butaca.core.booking.infrastructure.SalesPolicyChangedListener.on(com.butaca.contracts.catalog.SalesPolicyChanged)'
);
