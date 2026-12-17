CREATE TABLE staff_change_requests (
 id uuid PRIMARY KEY,
 requested_by uuid NOT NULL REFERENCES users(id),
 target_id uuid NOT NULL REFERENCES users(id),
 desired_role varchar(20) NOT NULL,
 expected_role varchar(20) NOT NULL,
 reason varchar(500) NOT NULL,
 state varchar(20) NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','APPROVED','REJECTED')),
 decided_by uuid REFERENCES users(id),
 created_at timestamptz NOT NULL DEFAULT now(),
 expires_at timestamptz NOT NULL DEFAULT now()+interval '24 hours',
 CHECK(decided_by IS NULL OR decided_by<>requested_by)
);
CREATE INDEX staff_pending_changes ON staff_change_requests(state,created_at DESC);
ALTER TABLE admin_audit_events DROP CONSTRAINT admin_audit_events_action_check;
ALTER TABLE admin_audit_events ADD CONSTRAINT admin_audit_events_action_check CHECK(action IN
 ('USER_STATUS_CHANGED','STAFF_ROLE_CHANGED','VEHICLE_STATUS_CHANGED','CHAT_VISIBILITY_CHANGED',
  'DOCUMENT_VIEW','DRIVER_DOCUMENT_REVIEW','STAFF_ROLE_REQUESTED','STAFF_ROLE_REJECTED'));
