# Project documentation

## Start here

- [Project overview](../README.md)
- [Setup and prerequisites](SETUP.md)
- [Local development](LOCAL_SETUP.md)
- [Phase history](PHASE_SETUP.md)
- [Production readiness tracker](PRODUCTION_READINESS_TRACKER.md)
- [Security policy](../SECURITY.md)
- [Email OTP setup](EMAIL_OTP_SETUP.md)

## Shareable documents

- [Development estimate PDF](shareable/FlexiRides_Development_Estimate.pdf)
- [Detailed development estimate](FlexiRides_From_Scratch_Development_Estimate_2026-12-01.txt)
- [Deployment security checklist](FlexiRides_Deployment_Readiness_Security_Checklist_2026-12-10.txt)
- [Project explanation](FlexiRides_Complete_Project_Explanation.txt)
- [Resume summary](FlexiRides_Resume_Summary.txt)

## Working folders

- `api/`: API documentation and collections.
- `security/`: security reports and remediation records.
- `maintenance/`: repository cleanup manifests.
- `shareable/`: finished documents intended for sharing.
- Other files here retain historical implementation and verification notes.

Application source stays in `backend/`, `frontend/` and `mobile/`.
Executable maintenance tools stay in `scripts/`.
Generated non-document output stays in `output/`; the latest APK is
`output/apk/FlexiRides-popup-fix.apk`. Private configuration, backups and
historical release evidence stay in ignored `.local/` and must not be published.
The root README and SECURITY policy remain in their conventional locations.

The service/provider inventory in `TP_cred.txt` must never contain private keys,
passwords or live tokens. Keep actual credentials in private environment storage.
