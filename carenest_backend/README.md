# CareNest backend

CareNest monitors elderly profiles and supports family members, monitoring staff, managers, administrators, and caregivers. The backend uses Java 21, Spring Boot 3.5, Maven Wrapper, Hibernate, MySQL and Spring Security.

## Architecture and database

Controllers inject service interfaces. Implementations in `service.impl` enforce permissions, own transactions and map entity data to DTOs. Repositories and entities model the existing schema under `com.carenest.backend`. See [AGENTS.md](AGENTS.md) for project conventions.

The source of truth is [database/schema_mysql.sql](../database/schema_mysql.sql) for **elder_care_db**. It replaces the legacy 10-table `nestcare_db` design with 16 tables.

| Table | Entity |
| --- | --- |
| `admins` | `Admin` |
| `staffs` | `Staff` |
| `managers` | `Manager` |
| `family_members` | `FamilyMember` |
| `elders` | `Elder` |
| `cameras` | `Camera` |
| `smartwatches` | `Smartwatch` |
| `vital_records` | `VitalRecord` |
| `emergency_alerts` | `EmergencyAlert` |
| `problem_solvings` | `ProblemSolving` |
| `reminders` | `Reminder` |
| `caregivers` | `Caregiver` |
| `caregiver_docs` | `CaregiverDoc` |
| `service_requests` | `ServiceRequest` |
| `server_maintenances` | `ServerMaintenance` |
| `feedbacks` | `Feedback` |

Hibernate generates lowercase UUID strings for entity primary keys. IDs and foreign keys correspond to MySQL `CHAR(36)` columns. CHECK-constrained enums are stored as uppercase strings in `VARCHAR`. The four JSON fields map to Jackson `JsonNode` with Hibernate JSON JDBC mapping. Reminder times use `VARCHAR(5)` and are validated as `HH:mm`.

Connect to a pre-provisioned, authorized schema that matches the SQL. The supplied SQL includes destructive statements and sample inserts. The application validates mappings at startup with `ddl-auto=validate`, keeps SQL initialization disabled and uses `open-in-view=false`. Legacy migrations apply to the old database.

For an existing `elder_care_db` without the caregiver preferred work area column, apply [V7__caregiver_preferred_work_area.sql](../database/migrations/V7__caregiver_preferred_work_area.sql) before starting the updated backend.

## Environment and commands

| Variable | Requirement or default |
| --- | --- |
| `DB_HOST`, `DB_PORT`, `DB_NAME` | `localhost`, `3306`, `elder_care_db` |
| `DB_USERNAME`, `DB_PASSWORD` | Required database credentials |
| `JWT_SECRET` | Base64 encoding of at least 32 random bytes |
| `JWT_EXPIRATION_MS` | `900000` |
| `PORT` | `8080` |
| `CORS_ALLOWED_ORIGINS` | Empty by default. Accepts a comma-separated origin list. |
| `SPRING_PROFILES_ACTIVE` | Use `dev` for Swagger and `prod` for production. |

Use process environment variables or copy `.env.example` to `.env`, fill in your local values and set `SPRING_CONFIG_IMPORT=file:./.env[.properties]`. In PowerShell, run from the backend directory.

```powershell
.\mvnw.cmd clean compile
.\mvnw.cmd test
$env:SPRING_CONFIG_IMPORT = 'file:./.env[.properties]'
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

On macOS and Linux use `./mvnw`. Tests use mocks and connectionless Hibernate metadata. Swagger is available under `/swagger-ui/index.html` and OpenAPI under `/v3/api-docs` in development. The saved smoke collection can run against an authorized development instance using `postman collection run postman/collections/smoke --no-report-events`.

## Authentication and API changes

Send `identifier`, `password` and uppercase `accountType` to `POST /api/v1/auth/login`. An elder is a monitored profile. The five account types and their supported identifiers are documented in [API-PERMISSIONS.md](API-PERMISSIONS.md). The success envelope contains `data.accessToken`, `data.tokenType` and `data.expiresInMs`. Existing tokens must be replaced by logging in again. Seed password hashes are demo placeholders. Login requires a real BCrypt hash provisioned through an authorized process.

[API-PERMISSIONS.md](API-PERMISSIONS.md) lists every route, its role and ownership scope, and the unopened scaffolds.

| Legacy behavior | Client change |
| --- | --- |
| Login with `phone` and `password` | Send `identifier`, `password` and `accountType`. Mobile currently reads `data.token` and `data.user`. Read `data.accessToken` and use the role-specific profile endpoint. Web's login comment points to `/api/auth/login`. Use `/api/v1/auth/login`. |
| Numeric IDs and lowercase legacy roles | Use UUID strings, and account types `ADMIN`, `STAFF`, `MANAGER`, `FAMILY_MEMBER` or `CAREGIVER`. |
| `/users` and `/family-links` | Use the role-specific account route or `/elders` for the new family-to-elder relationship. |
| `/services`, `/bookings` | Removed. `/service-requests` is the scoped read for the new workflow. |
| `/devices` and Mobile `GET /cameras` | The new `/cameras/{id}` and `/smartwatches/{id}` routes remain unopened scaffolds. |
| `/health-records` | Use `GET /vital-records?elderId=…`. The old health-record write has no replacement in this phase. |
| `/medications` and Mobile `/medication-schedules` | The new reminder routes are scaffolds. There is no taken action in this phase. |
| `/emergency-alerts` | List requires `elderId` and returns the new alert DTO. The old create, resolve and Mobile SOS calls have no replacement in this phase. |
| `/notifications` and public caregiver discovery | Notification routes and the public caregiver listing were removed. Caregivers can read their own account. |
| Mobile reset PIN and password-reset calls | These routes are unavailable. The new schema has no reset PIN fields. |
| Mobile default port 3000 | Configure the service URL for the deployed backend. The default backend port is 8080. |

## Pending features

Registration, account administration, elder profile writes, camera and watch access, incident handling, reminder delivery, caregiver document handling, service assignment, maintenance and feedback workflows remain pending. The skeleton has no device communication, AI detection, medical diagnosis, emergency dispatch, notification delivery or file upload implementation.
