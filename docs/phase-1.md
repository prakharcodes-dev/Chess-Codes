# Phase 1

Standard chess supports castling, en passant and promotion in the browser and Java multiplayer state. The server validates moves and determines checkmate and stalemate. Chess960 castling remains unavailable.

## Storage

Local development defaults to the file-backed H2 database at `data/chesscodes.mv.db`. Set `DATABASE_URL` to override the JDBC connection. PostgreSQL connections may use a `postgresql://` URL or a JDBC URL with `DB_USER` and `DB_PASSWORD`. Keep credentials in environment secrets. Render requires `DATABASE_URL` and uses secure cookies.

The startup migration runner applies numbered SQL files from `backend/migrations` and records versions in `schema_versions`. The schema contains players, hashed guest sessions, games and ordered moves. A completed game and its moves are written in one transaction. Only server-validated online games with two players and at least one move are recorded. Local and computer games do not enter persistent history. Online records are marked noncompetitive for this phase.

Render free web services have ephemeral filesystems. [Render’s documentation](https://render.com/docs/free) also notes that free Render Postgres databases expire after 30 days. An external PostgreSQL free tier such as [Neon](https://neon.com/docs/introduction/plans) can provide durable storage within its limits. [Neon’s FAQ](https://neon.com/faqs) describes access without a credit card. No external database was provisioned. PostgreSQL integration and Docker builds remain unverified.

## Guest sessions

The server issues a random session cookie with HttpOnly and SameSite=Lax. It stores only the token hash and expires sessions after 30 days. HTTPS deployments set Secure automatically on Render or with `COOKIE_SECURE=true`. Local HTTP development omits Secure. A new profile replaces the browser’s current session. Clearing cookies or losing the browser can make the old profile unrecoverable.

The same-origin API provides GET, POST and PUT `/api/guest`, plus authenticated GET `/api/stats` and `/api/history`. Writes require `X-ChessCodes: 1`. Online room mutations also require a guest session. Active rooms remain in memory and do not survive restarts.

## Run locally

With JDK 17 and Maven, from the project root in PowerShell

```powershell
mvn -f backend/pom.xml package dependency:copy-dependencies
java -cp "backend/target/classes;backend/target/dependency/*" ChessServe
```

Open `http://localhost:9090`. On Linux and macOS, replace the classpath semicolon with a colon.

## Tests

```powershell
node --test tests/*.test.cjs
python -B -m unittest discover -s tests -p "test_*.py"
New-Item -ItemType Directory -Force .test-build | Out-Null
javac -d .test-build backend/src/*.java tests/ChessRulesTest.java
java -cp .test-build ChessRulesTest
$env:TEST_H2_JAR = (Resolve-Path backend/target/dependency/h2-2.4.240.jar).Path
node tests/player-integration.cjs
```

The integration test creates a disposable database in the system temporary directory and restarts the server. Set `TEST_JAVA` to a Java executable path if it is not on PATH.

For browser verification, create a guest, refresh and edit the profile. Use two separate browser profiles to join an online room and play a checkmate. Return to Dashboard to inspect history. Check local and computer play, castling, en passant and mobile layout. Browser verification is still outstanding.
