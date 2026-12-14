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
| `POST /caregiver-profiles/me/submit` | `CAREGIVER` submits or resubmits their profile. The request can include the profile fields accepted by `PUT /caregiver-profiles/me` and saves them in the submission transaction. Requests without a body use the already saved profile. Both flows require `preferredWorkArea` in the format `ward, province`. A profile awaiting review is read-only. |
| `GET /caregiver-profiles/{id}` and `GET /caregiver-profiles/pending` | Manager review responses include the submitted `preferredWorkArea`, or null when no area was provided. |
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
