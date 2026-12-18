# CareNest API permissions

All paths are relative to `/api/v1`. Requests to protected or unopened routes require a valid bearer token. Missing or invalid authentication returns 401. A valid token outside the allowed role or data scope returns 403. For a valid self-scoped profile request, an account that disappears before the profile read returns 404.

## Authentication

| Method and path | Access |
| --- | --- |
| `POST /auth/login` | Public. Submit `identifier`, `password` and `accountType`. |
| `POST /auth/register` | Public scaffold. `ADMIN`, `STAFF` and `MANAGER` requests return 403. `FAMILY_MEMBER` and `CAREGIVER` requests return 501 after validation. |

| Account type | Login identifiers | Account status |
| --- | --- | --- |
| `ADMIN` | Phone | ACTIVE or INACTIVE |
| `STAFF` | Phone | ACTIVE or LOCKED |
| `MANAGER` | Phone | ACTIVE or LOCKED |
| `FAMILY_MEMBER` | Phone | ACTIVE or LOCKED |
| `CAREGIVER` | Phone | ACTIVE or LOCKED. Recruitment status is separate. |

Only ACTIVE accounts authenticate. An identifier matching two different accounts within the selected table is rejected. The signed JWT contains the account UUID and account type. The server reloads the account from its corresponding table for each authenticated request.

## Caregiver work settings (UC-33)

Active caregivers with `APPROVED` recruitment status can manage their own work settings under `/caregiver-work-settings/me`. Missing authentication returns 401, and an ineligible account returns 403.

The caregiver jobs screen uses `GET /caregiver-work-settings/me/jobs` for pending offers and scheduled jobs. A caregiver can read and respond to their own offer under `/caregiver-work-settings/me/jobs/offers/{id}`, and record check-in, progress and check-out for an assigned job under `/caregiver-work-settings/me/jobs/{id}/care`.

`PUT /caregiver-work-settings/me/jobs/{id}/care/check-in` requires a fresh device position for the first successful check-in. Send `location` with numeric `latitude` and `longitude`, and ISO 8601 `capturedAt` with a UTC offset. The optional `accuracyMeters` field does not affect eligibility. The server accepts a position age of up to 30 seconds and a device clock up to 5 seconds ahead. The measured distance to the confirmed booking point must be at most 100 m. Invalid or missing location data, a missing booking point, or an out-of-range distance returns HTTP 409. A retry after successful check-in returns the recorded state.

Family booking creation and confirmation now save the verified booking point before opening a payment attempt. The matching workflow uses this point as its destination. For older bookings without a point, an operator can provision it in `system_configs`. Use `CARE_CHECK_IN_POINT` as `config_group`, the booking ID as `config_key`, and set `is_active` to true. The payload must contain the exact current `serviceAddress` and numeric `latitude` and `longitude`. After an address change, verify the new point and update the payload before check-in. Example for a booking whose coordinates have already been verified by an operator:

```sql
INSERT INTO system_configs (config_group, config_key, payload_json, is_active)
SELECT 'CARE_CHECK_IN_POINT', id,
       JSON_OBJECT('serviceAddress', service_address,
                   'latitude', @verified_latitude, 'longitude', @verified_longitude),
       TRUE
FROM service_requests
WHERE id = @booking_id AND NULLIF(TRIM(service_address), '') IS NOT NULL;
```

Check-in and check-out have no time window. Both require a nonblank `reason` when the server time is after the scheduled start. Check-out still requires saved care progress and a care report. The check-out endpoint also accepts the previous `earlyReason` field as an alias.

GET /job-history serves authenticated family members and caregivers. Review data is included only for family members. GET /caregiver-reviews/{id} serves family members and returns stars and aggregate ratings for approved caregivers. Booking review operations under `/service-requests/{id}/booking/review` require a family member with access to that booking. `GET /manager/caregiver-reviews` returns stars, comments, and recorded check-in and check-out details (timestamps, timing categories, and the check-in delay reason) for bookings assigned to the authenticated manager and elders they currently manage.

The manager review response includes the assigned caregiver's phone number and `handledAt`. Use `needsReview=true` on `GET /manager/caregiver-reviews` to paginate unhandled reviews rated 1 or 2 stars. `PUT /manager/caregiver-reviews/{id}/handled` lets the managing Manager mark an eligible review as handled. Repeating the request preserves the original handling time and returns HTTP 204.

The family booking detail includes `checkedInAt`, `checkedOutAt`, and `reviewable`. A family can read a paid booking while care is in progress. After check-out, the detail includes the submitted `careReport` and the family can submit one review.

| Method and suffix | Contract |
| --- | --- |
| `GET /availability?from=YYYY-MM-DD&to=YYYY-MM-DD` | Returns matching slots sorted by start time. The date range is inclusive at `from`, exclusive at `to`, and at most 62 days. |
| `POST /availability`, `PUT /availability/{id}` | Accept `startsAt` and `endsAt` as ISO local date-times in Vietnam time, at minute precision. The end can be midnight at the end of the selected day. Return the saved slot with its ID. Invalid slots return 400 and overlaps return 409. Adjacent slots are valid. |
| `DELETE /availability/{id}` | Deletes the slot. Update and delete return 404 for IDs outside the caregiver's schedule. |
| `GET /preferred-jobs`, `PUT /preferred-jobs` | Read `desiredJobs` and the active `services` (code, name, group), or replace the active selections with catalog codes. An empty array clears active selections. Selections for inactive services are retained. Approved caregivers can select any active service. |

The Manager catalog under `/api/v1/manager/service-coordination/catalog` supports:

- `GET` lists services filtered by name (`search`), `serviceGroup`, and `active`. Pagination fields describe the filtered results. `activeCount` and `inactiveCount` describe the full catalog.
- `GET /{id}` reads one service.
- `POST` creates a service with `code`, `serviceGroup`, `active`, and `service` (name, description, durationMinutes, priceVnd).
- `PUT /{id}` updates the fields in `service`. The code and group remain fixed.
- `PUT /{id}/status` changes service availability with `{"active":true}` or `{"active":false}`.

For automatic assignment, Managers can read progress with `GET /api/v1/manager/service-coordination/jobs/{id}/matching` and request processing of a due booking with `POST` on the same path. Both require the booking and elder to belong to the Manager. Progress includes the separate matching state, reason and offer history with score components. The backend schedules retries and preserves offer history across cycles.

Caregivers can list their pending offers with `GET /api/v1/caregiver-work-settings/me/assignment-offers` and respond to their own offer with `PUT /api/v1/caregiver-work-settings/me/assignment-offers/{id}/response` and `{"accept":true}` or `{"accept":false}`. The response contains the final state of that offer, including when it expired or could no longer be accepted. Replaying a response returns the existing outcome.

UC30 draft review uses the existing family-scoped list at `GET /api/v1/service-requests`. Each list item includes `elderId` so the family dashboard can count pending requests for the selected elder. Only a Family Member linked on both the request and the elder can read `GET /api/v1/service-requests/{id}` or submit `PUT /api/v1/service-requests/{id}/decision` with `{ "version": 0, "decision": "APPROVE" }` or `{ "version": 0, "decision": "REJECT", "reason": "Reason" }`. Stale decisions receive 409. Deleted or out-of-scope drafts receive 404. Rejection requires a reason up to 500 characters. Approval may include a replacement local `startsAt`. The final start must be at least two hours after the server's decision time in Asia/Ho_Chi_Minh, or approval returns 400 and the draft stays pending. Approval leaves payment and assignment for downstream flows.

An authenticated Elder can read their unseen rejection notices using `GET /api/v1/service-requests/watch/rejections` and acknowledge one using `PUT /api/v1/service-requests/watch/rejections/{id}/ack`. Apply V14 before running UC30.

UC31 is scoped to the current Family Member through both the request and the Elder. `GET /api/v1/service-requests/booking-catalog` lists active services. `GET /api/v1/service-requests/{id}/booking` reads the approved request or confirmed booking. `PUT` on the same path confirms the service, catalog price, duration, start and address, then opens a demo payment attempt. It takes `catalogServiceId`, `version`, `priceVnd`, `durationMinutes`, `startsAt` and `address`. The service and start must match the approved request. `POST /api/v1/service-requests/booking?elderId={id}` takes the same fields and creates a separate family booking and demo payment attempt for a linked Elder.

Both booking writes accept `servicePoint` with numeric `latitude` and `longitude`. If omitted, the backend uses the elder's confirmed `homePoint` only when the service address matches the home address. If neither is available, confirmation returns HTTP 400 before creating a payment attempt. Family registration accepts `elderHomePoint`, and the family elder profile accepts and returns `homePoint`. Both points are tied to the exact address they were confirmed for.

`POST /api/v1/service-requests/{id}/booking/payment-attempts` starts or resumes an attempt. `PUT /api/v1/service-requests/{id}/booking/payment-attempts/{attemptId}/demo-result` accepts `{"outcome":"SUCCESS"}` or `{"outcome":"FAILURE"}`. Writes require the dev/test profile, with production profiles excluded. Replays return the current booking state. Start and result processing acquire the booking lock. Failed/expired attempts cannot be changed to successful. Apply V15 after V14. After applying V18, booking details include matching status and the latest warning timestamp. Families can read the latest 50 bookings with matching notices using `GET /api/v1/service-requests/matching-notices`. The endpoint scopes results to the requesting family member and elders linked to that member.

UC06 profile requests accept optional `specialtyGroups` with up to four codes (`PERSONAL_CARE`, `DAILY_LIVING`, `EMOTIONAL_SUPPORT`, `OUTSIDE_SUPPORT`). Omission preserves saved groups and `[]` clears them. UC06 and UC07 profile responses include `specialtyGroups` as an array.

UC-32 can query availability by caregiver and booking interval. It should require coverage of the entire booking, including across adjacent slots, check active assignments separately, and rank eligible caregivers by their preferences. UC-33 stores availability declarations independently of booked work.

## Service catalog and coordination (UC-32)

All routes under `/manager/service-coordination` require the Manager role. Job access requires both the request and its elder to be in scope. An out-of-scope job ID returns 404.

| Method and suffix | Contract |
| --- | --- |
| `GET /catalog` | Paginated catalog, with optional `search` on code or name. |
| `POST /catalog` | Create using `{code, service}`. The immutable code is unique. |
| `PUT /catalog/{id}` | Update `{name, description, durationMinutes, priceVnd, requiredSkill, preferredJob, active}`. Setting `active` false retires the entry while keeping existing jobs. |
| `GET /jobs` | Paginated Manager work queue. Includes `blockingReason` for jobs that cannot be assigned. |
| `GET /jobs/{id}/candidates` | Eligible caregivers, with preference matches first. A blocked job returns 409. |
| `PUT /jobs/{id}/assignment` | Assign using `{caregiverId}`. Eligibility is rechecked under row locks. Replay of the same active assignment returns its existing result. Competing or invalid assignments return 409. |

UC-31 must persist the service link, scheduled end, booked price and trusted `paid_at` after verified payment. No UC-32 route can set the payment marker. The fixture sets it only for isolated tests. A legacy assigned job with no end time blocks later overlapping candidates until its schedule is reconciled. The current hold state is `ASSIGNED`. UC-34 must preserve the hold on acceptance and release it on decline when its state transitions are implemented.

## Implemented endpoints

| Route | Required role and data scope |
| --- | --- |
| `GET /admins/{id}` | `ADMIN` reads their own account UUID. |
| `GET /staffs` | `MANAGER` or `ADMIN` lists monitoring staff profiles (filterable by `workShift`, `onlineOnly`). |
| `GET /staffs/{id}` | `STAFF` reads own UUID; `MANAGER` or `ADMIN` reads any staff profile. |
| `POST /staffs`, `PUT /staffs/{id}` | `MANAGER` or `ADMIN` creates/updates monitoring staff (BCrypt password, unique phone). |
| `PATCH /staffs/{id}/duty-status`, `PATCH /staffs/{id}/account-status` | `MANAGER` or `ADMIN` updates online duty status (409 if account locked) or toggles ACTIVE/LOCKED. |
| `GET /staffs/me/elders` | `STAFF` lists elders assigned via active/scheduled monitoring shifts. |
| `GET /shifts`, `POST /shifts`, `PUT /shifts/{id}`, `DELETE /shifts/{id}` | `MANAGER` or `ADMIN` manages monitoring shift plans with staff & elder overlap conflict validation (409, including overnight shifts). |
| `GET /shift-handovers/briefing`, `GET /shift-handovers` | `STAFF` reads aggregated shift briefing KPIs, open alerts, recent 115 dispatches, elder device/vital health, and handover logs. |
| `POST /shift-handovers`, `PATCH /shift-handovers/{id}/acknowledge` | `STAFF` submits shift handover notes/checklist (`201 Created`) and incoming `STAFF` acknowledges receipt (409 on self-ack or duplicate ack). |
| `GET /verification-templates` | `STAFF`, `MANAGER`, or `ADMIN` lists verification question templates (filterable by `triggerSource`, `activeOnly`). |
| `POST /verification-templates`, `PUT /verification-templates/{id}`, `PATCH /verification-templates/{id}/reorder`, `PATCH /verification-templates/{id}/toggle`, `DELETE /verification-templates/{id}` | `MANAGER` or `ADMIN` creates, edits, reorders (UP/DOWN), toggles active status, and deletes verification question templates. |
| `GET /managers/{id}` | `MANAGER` reads their own account UUID. |
| `GET /family-members/{id}` | `FAMILY_MEMBER` reads their own account UUID. |
| `GET /caregivers/{id}` | `CAREGIVER` reads their own account UUID. |
| `GET /elders`, `GET /elders/{id}` | `FAMILY_MEMBER` sees their elders, `ELDER` sees self, `STAFF` sees assigned elders, and `MANAGER` sees all elders (including account status, emergency contacts list, and linked camera/watch metadata). |
| `POST /elders` | `FAMILY_MEMBER` creates an elder under their ownership; `MANAGER` creates a solo or family-linked elder profile/account with emergency contacts (UC-05). |
| `PUT /elders/{id}` | `FAMILY_MEMBER` (owner), `ELDER` (self), or `MANAGER` updates elder profile details, account phone/password/status, assigned staff, and multi-entry `emergencyContacts` (syncing `localEmergencyPhone`, UC-05). |
| `PATCH /elders/{id}/management` | `MANAGER` updates `localEmergencyPhone`, `emergencyContacts`, `assignedStaffId`, `profileStatus`, and `accountStatus` (UC-05). |
| `GET /cameras?elderId=…` | Same elder relationship scope. Returns non-sensitive camera metadata (excludes `streamRtspOrWebrtcUrl`). |
| `GET /cameras/{id}` | Same elder relationship scope as `GET /cameras`. Excludes `streamRtspOrWebrtcUrl`. |
| `GET /smartwatches?elderId=…` | Same elder relationship scope. Includes linkage, battery/connection status, and threshold settings. |
| `GET /smartwatches/{id}` | Same elder relationship scope as `GET /smartwatches`. |
| `GET /vital-records?elderId=…` | Same relationship scope as elders. The smartwatch must belong to the same elder as the record. |
| `GET /emergency-alerts` | `FAMILY_MEMBER` requires `elderId` (own elder); `STAFF` and `MANAGER` can filter by `elderId`, `status`, `triggerSource` or list operations queue. Snapshots and clips are excluded. |
| `GET /emergency-alerts/{id}` | Alert detail with elder profile, camera metadata (no RTSP secret), latest vitals, active verification, dispatch logs, and `ProblemSolving` timeline. |
| `GET /emergency-alerts/stream` | `STAFF` or `MANAGER` subscribes to live Server-Sent Events (`alert.created`, `alert.deduplicated`, `alert.acknowledged`, `alert.verification_sent`, `alert.verified`, `alert.dispatched`, `alert.resolved`). |
| `GET /emergency-alerts/watch/pending-verification?elderId=…` | `FAMILY_MEMBER` (own elder), `STAFF`, or `MANAGER` reads the latest `PENDING` watch verification prompt for an elder. |
| `POST /emergency-alerts/sos` | `FAMILY_MEMBER` (own elder), `STAFF`, or `MANAGER` triggers SOS/No-Response/simulated alert with 120s deduplication and staff auto-assignment (`201 Created` for new alert, `200 OK` when deduplicated). |
| `PATCH /emergency-alerts/{id}/acknowledge` | `STAFF` acquires handling lock (`NEW -> PROCESSING` + `ProblemSolving` row). Returns 409 if another staff already acknowledged. |
| `POST /emergency-alerts/{id}/verify-voice` | `STAFF` (lock owner) sends 1x simulated verification questions to the elder's watch (409 if already sent). |
| `POST /emergency-alerts/{id}/verify-reply` | `FAMILY_MEMBER` (own elder), `STAFF`, or `MANAGER` submits watch verification reply (`SAFE`, `NEED_HELP`, `NO_REPLY`). |
| `POST /emergency-alerts/{id}/dispatch` | `STAFF` (lock owner) logs structured 115 emergency dispatch and guardian notification (`201 Created`). |
| `PATCH /emergency-alerts/{id}/resolve` | `STAFF` (lock owner) or `MANAGER` resolves alert (`RESOLVED`) with action taken, mandatory false alarm reason/note for `FALSE_ALARM`, optional remeasure flag, and note. |
| `GET /service-requests` | `FAMILY_MEMBER` sees requests under their elder ownership, `MANAGER` sees their assigned requests for managed elders, and `CAREGIVER` sees their assigned or completed requests. |
| `GET /staffs` | `ADMIN` or `MANAGER` lists staff accounts. |
| `GET /caregivers` | `ADMIN` or `MANAGER` lists caregiver profiles. Optional `status` filters by `RecruitmentStatus`. The response includes `preferredWorkArea` for submitted profiles. |
| `PUT /caregiver-profiles/me` | `CAREGIVER` saves their editable profile. Optional `preferredWorkArea` accepts up to 255 characters. Omit the field to keep its current value or send an empty string to clear it. |
| `PUT /caregiver-profiles/me/work-area` | An approved `CAREGIVER` updates their own work area in `ward, province` format (up to 255 characters). Send the detailed address (workAddressDetail) and the confirmed map coordinates (workPoint) together to update the work location. Matching uses the updated address and coordinates for subsequent searches. |
| `POST /caregiver-profiles/me/submit` | `CAREGIVER` submits or resubmits their profile. The request can include the profile fields accepted by `PUT /caregiver-profiles/me` and saves them in the submission transaction. Requests without a body use the already saved profile. Both flows require `preferredWorkArea` in the format `ward, province`. A profile awaiting review is read-only. |
| `GET /caregiver-profiles/{id}` and `GET /caregiver-profiles/pending` | Manager review responses include the submitted `preferredWorkArea`, or null when no area was provided. |

Profile saves and submissions may send `workAddressDetail` and `workPoint` together with the selected ward and province. The point contains numeric `latitude` and `longitude`. Responses include the saved detail and point when they match the current work address. Auto-matching uses this point when available. Existing profiles continue to use the address-based lookup. Changing the preferred area through the approved-caregiver endpoint drops the previous address from subsequent matching.
| `PATCH /caregivers/{id}/recruitment` | `MANAGER` only. Sets caregiver `recruitmentStatus` (`APPROVED` / `REJECTED`) and `approvedByManager`. |
| `GET /feedbacks` | `ADMIN` sees `AI` and `SYSTEM` feedback; `MANAGER` sees `CAREGIVER` feedback. |
| `PATCH /feedbacks/{id}/acknowledge` | `ADMIN` (for `AI`/`SYSTEM`) or `MANAGER` (for `CAREGIVER`) marks feedback `REVIEWED` (or `RESOLVED`). |
| `GET /server-maintenances` | `ADMIN` only. Lists server maintenance logs ordered by `performedAt` descending. |
| `POST /server-maintenances` | `ADMIN` only. Records a server/AI maintenance operation. |
| `GET /admins/accounts` | `ADMIN` only. Lists accounts across roles (or filtered by `role` / `accountType` and `search`), including Staff operational attributes (UC-43). |
| `POST /admins/accounts` | `ADMIN` only. Creates a new account (`STAFF`, `MANAGER`, etc.) with BCrypt password (UC-43). |
| `PUT /admins/accounts/{role}/{id}` | `ADMIN` only. Updates account info, optional password reset, account status, and `STAFF ↔ MANAGER` role reassignment (`newRole`, UC-43). |
| `PATCH /admins/accounts/{accountType}/{id}/status` | `ADMIN` only. Locks or unlocks non-`ADMIN` accounts (`ACTIVE` / `LOCKED`). |
| `GET /admins/roles-permissions` | `ADMIN` only. Reads the role & fixed page-permission catalog persisted in `permissions` & `role_permissions` (UC-43). |
| `PUT /admins/roles-permissions/{role}` | `ADMIN` only. Toggles fixed page permissions for `STAFF` or `MANAGER` only (rejects adding unknown permissions or editing `USER`/`ADMIN`, UC-43). |
| `GET /auth/permissions` | `ADMIN`, `MANAGER`, or `STAFF`. Returns active page permissions and fixed page catalog for the authenticated role. |

## AI Voice Companion (UC-21 & UC-22)

| Route | Required role and data scope |
| --- | --- |
| `GET /companion/elders/{elderId}/options` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` with access to `elderId` via `elders` relationship. |
| `GET /companion/elders/{elderId}/settings` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` with access to `elderId`. Auto-initializes default settings if missing. |
| `PUT /companion/elders/{elderId}/settings` | `FAMILY_MEMBER` or `MANAGER` with access to `elderId`. Updates settings and syncs `smartwatches.companion_role_title`. |
| `POST /companion/elders/{elderId}/settings/preview` | `FAMILY_MEMBER` or `MANAGER` with access to `elderId`. Synthesizes TTS greeting preview. |
| `GET /companion/elders/{elderId}/sessions` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` with access to `elderId`. |
| `GET /watch/companion/bootstrap?elderId=…` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` with access to `elderId`. |
| `POST /watch/companion/sessions` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` with access to `elderId` (and matching `smartwatchId` ownership if provided). |
| `POST /watch/companion/sessions/{sessionId}/turns/voice` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` with access to the session's `elderId`. Detects critical distress / `forceSos` and creates `WATCH_SOS` `emergency_alerts`. |
| `POST /watch/companion/sessions/{sessionId}/end` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` with access to the session's `elderId`. |
| `GET/POST/PUT /admin/ai/**` | `ADMIN` only. Manages AI prompt templates and lists TTS voice profiles. |

## Implemented device & vital writes (UC-08, UC-12, UC-13)

| Route | Required role and data scope |
| --- | --- |
| `POST /cameras` | `MANAGER` for managed elders (`elders.managed_by_manager_id`). Rejects duplicate `serialNumber` (`409`). |
| `PATCH /cameras/{id}/status` | `MANAGER` for managed elders. Updates `status`, `sendToMobileEnabled`, `sendToWebEnabled`. |
| `DELETE /cameras/{id}` | `MANAGER` for managed elders. Unlinks the camera record. |
| `POST /smartwatches` | `MANAGER` for managed elders. Enforces 1 smartwatch per elder and unique `serialNumber` (`409`), plus `minHeartRateSetup < maxHeartRateSetup` (`400`). |
| `PATCH /smartwatches/{id}/status` | `MANAGER` for managed elders. Updates `isConnected` and optional `batteryPercent`. |
| `PATCH /smartwatches/{id}/thresholds` | `MANAGER` for managed elders. Configures `minHeartRateSetup`, `maxHeartRateSetup`, `minSpo2Setup` (`min < max`). |
| `DELETE /smartwatches/{id}` | `MANAGER` for managed elders. Unlinks the smartwatch record. |
| `POST /vital-records/sync` | `FAMILY_MEMBER`, `STAFF` or `MANAGER` within elder scope. Rejects disconnected smartwatches (`400`), saves `vital_records`, updates `last_sync_at` and `battery_percent`, and emits `WATCH_VITAL_VIOLATION` (`NEW`) into `emergency_alerts` when thresholds are exceeded. |

IDs supplied by clients use lowercase canonical UUID strings. List endpoints accept zero-based `page` and `size` up to 100.

## Unopened scaffolds

- `GET /problem-solvings/{id}`
- `GET /reminders/{id}`
- `GET /caregiver-docs/{id}`
- `GET /server-maintenances/{id}`
- `GET /feedbacks/{id}`
- `POST /reminders`

These paths remain behind the deny-by-default rule. Their service placeholders return 501 if reached. The reminder request uses `HH:mm`. Swagger is public only in the `dev` profile with `prod` inactive.
