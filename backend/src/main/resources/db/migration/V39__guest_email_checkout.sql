-- Guest checkout verifies email before creating a passenger identity/session.
ALTER TABLE email_otp_challenges DROP CONSTRAINT email_otp_challenges_purpose_check;
ALTER TABLE email_otp_challenges ADD CONSTRAINT email_otp_challenges_purpose_check
 CHECK (purpose IN ('LOGIN','REGISTER','DECOY','GUEST'));
