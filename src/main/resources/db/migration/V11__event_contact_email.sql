-- COD-160 / US-29: an optional contact e-mail for an event, shown on its page under the organizer's name.
-- NULL when the organizer did not give one (all events created before this column).
ALTER TABLE events ADD COLUMN contact_email VARCHAR(254);
