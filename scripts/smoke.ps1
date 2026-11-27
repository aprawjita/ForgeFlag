$ErrorActionPreference = "Stop"
$baseUrl = "http://localhost:8080"

$health = Invoke-RestMethod "$baseUrl/actuator/health"
if ($health.status -ne "UP") { throw "Backend is not healthy" }

$swagger = Invoke-WebRequest "$baseUrl/v3/api-docs"
if ($swagger.StatusCode -ne 200) { throw "OpenAPI document unavailable" }

Write-Host "FlagForge smoke check passed"
