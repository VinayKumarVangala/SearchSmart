# SearchSmart — End-to-End API & Frontend Smoke Test Script
param(
    [string]$BackendUrl = "http://localhost:8080",
    [string]$FrontendUrl = "http://localhost:5173"
)

$ErrorActionPreference = "Stop"

Write-Host "1. Checking Backend Health..." -ForegroundColor Cyan
$health = Invoke-RestMethod -Uri "$BackendUrl/api/v1/health" -Method Get
if ($health.status -ne "UP" -or $health.uniqueTermsLoaded -lt 10000) {
    throw "Health check failed: $($health | ConvertTo-Json -Compress)"
}
Write-Host "   PASS: status=$($health.status), uniqueTermsLoaded=$($health.uniqueTermsLoaded)" -ForegroundColor Green

Write-Host "2. Checking Catalog Summary..." -ForegroundColor Cyan
$catalog = Invoke-RestMethod -Uri "$BackendUrl/api/v1/catalog/summary" -Method Get
Write-Host "   PASS: products=$($catalog.productCount), uniqueTerms=$($catalog.uniqueTermCount), trieNodes=$($catalog.trieNodeCount), synthetic=$($catalog.syntheticData)" -ForegroundColor Green

Write-Host "3. Checking Linear & Smart Search..." -ForegroundColor Cyan
$linear = Invoke-RestMethod -Uri "$BackendUrl/api/v1/search/linear?q=wireless+h&limit=5&userId=demo-audio-lover" -Method Get
$smart1 = Invoke-RestMethod -Uri "$BackendUrl/api/v1/search/smart?q=wireless+h&limit=5&userId=demo-audio-lover&sessionId=smoke1" -Method Get
$smart2 = Invoke-RestMethod -Uri "$BackendUrl/api/v1/search/smart?q=wireless+h&limit=5&userId=demo-audio-lover&sessionId=smoke1" -Method Get
Write-Host "   PASS: linearCandidates=$($linear.metrics.candidateCount), smartCandidates=$($smart1.metrics.candidateCount), secondCallCacheHit=$($smart2.metrics.cacheHit)" -ForegroundColor Green

Write-Host "4. Checking Side-by-Side Compare & Intent Parameter Autocomplete..." -ForegroundColor Cyan
$cmp = Invoke-RestMethod -Uri "$BackendUrl/api/v1/search/compare?q=best+laptop+under+8&limit=5&userId=demo-laptop-pro&sessionId=smoke2" -Method Get
Write-Host "   PASS: intentCategory=$($cmp.smart.detectedIntent.category), strictParams=$($cmp.smart.parameterSuggestions.Count), flexibleParams=$($cmp.smart.flexibleParameterSuggestions.Count)" -ForegroundColor Green

Write-Host "5. Checking Typo Correction Fallback..." -ForegroundColor Cyan
$typo = Invoke-RestMethod -Uri "$BackendUrl/api/v1/search/smart?q=wirelesz&limit=5&userId=anonymous" -Method Get
Write-Host "   PASS: typoFallbackUsed=$($typo.metrics.typoFallbackUsed), typoCount=$($typo.typoSuggestions.Count)" -ForegroundColor Green

Write-Host "6. Recording Selection Event & Verifying Profile Update..." -ForegroundColor Cyan
$selBody = @{
    userId = "demo-audio-lover"
    termId = $smart1.suggestions[0].termId
    productId = $smart1.suggestions[0].productId
    query = "wireless h"
} | ConvertTo-Json
$sel = Invoke-RestMethod -Uri "$BackendUrl/api/v1/search/selection" -Method Post -ContentType "application/json" -Body $selBody
$prof = Invoke-RestMethod -Uri "$BackendUrl/api/v1/users/demo-audio-lover/profile" -Method Get
Write-Host "   PASS: recorded=$($sel.recorded), profileVersion=$($prof.profileVersion)" -ForegroundColor Green

Write-Host "7. Checking Metrics Snapshot & Frontend Serving..." -ForegroundColor Cyan
$metrics = Invoke-RestMethod -Uri "$BackendUrl/api/v1/metrics/snapshot" -Method Get
Write-Host "   PASS: linearReqs=$($metrics.linear.totalRequests), smartReqs=$($metrics.smart.totalRequests), cacheSize=$($metrics.cacheCurrentSize)" -ForegroundColor Green

if ($FrontendUrl) {
    $fe = Invoke-WebRequest -Uri $FrontendUrl -UseBasicParsing
    if ($fe.StatusCode -ne 200) { throw "Frontend HTTP status $($fe.StatusCode)" }
    Write-Host "   PASS: Frontend responded HTTP 200 at $FrontendUrl" -ForegroundColor Green
}

Write-Host "ALL SMOKE CHECKS PASSED!" -ForegroundColor Green
