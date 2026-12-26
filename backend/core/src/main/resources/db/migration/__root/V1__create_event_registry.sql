-- Spring Modulith's event registry. Copied from spring-modulith-events-jdbc 2.2.0, schema version 2:
-- org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql
CREATE SCHEMA events;

CREATE TABLE events.event_publication
(
  id                     UUID NOT NULL,
  listener_id            TEXT NOT NULL,
  event_type             TEXT NOT NULL,
  serialized_event       TEXT NOT NULL,
  publication_date       TIMESTAMP WITH TIME ZONE NOT NULL,
  completion_date        TIMESTAMP WITH TIME ZONE,
  status                 TEXT,
  completion_attempts    INT,
  last_resubmission_date TIMESTAMP WITH TIME ZONE,
  CONSTRAINT event_publication_pkey PRIMARY KEY (id)
);
CREATE INDEX event_publication_serialized_event_hash_idx ON events.event_publication USING hash(serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON events.event_publication (completion_date);
