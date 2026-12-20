-- COD-17 / US-09: a Club Manager creates events for their club with a participation quota.
-- club_id is empty for official campus events (COD-118); deleting a club deletes its events (and, through V6,
-- their participations). capacity is the maximum number of participants (AC-03); empty means no limit.
-- V10, not V9: V9__club_members.sql comes with COD-18, which is merged first.
ALTER TABLE events ADD COLUMN club_id BIGINT;
ALTER TABLE events ADD COLUMN capacity INTEGER;
ALTER TABLE events ADD CONSTRAINT events_club_fk FOREIGN KEY (club_id) REFERENCES clubs (id) ON DELETE CASCADE;
ALTER TABLE events ADD CONSTRAINT events_capacity_positive CHECK (capacity IS NULL OR capacity >= 1);
CREATE INDEX events_club_idx ON events (club_id);
