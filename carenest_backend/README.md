# CareNest backend

CareNest supports elderly users, relatives, caregivers, and administrators. This initial backend provides phone/password sign-in for existing BCrypt accounts, a paginated service and caregiver catalog, and access-controlled reads for care data.

The stack uses Java 21, Maven, Spring Boot 3.5, Spring Data JPA, Hibernate, MySQL Connector/J, Spring Security with JWT and BCrypt, Lombok, Jakarta Validation, and Springdoc OpenAPI. Tests use JUnit 5, Mockito, and MockMvc. Spring Boot 3.5.16 is the final open-source release in the requested Spring Boot 3.5 line. [Spring release announcement](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)

## Architecture

The base package is `com.carenest.backend`. Controllers validate inputs and delegate to interfaces in `service`. Classes in `service.impl` enforce access policies, own transaction boundaries, and map entities to response DTOs. The `repository` and `entity` packages map the existing database. Request and response records live in `dto.request` and `dto.response`. The `config`, `security`, `exception`, and `enums` packages contain shared infrastructure.

## Existing database

The schema is defined in [01_schema.sql](../database/01_schema.sql). Connect to the pre-existing `nestcare_db` using an authorized account with read access and update access to notifications if the read action is needed. Hibernate validates the schema at startup. SQL initialization and Open Session in View are disabled. If validation fails, compare the reported table or column with the schema and confirm that both reset PIN columns exist on legacy installations. The base schema already includes them.

| Tables | Data |
| --- | --- |
| `users`, `family_links`, `caregiver_profiles` | Accounts, family relationships, and caregiver profiles |
| `services`, `bookings` | Care service catalog and appointments |
| `devices`, `health_records`, `medication_schedules` | Devices, measurements, and medication reminders |
| `emergency_alerts`, `notifications` | Alerts and account notifications |

Identifiers are modeled as Java signed `Long` values. Lowercase MySQL enum labels are preserved in Java and API responses. The database generates audit timestamps and supplies `recorded_at` for health records.

## Build and run

You need a Java 21 JDK and access to the existing MySQL schema to start the application. Run the Maven Wrapper from this directory. It downloads Maven 3.9.12 on first use.

| Variable | Default or requirement |
| --- | --- |
| `DB_HOST` | `localhost` |
| `DB_PORT` | `3306` |
| `DB_NAME` | `nestcare_db` |
| `DB_USERNAME` | Required |
| `DB_PASSWORD` | Required |
| `JWT_SECRET` | Required Base64 string encoding at least 32 cryptographically random bytes |
| `JWT_EXPIRATION_MS` | `900000` |
| `CORS_ALLOWED_ORIGINS` | Empty by default. Use comma-separated origins such as `http://localhost:5173`. |
| `PORT` | `8080` |
| `SPRING_PROFILES_ACTIVE` | Use `dev` for Swagger or `prod` for production. |

Spring Boot reads the environment of the launched process. The main `application.properties` imports `application-jwt.properties` and enables Swagger for the development profile when production is inactive. Set variables in your shell, IDE run configuration, or deployment environment. To use a local file, copy `.env.example` to `.env`, fill in the required values, and explicitly import the file as Spring properties with PowerShell.

```powershell
Copy-Item .env.example .env
# Edit .env with your local database account and Base64 JWT secret.
$env:SPRING_CONFIG_IMPORT = 'file:./.env[.properties]'
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

If `.env` already exists, edit it directly. Keep its values in Java properties format without shell quoting. Use deployment-managed environment variables and secrets in production.

```powershell
.\mvnw.cmd clean compile
.\mvnw.cmd test
.\mvnw.cmd package
java -jar target/carenest-backend-0.1.0-SNAPSHOT.jar
```

Use `./mvnw` on macOS and Linux.

Maven tests use mocked repositories and run without database credentials. With the `dev` profile, open [Swagger UI](http://localhost:8080/swagger-ui/index.html) or the [OpenAPI JSON](http://localhost:8080/v3/api-docs). Swagger accepts the bearer token returned by login. Documentation is disabled by default and in production.

Run the saved HTTP smoke checks against a local development instance with the Postman CLI.

```sh
postman collection run postman/collections/smoke --no-report-events
```

Use a development database for these checks. They cover public listings, validation, and access denial, including an invalid login attempt.

## API routes

See [API permissions](API-PERMISSIONS.md) for endpoint access by role and ownership.

All paths below are relative to `/api/v1`. JSON responses include `success`, `message`, `data`, and `timestamp`. Paged reads accept `page` and `size`, defaulting to page 0 and 20 items, with a maximum size of 100.

| Resource | Available operations | Pending operations |
| --- | --- | --- |
| `/auth` | `POST /login` | `POST /register` returns 501 for non-admin requests and 403 for admin requests |
| `/users` | `GET /me` | `PUT /me` |
| `/family-links` | `GET /` lists the caller's links | `POST /`, `DELETE /{id}` |
| `/caregivers` | `GET /` lists available caregiver profiles | |
| `/services` | `GET /` lists active services | |
| `/bookings` | `GET /` lists bookings scoped by role and assignment | `POST /`, `PATCH /{id}/cancel` |
| `/devices` | `GET /` with optional `deviceType` | `POST /`, `DELETE /{id}` |
| `/health-records` | `GET /` ordered by recorded time, newest first | |
| `/medications` | `GET /` | `POST /`, `PUT /{id}`, `DELETE /{id}` |
| `/emergency-alerts` | `GET /` with optional `status` | `POST /`, `PATCH /{id}/resolve` |
| `/notifications` | `GET /` with optional `read`, `PATCH /{id}/read` | |

A bare `/` in the table represents the resource base path without a trailing slash. The catalog and authentication routes are public. Other available operations require a bearer token. Device, health, medication, and alert reads default to the caller and accept an optional `userId` for relatives with an active link to an elderly account. Caregivers can see bookings assigned to them. Access to another person's care data as a caregiver is denied pending care-context authorization. The admin role has no blanket access to private data. Private writes in the pending column receive HTTP 403 until authorization is implemented. Their service placeholders return HTTP 501 if reached.

The web login comment still points to `/api/auth/login`. The mobile client currently defaults to port 3000 and refers to `/medication-schedules` and `/cameras`. Use the paths in this table when connecting those clients.

## Pending work

Implement registration and verified role enrollment, then add authorization and lifecycle rules for family links, assigned care, bookings, devices, medication schedules, and alerts. Connect the clients to the implemented routes. Payment processing, camera streaming, automatic device monitoring, and emergency dispatch are outside this phase.
