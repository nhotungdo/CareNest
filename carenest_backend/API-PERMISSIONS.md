# CareNest API permissions

All API paths below are relative to `/api/v1`. The role names in the table are Spring Security roles. JWT authentication loads the current role and active status from the account. A missing or invalid bearer token on a protected route returns HTTP 401. A valid token outside the allowed role or data scope receives HTTP 403, except for the owner-scoped notification lookup described below.

## Public endpoints

| Method and path | Behavior |
| --- | --- |
| `POST /auth/login` | Checks phone and password for an active account and issues a bearer token. |
| `POST /auth/register` | A valid request for `admin` returns 403. Valid requests for other roles return 501 while registration is pending. |
| `GET /caregivers` | Lists available profiles tied to active caregiver accounts. |
| `GET /services` | Lists active care services. |

## Authenticated endpoints

| Method and path | ELDERLY | RELATIVE | CAREGIVER | ADMIN |
| --- | --- | --- | --- | --- |
| `GET /users/me` | Own profile | Own profile | Own profile | Own profile |
| `GET /family-links` | Links where the caller is a participant | Same | Same | Same |
| `GET /bookings` | Own care bookings | Bookings made by the caller for an elderly user with an active link | Bookings assigned to the caller | Denied |
| `GET /devices`, `GET /health-records`, `GET /medications`, `GET /emergency-alerts` | Own data | Own data or an elderly user's data with an active link | Own data | Own data |
| `GET /notifications`, `PATCH /notifications/{id}/read` | Own notifications | Own notifications | Own notifications | Own notifications |

Device, health record, medication, and emergency alert reads default to the caller. A relative can supply `userId` for an elderly account with an active link. Changing the requested ID does not grant additional access. Marking a notification read returns 404 when the ID is absent from the caller's notifications, including when it belongs to another user.

## Pending operations

These routes receive HTTP 403 for authenticated callers until their authorization is implemented.

| Resource | Methods and paths |
| --- | --- |
| Users | `PUT /users/me` |
| Family links | `POST /family-links`, `DELETE /family-links/{id}` |
| Bookings | `POST /bookings`, `PATCH /bookings/{id}/cancel` |
| Devices | `POST /devices`, `DELETE /devices/{id}` |
| Medications | `POST /medications`, `PUT /medications/{id}`, `DELETE /medications/{id}` |
| Emergency alerts | `POST /emergency-alerts`, `PATCH /emergency-alerts/{id}/resolve` |

Swagger UI and the OpenAPI document are public only when the `dev` profile is active and `prod` is inactive.
