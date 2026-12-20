# CampusHub Backend

Spring Boot 4.1 (Java 21) REST API for the CampusHub frontend. Everything is under `/api`.

## Running
```bash
./mvnw spring-boot:run   # http://localhost:8080, H2 file database in ./data
./mvnw verify            # all tests (in-memory database)
```
Demo accounts are created on start-up (password `Demo1234`): `ayse.yilmaz@metu.edu.tr` (student),
`burak.celik@metu.edu.tr` (not verified yet), `zeynep.demir@metu.edu.tr` (University Admin),
`mert.aydin@metu.edu.tr` (student, to assign as a Club Manager when trying "Create a club").
By default no e-mail is sent: verification codes are written to the log and `123456` always works
(to send real e-mails see "E-mail").
The frontend's `npm run dev` proxies `/api` to this server.

Deployment (EC2 + nginx, GitHub Actions): see [`deploy/README.md`](deploy/README.md).

## Code layout
Classic layers, one package each (`src/main/java/com/campushub/`):

| Package | What goes there | Examples |
|---|---|---|
| `controller` | HTTP endpoints only: read the request, call a service, return a DTO | `AuthController`, `SessionController`, `EventController`, `ClubController`, `StudyGroupController`, `UserController`, `MeController` |
| `service` | Business rules and transactions | `RegistrationService`, `VerificationService`, `OtpService`, `SessionService`, `EventService`, `StudyGroupService`, `UserManagementService` |
| `repository` | Spring Data JPA repositories | `UserRepository`, `EventRepository`, `RefreshTokenRepository` |
| `model` | JPA entities and enums (tables come from Flyway, `src/main/resources/db/migration`) | `User`, `Event`, `OtpCode`, `RefreshToken`, `Role`, `AccountStatus` |
| `dto` | Request and response records: the JSON the frontend sends and receives | `RegisterRequest`, `AuthSession`, `CampusEvent`, `EventDetail`, `PageResponse` |
| `exception` | Error contract: `ErrorCode`, `ApiException`, and the handler that turns every error into Problem Details | `ApiExceptionHandler`, `Problems` |
| `security` | Helpers around the signed-in user and the refresh cookie | `CurrentUser`, `RefreshCookies` |
| `validation` | Custom Bean Validation constraints | `StrongPassword` |
| `config` | Spring configuration and `campushub.*` settings | `SecurityConfig`, `JwtConfig`, `CampushubProperties` |
| `util` | Small stateless helpers | `Emails` |
| `demo` | Demo accounts and events (`campushub.demo-data.enabled`) | `DemoData`, `DemoEvents` |

Rules of thumb:
- Controllers never use repositories directly; services never build HTTP responses.
- Entities (`model`) never leave the service layer as JSON: map them to a `dto` record.
- Throw `ApiException(ErrorCode.X, "text for the user")` for expected errors; the handler does the rest.

## API contract
The frontend (`campushub-frontend`) defines the contract this API follows:
- Errors: RFC 9457 Problem Details with `code` and `fieldErrors` — frontend README "API errors";
  the codes in `exception/ErrorCode.java` must match `src/lib/errorCodes.ts`.
- Sessions: 15-minute access token (JWT) + 7-day rotating refresh token in an httpOnly cookie —
  frontend README "Authentication".
- Roles and paging — frontend README "Roles" and "Paging".

## Settings
`src/main/resources/application.properties`; on the server they come from `/opt/campushub/app.env`,
which the deploy workflow (`.github/workflows/deploy.yml`) keeps up to date. Nothing has to be set by hand:

| Variable | Default | On the server |
|---|---|---|
| `CAMPUSHUB_JWT_SECRET` | dev-only value | Access-token signing key. **Generated once on the instance** by the first deploy (`openssl rand`), kept afterwards; it never goes through GitHub or the SSM command history. |
| `CAMPUSHUB_DB_URL` | `./data/campushub` | From the GitHub variable `CAMPUSHUB_DB_URL`; default: H2 file `/opt/campushub/data/campushub`. See "Database". |
| `CAMPUSHUB_DB_USERNAME` | `sa` | From the GitHub variable `CAMPUSHUB_DB_USERNAME` (default `sa`, for H2). |
| `CAMPUSHUB_DB_PASSWORD` | empty | Read **on the instance** from the SSM parameter named in the GitHub variable `CAMPUSHUB_DB_PASSWORD_PARAMETER`; no parameter = no password (H2). |
| `APP_DEVELOPER_ADMIN_EMAILS` | empty | From the GitHub variable `DEVELOPER_ADMIN_EMAILS`: comma-separated e-mails of the Developer Admins (see "Developer Admins"). Never put the addresses in the repository. |
| `CAMPUSHUB_DEMO_DATA` | `true` | From the GitHub variable `CAMPUSHUB_DEMO_DATA` (`true`/`false`, default `true`). |
| `CAMPUSHUB_COOKIE_SECURE` | `false` | From the GitHub variable `CAMPUSHUB_COOKIE_SECURE`; set `true` once the site has HTTPS. |
| `CAMPUSHUB_OTP_FIXED_CODE` | `123456` | Every verification code is this; set it in `app.env` (empty value) for random codes. Set to empty automatically when mail is on. |
| `CAMPUSHUB_MAIL_ENABLED` | `false` | From the GitHub variable `CAMPUSHUB_MAIL_ENABLED`. `true` = codes are e-mailed (Brevo), see "E-mail". |
| `CAMPUSHUB_MAIL_USERNAME` | empty | From the GitHub variable `CAMPUSHUB_MAIL_USERNAME`: the Brevo SMTP login (`xxxx@smtp-brevo.com`). |
| `CAMPUSHUB_MAIL_FROM` | empty | From the GitHub variable `CAMPUSHUB_MAIL_FROM`: a sender address verified in Brevo. |
| `CAMPUSHUB_MAIL_PASSWORD` | empty | Brevo SMTP key, read **on the instance** from the SSM parameter named in `CAMPUSHUB_MAIL_PASSWORD_PARAMETER`. |

To rotate the JWT secret (logs everyone out): delete its line from `app.env` and deploy again.

## Developer Admins
COD-133. The development team's accounts can do everything a Student, Club Manager, University Admin and System
Admin can, to test and maintain the platform. Who they are comes only from `APP_DEVELOPER_ADMIN_EMAILS`
(comma-separated, case and spaces ignored); the addresses are never in the repository.

- When an access token is issued (log-in, refresh), a verified account whose e-mail is in the list gets the role
  `DEVELOPER_ADMIN` (`security/DeveloperAdmins`). It is **not stored** in `users.role`, which keeps the user's own
  role, so it cannot be given or removed in the application (also not in user and role management, US-05).
- The list is read at start-up. To add or remove someone: change the GitHub variable `DEVELOPER_ADMIN_EMAILS` and
  deploy (the deploy restarts the app). A removed address loses the role with its next access token (log-in, or the
  refresh within 15 minutes).
- `SecurityConfig#roleHierarchy` makes `DEVELOPER_ADMIN` pass every role check, per URL and in `@PreAuthorize`.
  Checks that read the user from the database (editing a club, announcements of a club) also let a Developer Admin
  through, for every club. Everyone else keeps getting `403 FORBIDDEN`.
- Locally: `APP_DEVELOPER_ADMIN_EMAILS=ayse.yilmaz@metu.edu.tr ./mvnw spring-boot:run`.

## E-mail
Verification codes are sent over SMTP with [Brevo](https://www.brevo.com) (free plan: 300 e-mails/day, no domain
needed). Off by default; then `LoggingOtpSender` only writes codes to the log. With `campushub.mail.enabled=true`
`MailOtpSender` sends them; if sending fails the request returns `INTERNAL_ERROR` and nothing is saved, so the
student can just try again.

1. **Brevo:** create a free account. *Senders, Domains & Dedicated IPs → Senders*: add and confirm the address
   e-mails should come from. Note: with a free-mail sender (e.g. Gmail) Brevo may show a `…@…brevosend.com`
   address as the sender instead; the display name stays "CampusHub".
2. **SMTP key:** *SMTP & API → SMTP*: note the **login** (`xxxx@smtp-brevo.com`) and generate an **SMTP key**.
3. **Key in AWS:** Systems Manager → Parameter Store → create `/campushub/mail-password`, type **SecureString**,
   value = the SMTP key. Allow the EC2 instance role `ssm:GetParameter` on it (same as the DB password, see below).
4. **GitHub variables** (Settings → Secrets and variables → Actions → Variables): `CAMPUSHUB_MAIL_ENABLED=true`,
   `CAMPUSHUB_MAIL_USERNAME=<login>`, `CAMPUSHUB_MAIL_FROM=<verified sender>`,
   `CAMPUSHUB_MAIL_PASSWORD_PARAMETER=/campushub/mail-password`. Deploy again. Codes are then random.

Locally, set the same `CAMPUSHUB_MAIL_*` environment variables (with `CAMPUSHUB_MAIL_PASSWORD=<key>` directly)
and `CAMPUSHUB_OTP_FIXED_CODE=` (empty) before `./mvnw spring-boot:run`.

## Database
Default: H2 in a file on the instance. The schema comes from Flyway migrations written in PostgreSQL-compatible
SQL, and the PostgreSQL driver is already included, so switching to **AWS RDS PostgreSQL** is configuration only:

1. **RDS:** create a PostgreSQL instance in the same region/VPC, database name `campushub`. In its security group
   allow port 5432 **only from the EC2 instance's security group** (no public access).
2. **Password:** Systems Manager → Parameter Store → create `/campushub/db-password`, type **SecureString**.
   The EC2 instance role needs `ssm:GetParameter` on that parameter (and `kms:Decrypt` if you use your own KMS key):
   ```json
   { "Effect": "Allow", "Action": "ssm:GetParameter",
     "Resource": "arn:aws:ssm:<REGION>:<ACCOUNT_ID>:parameter/campushub/db-password" }
   ```
   The password is read by the instance during the deploy, so it never appears in GitHub or in the SSM command history.
3. **GitHub variables** (backend repo, Settings → Secrets and variables → Actions → Variables):
   | Variable | Example |
   |---|---|
   | `CAMPUSHUB_DB_URL` | `jdbc:postgresql://<endpoint>.rds.amazonaws.com:5432/campushub?sslmode=require` |
   | `CAMPUSHUB_DB_USERNAME` | `campushub` |
   | `CAMPUSHUB_DB_PASSWORD_PARAMETER` | `/campushub/db-password` |
4. **Deploy** (push to `main` or run the workflow by hand). Flyway creates the tables on the empty database;
   with demo data on, the demo accounts and events are created too.

Data in the old H2 file is **not** copied over; the file stays in `/opt/campushub/data`. Removing the three
variables switches back to it.
