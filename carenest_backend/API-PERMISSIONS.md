# CareNest API permissions

All paths are relative to `/api/v1`. Requests to protected or unopened routes require a valid bearer token. Missing or invalid authentication returns 401. A valid token outside the allowed role or data scope returns 403. For a valid self-scoped profile request, an account that disappears before the profile read returns 404.

## Authentication

| Method and path | Access |
| --- | --- |
| `POST /auth/login` | Public. Submit `identifier`, `password` and `accountType`. |
| `POST /auth/register` | Public scaffold. `ADMIN`, `STAFF` and `MANAGER` requests return 403. `FAMILY_MEMBER` and `CAREGIVER` requests return 501 after validation. |

| Account type | Login identifiers | Account status |
| --- | --- | --- |
| `ADMIN` | Username or email | ACTIVE or INACTIVE |
| `STAFF` | Email | ACTIVE or LOCKED |
| `MANAGER` | Email | ACTIVE or LOCKED |
| `FAMILY_MEMBER` | Phone or email | ACTIVE or LOCKED |
| `CAREGIVER` | Phone or email | ACTIVE or LOCKED. Recruitment status is separate. |

Only ACTIVE accounts authenticate. An identifier matching two different accounts within the selected table is rejected. The signed JWT contains the account UUID and account type. The server reloads the account from its corresponding table for each authenticated request.

## Implemented reads

| Route | Required role and data scope |
| --- | --- |
| `GET /admins/{id}` | `ADMIN` reads their own account UUID. |
| `GET /staffs/{id}` | `STAFF` reads their own account UUID. |
| `GET /managers/{id}` | `MANAGER` reads their own account UUID. |
| `GET /family-members/{id}` | `FAMILY_MEMBER` reads their own account UUID. |
| `GET /caregivers/{id}` | `CAREGIVER` reads their own account UUID. |
| `GET /elders` | `FAMILY_MEMBER` sees their elders, `STAFF` sees assigned elders, and `MANAGER` sees managed elders. |
| `GET /cameras?elderId=…` | Same elder relationship scope. Returns non-sensitive camera metadata (excludes `streamRtspOrWebrtcUrl`). |
| `GET /cameras/{id}` | Same elder relationship scope as `GET /cameras`. Excludes `streamRtspOrWebrtcUrl`. |
| `GET /smartwatches?elderId=…` | Same elder relationship scope. Includes linkage, battery/connection status, and threshold settings. |
| `GET /smartwatches/{id}` | Same elder relationship scope as `GET /smartwatches`. |
| `GET /vital-records?elderId=…` | Same relationship scope as elders. The smartwatch must belong to the same elder as the record. |
| `GET /emergency-alerts?elderId=…` | Same relationship scope as elders. Optional `status` filters by `NEW`, `PROCESSING` or `RESOLVED`. Snapshots and clips are excluded. |
| `GET /service-requests` | `FAMILY_MEMBER` sees requests under their elder ownership, `MANAGER` sees their assigned requests for managed elders, and `CAREGIVER` sees their assigned or completed requests. |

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

The team should confirm whether admins need explicit cross-account or elder access, whether managers may see unassigned requests, whether caregivers should retain access after completion, and which roles may receive camera metadata, documents, technical logs, and snapshots. These reads do not grant blanket administrator access.
