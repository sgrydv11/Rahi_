# Security boundaries and release checks

All clients, chat messages, ride notes, passenger fields, document uploads and
third-party responses are untrusted input. Authentication, ownership, booking
inventory and staff permissions must be decided by the API, never by hidden UI,
JavaScript obfuscation, a shared APK secret or a caller-supplied admin flag.

## Release checks

- Original V31 migration bytes are restored from the previously packaged server.
  Apply V34 onward for new restrictions; do not edit applied migration checksums
  or run Flyway repair to hide unexpected differences. Environments that applied
  the edited V31 require explicit operator comparison before rollout.
- Signup without email verification is closed even if the email provider is
  disabled. Email/password remains available to existing users. Phone/password
  requires independently verified phone ownership; email OTP does not verify it.
- New password signup requires at least 15 Unicode code points and checks the
  free Pwned Passwords range API, with response padding. Only the first five
  SHA-1 characters are sent; neither plaintext nor the full hash is transmitted.
  SHA-1 here is a lookup format, not the password-storage hash. Provider failure
  blocks new signup with a retryable error. Existing logins do not call this API.
  Tests disable external lookup; production defaults to enabled. Existing BCrypt
  storage retains its 72-byte limit and upgrades cost on successful login.
- Web administration requires password/Google sign-in followed by a separate,
  session-bound email code. Codes expire after five minutes, allow five attempts,
  and cannot be reused or used by another session. Step-up lasts 30 minutes and
  fails closed if email delivery is unavailable. This is not phishing-resistant
  MFA and does not establish MFA on cloud-provider consoles.
- Staff role changes are requests, not immediate grants. A different active owner
  must approve within 24 hours; stale, expired, self-approved and replayed requests
  fail. At least two trusted owners must be provisioned independently before this
  workflow can approve ordinary staff changes. No second owner is auto-created.
- Authentication IP budgets are atomic PostgreSQL rows keyed by HMAC, shared
  across processes. Socket IP is used; deployment proxy behavior must be verified
  so legitimate users do not all share a proxy budget. Do not trust arbitrary
  X-Forwarded-For input.
- Audit history rejects UPDATE, DELETE and TRUNCATE. The runtime-role provisioning
  script also revokes those grants on audit events. A DBA can still change schema
  or triggers; an independent external write-only log sink remains required.
- V38 replaces synthetic demo/QA phone-looking values with explicit demo IDs,
  clears their unverified phone-login fields and leaves real account phone
  numbers unchanged. Chat renders compact non-callable demo labels. Re-running
  an old seed cannot turn those reserved test identities into verified phones.
- JPEG/PNG driver documents are decoded within size/pixel/concurrency bounds and
  re-encoded without original metadata. PDF malware quarantine/scanning remains
  an outstanding deployment requirement. Do not describe this as complete AV.
- Docker base digests and official CI action commits are pinned. Dependabot
  proposes updates; it does not auto-merge them. Version-update cooldown is 14
  days; urgent security updates require prompt review, not a forced delay.
- CI inventories locked npm dependencies and the exact packaged Java libraries,
  queries npm/OSV advisories, archives SBOM evidence and scans full Git history
  with a checksum-verified Gitleaks binary. Two exact historical test UUID
  fingerprints are documented as non-secret idempotency fixtures. This does not
  rotate credentials previously exposed outside Git (for example in chat).
- Spring SSE view fragments and XSLT views are not used. Two conditional Spring
  advisories remain visible in the OSV report with primary-source applicability
  evidence. The advisory gate fails if those features appear in main source or
  configuration; a supported framework upgrade is required before enabling them.

- Run `node scripts/security-audit.mjs` after building the web client. Use
  `--inventory` to regenerate the npm-license metadata and asset hash inventory.
  Pattern checks are a limited baseline, not a complete secret/history scan.
- Keep keystores, credentials, service-account keys, source maps and R8 mapping
  files private. Never upload development builds as production releases.
- Run `scripts/verify-android-release.py --help` for the offline APK signer and
  manifest gate. Compare against an independently trusted signing certificate.
  A checksum alone does not prove who built an APK.
- Release R8/Hermes raises analysis cost; it does not encrypt business logic or
  protect embedded secrets. Review mapping files and exercise every native SDK
  in the resulting release APK before distribution.
- Verify Google sign-in, document upload, push and payments after shrinking.
  Retain private mappings for crash symbolication. Do not use broad keep-all
  rules merely to make a failing build pass.

## Runtime integrity / RASP

Chat message bodies now have backend AES-256-GCM storage encryption with required
private server keys, authenticated context and a legacy backfill. This is not
end-to-end encryption; a server/key operator can decrypt. See
`docs/chat-storage-encryption-2026-11-22.txt` before deploying. Never mix old
plaintext backend writers with the encrypted schema or discard retained keys.

No server-verified Play Integrity/App Attest or commercial RASP is currently
integrated. Local root/debugger/hook checks alone are bypassable and must not be
represented as proof. A genuine integration needs provider provisioning, trusted
signer/package configuration, server token verification, request binding,
replay protection and a staged response policy. Do not enforce Play-installed
verdicts on the current sideloaded APK/development workflow without an explicit
distribution decision and tested recovery path.

## AI / automated analysis

There is no LLM tool-execution feature in the current application. Do not insert
hidden prompt injections, poisoned assets, fake secrets, destructive traps or
instructions aimed at a reviewer. They do not stop reverse engineering.
If AI features are introduced, separate system instructions from user data,
validate tool arguments server-side, allowlist actions, avoid secrets in prompts,
and require appropriate approval for external effects. Continue to rate-limit
and authorize ordinary API callers independently of their user-agent.

## Infrastructure and IP

Development/test databases must remain separate from production. Review private
database networking and least-privilege runtime/migration credentials before
claiming infrastructure isolation. `scripts/audit-db-isolation.sql` is a read-only
starting point, not an automatic privilege change.

The asset inventory is evidence of current bytes, not ownership or trademark
clearance. Retain upstream font/icon notices. Approve policies, contributor
rights, third-party licenses and the brand name before public commercial release.
No proprietary license or legal owner is invented by this repository update.

Report vulnerabilities privately to the project owner through an established
private channel. Do not publish credentials or identity documents in issues.
