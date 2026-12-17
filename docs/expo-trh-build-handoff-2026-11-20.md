# TRH Expo build handoff — 20 November 2026

- User created the TRH Expo account and confirmed team-only Developer CLI access.
- CLI login completed as ydvssgr11; project access verified with EAS project:info.
- New team/project: @ydvssgr11s-team/sagar-yadav.
- New project ID: 727ba3d2-a940-4697-922d-5a8847db2aee.
- mobile/app.json now points to this project locally; this migration is not committed or deployed yet.
- Requested APK remains version 0.2.9 / Android code 11, package com.hoopr.app.
- EAS credentials inspection confirms no credentials set up on the new project.
- No local keystore backup was found. The existing signing certificate must be reused to install over the current APK and retain Google sign-in certificate compatibility.
- Required next input: download the existing keystore and its credentials from the old ydvsgr11s-team project into an ignored local directory, without sharing secret contents in chat or Git. Then import it into the new project.
- Firebase/google-services build secret and FCM sending credential must also be connected to the new project before claiming Google sign-in and push readiness. Existing FCM authorization named the original Expo project; confirm the new destination before uploading a private key.
- No new signing key generated. No new APK build submitted. Existing live backend/frontend remain on the verified 0.2.9 release.
