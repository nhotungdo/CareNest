# CareNest API permissions

All paths are relative to `/api/v1`. Requests to protected or unopened routes require a valid bearer token. Missing or invalid authentication returns 401. A valid token outside the allowed role or data scope returns 403. For a valid self-scoped profile request, an account that disappears before the profile read returns 404.

## Authentication (`UC-01`, `UC-02`)

| Method and path | Access |
| --- | --- |
| `POST /auth/login` | Public. Submit `identifier`, `password`, `accountType`, optional `loginMethod` (`PHONE` or `EMAIL`), and optional `rememberMe`. Strictly enforces phone (`^0\d{9}$`) vs email format without `username`. |
| `POST /auth/auto-login` | Public. Submit `identifier`, `password`, optional `channel` (`WEB` resolves across `ADMIN`/`MANAGER`/`STAFF`; `MOBILE` resolves across `FAMILY_MEMBER`/`ELDER`/`CAREGIVER`), optional `loginMethod` (`PHONE` or `EMAIL`), and optional `rememberMe`. |
| `POST /auth/login/send-otp` | Public. Verifies credentials with strict `loginMethod` (`PHONE` vs `EMAIL`), generates a random 6-digit OTP (5-minute TTL), and logs it exclusively to the Visual Studio Code Backend Terminal (displays `Vai tro : User` for `ELDER` and `FAMILY_MEMBER`). |
| `POST /auth/login/verify-otp` | Public. Verifies & consumes the single-use 6-digit login OTP from VS Code Terminal and issues a signed JWT (30 minutes default for Web session; 30 days when `rememberMe=true` or `channel=MOBILE`). |
| `POST /auth/send-otp` | Public (`ELDER`, `FAMILY_MEMBER`, and `CAREGIVER` only; administrative roles return 403). Validates 10-digit phone syntax (`^0\d{9}$`) & uniqueness, generates a random 6-digit OTP (5-minute TTL), and logs it exclusively to the Visual Studio Code Backend Terminal (`Vai tro : User` for `ELDER` / `FAMILY_MEMBER`). |
| `POST /auth/verify-otp` | Public. Verifies the 6-digit registration OTP issued for the 10-digit phone number. |
| `POST /auth/register` | Public for `ELDER` (Solo Elder living without family member: saves `phone`, `password_hash`, `family_member_id = null`, `relationship_with_family = null` directly in `elders` with automatic `Ông`/`Bà` honorific), `FAMILY_MEMBER` (Elder with Family Member: saves family phone in `family_members` without `email`, creates linked `Elder` with `phone = null` and `Ông`/`Bà` honorific), and `CAREGIVER` (`UC-01` Step 1 Người chăm sóc account registration). Returns 201 with signed JWT. |
| `GET /auth/me` | Authenticated (`ADMIN`, `MANAGER`, `STAFF`, `FAMILY_MEMBER`, `ELDER`, `CAREGIVER`). Returns current account summary. |
| `POST /auth/logout` | Authenticated (`ADMIN`, `MANAGER`, `STAFF`, `FAMILY_MEMBER`, `ELDER`, `CAREGIVER`). Stateless sign-out acknowledgement. |

| Account type | Login identifiers | Account status |
| --- | --- | --- |
| `ADMIN` | Email/Gmail or 10-digit phone (`0xxxxxxxxx`) | ACTIVE or INACTIVE |
| `STAFF` | Email/Gmail or 10-digit phone (`0xxxxxxxxx`) | ACTIVE or LOCKED |
| `MANAGER` | Email/Gmail or 10-digit phone (`0xxxxxxxxx`) | ACTIVE or LOCKED |
| `FAMILY_MEMBER` | 10-digit phone (`0xxxxxxxxx`) only (no email) | ACTIVE or LOCKED |
| `ELDER` | 10-digit phone (`0xxxxxxxxx`) only (Solo Elder) | ACTIVE or LOCKED |
| `CAREGIVER` | 10-digit phone (`0xxxxxxxxx`) or Email/Gmail | ACTIVE or LOCKED. Recruitment status is separate (`PENDING`, `APPROVED`, `REJECTED`). |

## System Administration (`UC-43`)

| Route | Required role and data scope |
| --- | --- |
| `GET /admins/{id}` | `ADMIN` reads their own account UUID. |
| `GET /admins/accounts` | `ADMIN` lists user accounts across all tables (`admins`, `managers`, `staffs`, `family_members`, solo `elders`, `caregivers`) with optional `role` and `search` filters. |
| `POST /admins/accounts` | `ADMIN` creates a new account in the selected role table. |
| `PUT /admins/accounts/{role}/{id}` | `ADMIN` edits profile fields of an account in the specified role table. |
| `PATCH /admins/accounts/{role}/{id}/status` | `ADMIN` locks or unlocks an account. |
| `GET /admins/roles-permissions` | `ADMIN` reads the static role permission matrix. |

## Elderly & Caregiver Profile Management (`UC-05`) and Operational Reads

| Route | Required role and data scope |
| --- | --- |
| `GET /staffs` | `MANAGER` lists monitoring staff for camera & elder monitoring assignment. |
| `GET /staffs/{id}` | `STAFF` reads their own account UUID; `MANAGER` may inspect a monitoring staff record. |
| `GET /managers/{id}` | `MANAGER` reads their own account UUID. |
| `GET /family-members/{id}` | `FAMILY_MEMBER` reads their own account UUID. |
| `GET /caregivers` | `MANAGER` lists caregivers (optional `recruitmentStatus` filter). |
| `GET /caregivers/{id}` | `CAREGIVER` reads their own account UUID; `MANAGER` may inspect a caregiver profile. |
| `PATCH /caregivers/{id}/recruitment` | `MANAGER` approves or rejects a caregiver recruitment profile (`APPROVED` / `REJECTED`). |
| `GET /elders` | `FAMILY_MEMBER` sees their linked elders, `ELDER` sees their own solo elder record, `STAFF` sees assigned elders, and `MANAGER` sees all elderly profiles. |
| `GET /elders/{id}` | Same relationship scope as `GET /elders`. |
| `POST /elders` | `FAMILY_MEMBER` only. Creates a new elderly profile for their family account. |
| `PUT /elders/{id}` | `FAMILY_MEMBER` owner (`elders.family_member_id == actor.id()`) or `ELDER` self (`id == actor.id()`). Edits elderly profile & emergency contact. |
| `PATCH /elders/{id}/management` | `MANAGER` only. Updates pre-saved emergency contact (`localEmergencyPhone`), assigned monitoring staff (`assignedStaffId`), or `profileStatus`. |
| `GET /vital-records?elderId=…` | Relationship scope (`FAMILY_MEMBER` owner, `ELDER` self, assigned `STAFF`, or `MANAGER` of managed elder). |
| `GET /emergency-alerts?elderId=…` | Relationship scope as above. |
| `GET /service-requests` | `FAMILY_MEMBER` sees requests under their elder ownership, `ELDER` sees their own requests, `MANAGER` sees assigned requests, and `CAREGIVER` sees assigned/completed requests. |
