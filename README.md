# Helpdesk Ticket API

Java 21, Spring Boot, Spring MVC, Spring Data JPA and MySQL. The Maven Wrapper downloads Maven on first use.

## CI and deployment

See the [step-by-step deployment guide](docs/deployment.md) for Windows Git setup, pull requests, GitHub Actions, GHCR, EC2, secrets, verification, rollback and cleanup.

- [CI](.github/workflows/ci.yaml) verifies Java 21, uploads JaCoCo and smoke-tests Docker Compose with MySQL. Successful main pushes and manual main runs publish the tested image to GHCR.
- [Deploy to EC2](.github/workflows/deploy.yaml) runs manually from main with a tag or digest. It uses [production Compose](compose.prod.yaml), EC2-local database credentials and a persistent volume. Access the unauthenticated API through an SSH tunnel.
- Keep using `compose.yaml` for local builds. Production has a separate Compose project and volume.

## Project layout

```text
pom.xml
mvnw, mvnw.cmd, .mvn/wrapper/maven-wrapper.properties
src/main/java/com/example/helpdesk/
  HelpdeskApplication.java
  controller/   TicketController
  service/      TicketService
  repository/   TicketRepository
  entity/       Ticket, Priority, Status
  dto/          TicketRequest, StatusRequest, TicketResponse
  exception/    ApiExceptionHandler, TicketNotFoundException
src/main/resources/application.properties
src/test/java/com/example/helpdesk/TicketApiTest.java
```

Controllers validate request DTOs, services manage transactions and repositories persist tickets through JPA. Responses include creation and update timestamps. Global exception handling returns problem details. The API supports CRUD, status changes and combined filters.

## Testing and coverage

Use PowerShell in the project directory with a permanent JDK 21 on PATH and JAVA_HOME. Keep the JDK outside target because clean removes that directory. No global Maven or database is required.

```powershell
java --version
$env:JAVA_HOME
.\mvnw.cmd -v
.\mvnw.cmd clean verify
Start-Process .\target\site\jacoco\index.html
```

TicketServiceTest uses Mockito, TicketControllerTest uses MockMvc with a mocked service, and TicketApiTest exercises the full application with H2. For a quicker run use `.\mvnw.cmd test`. The Docker build skips tests, so run verify separately.

## Docker Compose

Use Docker Desktop with Linux containers, BuildKit and Compose v2 with --wait support. This route needs no host Java or MySQL installation.

```powershell
if (!(Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

Set different strong values for MYSQL_PASSWORD and MYSQL_ROOT_PASSWORD. Single-quote values containing dollar signs. Save and close the file. Keep .env private. The default port is 8080.

```powershell
docker compose config --quiet
docker compose build app
docker compose up -d --wait --wait-timeout 300
docker compose ps
Invoke-RestMethod http://localhost:8080/actuator/health
'SELECT DATABASE(), CURRENT_USER(), COUNT(*) FROM tickets;' | docker compose exec -T mysql sh -c 'MYSQL_PWD=$MYSQL_PASSWORD mysql -h127.0.0.1 -u$MYSQL_USER $MYSQL_DATABASE'
```

Expect two healthy services, UP and a row count. MySQL stays on the internal network. An authenticated SQL check gates app startup. Each container has a 512 MiB memory limit and bounded logs. Allow additional memory for Docker Desktop and the build. The non-root JRE container uses a 256 MiB heap and four database connections at most.

## Optional local database

Start MySQL and run `mysql -u root -p`. Replace the password placeholder before executing the SQL.

```sql
CREATE DATABASE IF NOT EXISTS helpdesk CHARACTER SET utf8mb4;
CREATE USER 'helpdesk_app'@'localhost' IDENTIFIED BY 'replace-with-a-strong-password';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX
ON helpdesk.* TO 'helpdesk_app'@'localhost';
EXIT;
```

Hibernate creates and updates the tickets table at startup. The default JDBC URL is `jdbc:mysql://localhost:3306/helpdesk`. Set `DB_URL` to override it.

## Run from PowerShell

Set JAVA_HOME to your installed JDK 21 directory. The tests use H2 in memory and require no MySQL credentials.

```powershell
.\mvnw.cmd -v
$env:DB_USERNAME = 'helpdesk_app'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL app password' -AsSecureString)).Password
.\mvnw.cmd spring-boot:run
```

Open [Swagger UI](http://localhost:8080/swagger-ui/index.html), [OpenAPI JSON](http://localhost:8080/v3/api-docs) or [health](http://localhost:8080/actuator/health).

## Sample requests

Run these in the same PowerShell session from the project directory. For local execution use a second terminal while Spring Boot runs.

```powershell
$api = 'http://localhost:8080/api/tickets'
$json = 'application/json'
$ticket = Invoke-RestMethod -Method Post -Uri $api -ContentType $json -Body '{"title":"VPN issue","description":"Connection times out","priority":"HIGH"}'
$url = "$api/$($ticket.id)"
Invoke-RestMethod $api
Invoke-RestMethod "$($api)?status=OPEN&priority=HIGH"
Invoke-RestMethod $url
Invoke-RestMethod -Method Put -Uri $url -ContentType $json -Body '{"title":"VPN issue","description":"Fails on Wi-Fi only","priority":"MEDIUM"}'
Invoke-RestMethod -Method Patch -Uri "$url/status" -ContentType $json -Body '{"status":"IN_PROGRESS"}'
```

### Verify persistence and delete the sample

For Compose, recreate both containers while keeping the named volume. The same ID and updated fields should survive.

```powershell
docker compose down
docker compose up -d --wait --wait-timeout 300
$saved = Invoke-RestMethod $url
if ($saved.id -ne $ticket.id -or $saved.status -ne 'IN_PROGRESS' -or $saved.priority -ne 'MEDIUM') {
    throw 'Persistence check failed'
}
```

For either setup, delete the sample and confirm HTTP 404.

```powershell
Invoke-RestMethod -Method Delete -Uri $url
curl.exe -i $url
```

POST and PUT require a nonblank title (up to 200 characters), nonblank description (up to 4000 characters) and priority (`LOW`, `MEDIUM`, `HIGH`). Status can be `OPEN`, `IN_PROGRESS` or `RESOLVED`. Omitting it defaults to OPEN on creation and preserves the existing value on PUT. Either filter can be used alone. Supplying both requires both to match.

Creation returns 201 with a Location header. Reads and updates return 200. Deletion returns 204. Invalid input returns 400 and missing tickets return 404.

## Troubleshooting and cleanup

- For startup failures run `docker compose ps -a` and `docker compose logs --tail 80 mysql app`. If a container exits with code 137, check Docker Desktop memory and the service limits.
- If port 8080 is busy, change APP_PORT in .env, run Compose up again and adjust the URLs above.
- MySQL initializes credentials only on an empty volume. If authentication fails after editing .env, restore the original values or change the database credentials explicitly.
- Run `docker compose down` to remove containers while preserving tickets. **Only for a disposable database**, `docker compose down -v` also deletes the database volume and all its tickets.
- Run `.\mvnw.cmd clean` to remove local build output and coverage reports. Check disk usage with `docker system df`.
