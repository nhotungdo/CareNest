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
| `GET /managers/{id}` | `MANAGER` reads their own account UUID. |
| `GET /family-members/{id}` | `FAMILY_MEMBER` reads their own account UUID. |
| `GET /caregivers/{id}` | `CAREGIVER` reads their own account UUID. |
| `GET /elders` | `FAMILY_MEMBER` sees their elders, `STAFF` sees assigned elders, and `MANAGER` sees managed elders (including contact and linked camera/watch metadata). |
| `GET /vital-records?elderId=…` | Same relationship scope as elders. The smartwatch must belong to the same elder as the record. |
| `GET /emergency-alerts` | `FAMILY_MEMBER` requires `elderId` (own elder); `STAFF` and `MANAGER` can filter by `elderId`, `status`, `triggerSource` or list operations queue. Snapshots and clips are excluded. |
| `GET /emergency-alerts/{id}` | Alert detail with elder profile, camera metadata (no RTSP secret), latest vitals, and `ProblemSolving` timeline. |
| `GET /emergency-alerts/stream` | `STAFF` or `MANAGER` subscribes to live Server-Sent Events (`alert.created`, `alert.deduplicated`, `alert.acknowledged`, `alert.resolved`). |
| `POST /emergency-alerts/sos` | `FAMILY_MEMBER` (own elder), `STAFF`, or `MANAGER` triggers SOS/No-Response/simulated alert with 120s deduplication and staff auto-assignment (`201 Created` for new alert, `200 OK` when deduplicated). |
| `PATCH /emergency-alerts/{id}/acknowledge` | `STAFF` acquires handling lock (`NEW -> PROCESSING` + `ProblemSolving` row). Returns 409 if another staff already acknowledged. |
| `PATCH /emergency-alerts/{id}/resolve` | `STAFF` (lock owner) or `MANAGER` resolves alert (`RESOLVED`) with action taken and note. |
| `GET /service-requests` | `FAMILY_MEMBER` sees requests under their elder ownership, `MANAGER` sees their assigned requests for managed elders, and `CAREGIVER` sees their assigned or completed requests. |
| `GET /staffs` | `ADMIN` or `MANAGER` lists staff accounts. |
| `GET /caregivers` | `ADMIN` or `MANAGER` lists caregiver profiles. Optional `status` filters by `RecruitmentStatus`. |
| `PATCH /caregivers/{id}/recruitment` | `MANAGER` only. Sets caregiver `recruitmentStatus` (`APPROVED` / `REJECTED`) and `approvedByManager`. |
| `GET /feedbacks` | `ADMIN` sees `AI` and `SYSTEM` feedback; `MANAGER` sees `CAREGIVER` feedback. |
| `PATCH /feedbacks/{id}/acknowledge` | `ADMIN` (for `AI`/`SYSTEM`) or `MANAGER` (for `CAREGIVER`) marks feedback `REVIEWED` (or `RESOLVED`). |
| `GET /server-maintenances` | `ADMIN` only. Lists server maintenance logs ordered by `performedAt` descending. |
| `POST /server-maintenances` | `ADMIN` only. Records a server/AI maintenance operation. |
| `GET /admins/accounts` | `ADMIN` only. Lists accounts across roles (or filtered by `accountType`). |
| `PATCH /admins/accounts/{accountType}/{id}/status` | `ADMIN` only. Locks or unlocks non-`ADMIN` accounts (`ACTIVE` / `LOCKED`). |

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

IDs supplied by clients use lowercase canonical UUID strings. List endpoints accept zero-based `page` and `size` up to 100.

## Unopened scaffolds

- `GET /cameras/{id}`
- `GET /smartwatches/{id}`
- `GET /problem-solvings/{id}`
- `GET /reminders/{id}`
- `GET /caregiver-docs/{id}`
- `GET /server-maintenances/{id}`
- `GET /feedbacks/{id}`
- `POST /reminders`

These paths remain behind the deny-by-default rule. Their service placeholders return 501 if reached. The reminder request uses `HH:mm`. Swagger is public only in the `dev` profile with `prod` inactive.
