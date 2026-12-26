-- The relay looks for unsent events every second. Almost all rows are already sent,
-- so this index holds only the few that are not.

create index idx_outbox_event_unsent on outbox_event (id) where sent_at is null;
