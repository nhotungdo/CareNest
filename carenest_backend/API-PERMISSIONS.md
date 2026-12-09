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
| `GET /caregiver-profiles/me` | `CAREGIVER` reads their own UC-06 profile, account phone. |
| `PUT /caregiver-profiles/me` | `CAREGIVER` edits their own unsubmitted or rejected profile. |
| `PUT /caregiver-profiles/me/documents/{type}` | `CAREGIVER` uploads or replaces a document on their own unsubmitted or rejected profile using multipart field `file`. Accepts PDF, JPEG and PNG up to 10 MB. |
| `POST /caregiver-profiles/me/submit` | `CAREGIVER` submits or resubmits a complete profile for review. Repeating a successful submission while pending returns the existing profile. |

UC-06 profile responses include `desiredJobs`, a list of selected jobs. On PUT,
omit the field to retain existing selections or send an empty list to clear them.
Supported values are `BATHING`, `HOUSE_CLEANING`, `MEAL_ASSISTANCE`, and
`MEDICAL_ESCORT`. Job selection is optional for submission.
| `GET /caregiver-profiles/pending` | `MANAGER` lists submitted profiles awaiting review. |
| `POST /caregiver-profiles/{id}/review` | `MANAGER` approves or rejects the pending submission identified by `submittedAt`. Send `decision` as `APPROVED` or `REJECTED`, with a non-blank `reason` for rejection. A stale submission or a decision already recorded returns 409. |
| `GET /caregiver-profiles/{id}`, `GET /caregiver-profiles/{id}/documents/{type}` | `CAREGIVER` reads their own profile and documents. `MANAGER` reads profiles and documents after submission. |
| `GET /elders` | `FAMILY_MEMBER` sees their elders, `STAFF` sees assigned elders, and `MANAGER` sees managed elders. |
| `GET /vital-records?elderId=…` | Same relationship scope as elders. The smartwatch must belong to the same elder as the record. |
| `GET /emergency-alerts?elderId=…` | Same relationship scope as elders. Optional `status` filters by `NEW`, `PROCESSING` or `RESOLVED`. Snapshots and clips are excluded. |
| `GET /service-requests` | `FAMILY_MEMBER` sees requests under their elder ownership, `MANAGER` sees their assigned requests for managed elders, and `CAREGIVER` sees their assigned or completed requests. |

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

The team should confirm whether admins need explicit cross-account or elder access, whether managers may see unassigned requests, whether caregivers should retain access after completion, and which roles may receive camera metadata, documents, technical logs, and snapshots. These reads do not grant blanket administrator access.
