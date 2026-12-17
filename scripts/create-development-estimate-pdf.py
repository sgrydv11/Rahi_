from pathlib import Path
import re
from xml.sax.saxutils import escape
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak
from reportlab.lib import colors
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.enums import TA_LEFT
root=Path(__file__).resolve().parents[1]
font=root/'mobile/assets/fonts'
for name,file in [('Inter','Inter-Regular.ttf'),('InterBold','Inter-Bold.ttf')]:pdfmetrics.registerFont(TTFont(name,str(font/file)))
pdfmetrics.registerFontFamily('Inter',normal='Inter',bold='InterBold')
ink=colors.HexColor('#142D4E');blue=colors.HexColor('#245EEA');pale=colors.HexColor('#EDF3FF')
ss=getSampleStyleSheet()
ss.add(ParagraphStyle(name='BodyX',fontName='Inter',fontSize=9.2,leading=14,textColor=ink,spaceAfter=7))
ss.add(ParagraphStyle(name='H1X',fontName='InterBold',fontSize=25,leading=31,textColor=ink,spaceAfter=15))
ss.add(ParagraphStyle(name='H2X',fontName='InterBold',fontSize=12,leading=17,textColor=blue,spaceBefore=10,spaceAfter=7))
ss.add(ParagraphStyle(name='SmallX',parent=ss['BodyX'],fontSize=8,leading=12))
story=[]
def p(t,style='BodyX'):return Paragraph(t,ss[style])
def add(t,style='BodyX'):story.append(p(t,style))
def h(t):add(t,'H2X')
def table(rows,widths):
 t=Table([[p(str(c),'SmallX') for c in r] for r in rows],colWidths=widths,repeatRows=1,hAlign='LEFT')
 t.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,0),pale),('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),9),('RIGHTPADDING',(0,0),(-1,-1),9),('TOPPADDING',(0,0),(-1,-1),7),('BOTTOMPADDING',(0,0),(-1,-1),7),('LINEBELOW',(0,0),(-1,-1),.4,colors.HexColor('#D5DEEA'))]))
 story.append(t)
def page(k,title):
 if story:story.append(PageBreak())
 add(k.upper(),'SmallX');add(title,'H1X')
def bullet(t):add('• '+t)
page('Project estimate / 01','FlexiRides<br/>Development estimate')
add('From-scratch delivery of the mobile app, responsive website, backend, database and web-only admin portal.')
add('PDF prepared 10 December 2026 | Estimate basis: 1 December 2026','SmallX')
table([['Budget including contingency','Delivery window','Budgeted effort'],['<b>INR 19.92-30.24 lakh</b>','<b>18-28 weeks</b>','<b>1,992-3,024 hours</b>']],[184,155,160])
h('What the estimate covers')
add('A regional carpooling product for Indore, Ujjain, Dewas and Pithampur: ride offers and bookings, verified accounts, vehicle review, travel groups, messaging, notifications and operational administration.')
h('Commercial basis')
bullet('Illustrative blended delivery rate: INR 1,000 per person-hour across engineering, design, QA and delivery support.')
bullet('Base effort: 1,660-2,520 hours; 20% contingency included in the headline budget.')
bullet('Admin portal is included. Do not add its effort a second time.')
bullet('Taxes, third-party services, hardware, legal review and optional features are excluded.')
h('Planning assumptions')
add('One shared React Native Android/iOS codebase, one responsive React website/admin portal, a Java/Spring backend and PostgreSQL database. One language, INR and Indian route/time conventions. Small regional launch; capacity and performance targets agreed in discovery.')
h('Estimate status')
add('Planning estimate, not a fixed-price quotation or a current production-readiness assessment. This estimates a fresh rebuild, not work remaining in the existing repository. Reconfirm scope, delivery rates and provider costs before contract approval. No vendor prices were refreshed for this PDF.')
page('Product scope / 02','Application features')
for title,body in [
('Accounts and preferences','Email/password, verified email OTP, Google sign-in, validation, resend timer, secure sessions and password visibility. Driver, Passenger and Both user types; profiles, mobile number capture and saved regular routes.'),
('Ride discovery and offers','City catalogs, current-city lookup, named routes, dates/times, women-only rides, 1-4-seat search, sorting and filters. Drivers offer rides with vehicle information, stops, schedules and nearby drop-off preferences.'),
('Booking and journey lifecycle','Driver/vehicle details; boarding and dropping selection only during booking; passenger name, age and gender; approval flow, cancellations, concurrency-safe seat allocation, ratings and genuine reviews.'),
('Vehicles and verification','Private licence, RC and insurance submissions; manual authorized staff review, expiry/rejection handling and vehicle blocking. Automated government identity/document verification is excluded.'),
('Groups and messaging','Route groups, join/leave, members, pin/mute, replies and gestures, quoted messages, unread counts and date separation. Seven-day visible history; separate retention rules agreed during discovery.'),
('Notifications and native experience','Push and email alerts, deep links, foreground/background behavior, notification/contact/location permission onboarding, keyboard handling and accessible mobile layouts.'),
('Security and distribution','Server-managed message encryption at rest, protected uploads, server authorization, rate limits and session revocation. Signed Android APK, web deployment and iOS build/signing preparation. Wallet remains Coming soon; no live funds or payouts.')]:h(title);add(body)
add('<b>Privacy boundary:</b> server-side storage encryption is not end-to-end encryption. An authorized server can decrypt messages. End-to-end device key management is a separately estimated option.','SmallX')
page('Administration / 03','Web-only admin portal')
add('Staff memberships are separate from consumer travel types. APIs enforce permissions independently of visible navigation; sensitive changes require verification and an audit reason.')
table([['Role','Scope'],['Owner','Staff memberships, protected owner access, role approvals and platform oversight.'],['Operations','Users, rides, bookings, vehicle blocks and document verification queues.'],['Support','Limited customer, ride and booking investigation.'],['Moderator','Abuse reports, membership and message metadata/action review.'],['Finance Viewer','Booking amounts and demo/record summaries; no payout authority.'],['Analyst','Aggregate registration, route, seat and booking metrics.'],['Security Auditor','Audit trail, service health and operational evidence.']],[113,386])
h('Operational features')
for t in ['User search, account history, suspension/reactivation and session oversight.','Ride/booking registry, manifests, statuses, filters, pagination and bounded exports.','Vehicle/document review decisions with reasons, expiry and audit history.','Group/member oversight and report-based abuse handling; admin views keep message bodies private.','Dashboards for registrations, offers, seats, routes and cancellations; booking value distinguished from collected revenue.','Notification failures/retries, service status and credential-presence flags; no secret values exposed.','Two-owner staff-change approval where required; append-only audit controls and retention policy.']:bullet(t)
add('<b>Included admin effort:</b> 220-330 hours: access/roles 40-60; analytics 40-60; operations 55-80; vehicle review 30-45; community/service/audit/finance 35-55; admin QA 20-30. Wider integration QA is included separately.','SmallX')
page('Effort and cost / 04','Development budget')
source=(root/'docs/FlexiRides_From_Scratch_Development_Estimate_2026-12-01.txt').read_text(encoding='utf-8')
items=re.findall(r'\d{2}\. (.+)\n\s+(\d+)[–-](\d+) person-hours',source)
assert len(items)==16
rows=[['Workstream','Hours']]+[[escape(n).replace(' and ',' &amp; '),f'{a}-{b}'] for n,a,b in items]
rows += [['<b>Base total</b>','<b>1,660-2,520</b>'],['<b>Including 20% contingency</b>','<b>1,992-3,024</b>']]
table(rows,[401,98])
h('Cost at the assumed blended rate')
add('<b>INR 16.60-25.20 lakh base + INR 3.32-5.04 lakh contingency = INR 19.92-30.24 lakh.</b> Contingency covers integration rework and device/provider issues, not new features.')
add('Rate sensitivity with the same budgeted hours: INR 750/hour gives INR 14.94-22.68 lakh; INR 1,500/hour gives INR 29.88-45.36 lakh. All amounts exclude GST/taxes and third-party charges.','SmallX')
page('Delivery plan / 05','Timeline and release gates')
add('<b>Suggested team:</b> backend engineer, mobile/web engineer, frontend/admin engineer with UX contribution, plus part-time QA and DevOps/security support. Effective combined capacity: 120-150 delivery hours/week.')
table([['Window','Milestone'],['Weeks 1-2','Discovery, acceptance criteria, architecture and account access.'],['Weeks 2-5','Design system, auth, profiles and base admin permissions.'],['Weeks 4-10','Vehicle verification, ride offers/search and city catalogs.'],['Weeks 7-14','Booking lifecycle, concurrency, ratings and admin operations.'],['Weeks 10-18','Group messaging, push, analytics and privacy hardening.'],['Weeks 16-24','Integration/device/load tests, defect fixes and staged UAT.'],['Weeks 24-28','Contingency, launch checks, restore drill and handover.']],[105,394])
add('Phases overlap; durations are not additive. Practical window: 18-28 calendar weeks. A solo generalist at 30 delivery hours/week would require about 66-101 weeks. Credential, compliance and store-review delays may extend elapsed time.','SmallX')
h('Acceptance gates')
for t in ['Core flows pass on desktop, tablet and representative Android/iOS devices, including popups, keyboard and permissions.','Concurrent bookings cannot oversell; retries and cancellations remain consistent.','OTP limits/expiry, session revocation and role authorization pass positive and negative tests.','Chat/replies, unread counts and real-device foreground/background push pass.','Private storage, encryption, migration rollback and backup restore are verified.','Agreed performance targets met; no unresolved critical/high release blockers without explicit owner acceptance; UAT signed off.']:bullet(t)
h('Handover')
add('Source code, migrations and seed scripts; CI/test evidence; signed APK and iOS instructions; API/architecture documentation; deployment and recovery runbook; admin training and private credential handover. Secrets and signing keys stay out of Git.')
page('Options and terms / 06','Exclusions and allowances')
table([['Optional addition','Extra hours'],['SMS OTP and abuse controls','40-70'],['One live gateway, add-money ledger, webhooks and refunds','100-160'],['Second payment gateway','60-100'],['Real payouts/withdrawals and reconciliation','100-180'],['End-to-end encrypted chat and device key recovery','200-350'],['Live GPS tracking and maps','100-180'],['Commercial anti-tamper/RASP integration','60-120'],['Public store submission support','30-50']],[401,98])
add('Apply an additional 20% contingency to option effort. Provider charges and licences excluded. Payments/payouts depend on merchant eligibility, KYC and legal review. Car rentals require separate scope.','SmallX')
h('Operating allowances - not vendor quotations')
add('API/database/private storage/backups: INR 5,000-20,000/month. Monitoring/email/build reserve: INR 2,000-10,000/month; avoid double-counting bundled services. Domain: INR 1,000-2,500/year. Maintenance: 30-50 hours/month, or INR 30,000-50,000 at the assumed rate. New features and service charges are separate.')
add('Publishing accounts, paid EAS usage, SMS, maps, payment fees, RASP licences and an external security audit are charged at confirmed vendor rates. No purchases or recurring subscriptions are authorized by this document.','SmallX')
h('Owner inputs and dependencies')
add('Approved branding, real content and policies; verified email sender/domain; Google OAuth, FCM, signing and hosting access; store accounts; two authorized owners for dual approval. Owner handles merchant KYC and obtains local legal/privacy/insurance advice. No nationwide-scale or uptime SLA is assumed.')
h('Scope and commercial controls')
add('Re-estimate after discovery and design acceptance. Suggested milestone split for negotiation: discovery/design 15%, foundation 20%, rides/booking 25%, chat/admin 20%, accepted release/handover 20%. New features require an agreed cost/timeline impact. A 30-day defect correction period may be negotiated; it is not an existing commitment.')
add('<b>Recommended planning reserve:</b> up to INR 30.24 lakh and 28 weeks for the stated base scope, with optional integrations and recurring costs separate. This is not a fixed-price offer.','SmallX')
path=root/'docs/shareable/FlexiRides_Development_Estimate.pdf'
def footer(c,d):
 c.setStrokeColor(colors.HexColor('#D5DEEA'));c.line(48,44,547,44)
 c.setFont('Inter',8);c.setFillColor(ink);c.drawString(48,30,'FlexiRides | Planning estimate | 10 December 2026');c.drawRightString(547,30,str(d.page))
SimpleDocTemplate(str(path),pagesize=(595.28,841.89),rightMargin=48,leftMargin=48,topMargin=43,bottomMargin=58,title='FlexiRides Development Estimate',author='FlexiRides').build(story,onFirstPage=footer,onLaterPages=footer)
print(path)
