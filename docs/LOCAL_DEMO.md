# Local Android emulator demo

This profile starts the current integrated backend with a local file-based H2 database and deterministic mock mind-map data. It is intended for local integration checks when MySQL is not installed or configured. The default profile remains MySQL.

## 1. Requirements

- JDK 17 or later
- The repository's Gradle Wrapper
- Android Studio and an Android emulator for the full device test

## 2. Start the backend (Windows PowerShell)

From the repository root:

```powershell
cd backend
..\frontend\gradlew.bat bootRun --args="--spring.profiles.active=demo"
```

The demo profile listens on port 8080 by default. It stores its local database under `backend/data/`, which is excluded from Git. It does not require a MySQL server or an AI API key.

To use another port when 8080 is already occupied:

```powershell
$env:SERVER_PORT = "8081"
..\frontend\gradlew.bat bootRun --args="--spring.profiles.active=demo"
```

When using a port other than 8080, update the Android API URL in `MindmapApiClient.java` to `http://10.0.2.2:8081/api/v1/mindmaps` before building the app.

## 3. Verify the backend

In another PowerShell window:

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/health
```

Expected response:

```json
{
  "status": "UP",
  "service": "almaeng-api"
}
```

Create a map:

```powershell
$body = @{
  sourceText = "광합성의 원리"
  depth = 5
} | ConvertTo-Json

Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8080/api/v1/mindmaps" `
  -ContentType "application/json" `
  -Body $body
```

The response should include a generated `mapId`, five nodes, and their edges. The demo profile uses clearly-labelled mock descriptions, not AI-generated content.

## 4. Run the Android app

Open the `frontend` directory in Android Studio, sync Gradle, start an emulator, and run the `app` configuration.

The Android emulator must call the host computer through `10.0.2.2`, not `localhost`. The current `MindmapApiClient.java` already uses:

```java
http://10.0.2.2:8080/api/v1/mindmaps
```

Enter a topic, choose 3, 5, or 8, and tap the map button.

## 5. Use MySQL / real AI later

Do not activate the demo profile when validating the MySQL environment. The default profile continues to use the MySQL settings in `application.yml`.

To enable real AI generation on the default profile, configure `ALMAENG_AI_ENABLED`, `ALMAENG_AI_API_KEY`, and `ALMAENG_AI_MODEL` as environment variables. Never commit API keys or database passwords.

## 6. Port 8080 is already in use

Check which process owns the port before stopping anything:

```powershell
Get-NetTCPConnection -LocalPort 8080 -State Listen |
  Select-Object LocalAddress, LocalPort, OwningProcess
Get-Process -Id <PID>
```

Stop the process only after confirming it is an old Almaeng backend instance. Do not terminate an unknown process.
