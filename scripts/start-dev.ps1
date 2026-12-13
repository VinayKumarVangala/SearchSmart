# SearchSmart — Local Dev Launcher (Windows PowerShell)
# Starts Spring Boot backend (port 8080) and Vite React frontend (port 5173)

Write-Host "Starting SearchSmart Backend (Java 21 + Spring Boot) on http://localhost:8080 ..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$PSScriptRoot\..\backend'; mvn spring-boot:run"

Write-Host "Starting SearchSmart Frontend (React + TypeScript + Vite) on http://localhost:5173 ..." -ForegroundColor Green
Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$PSScriptRoot\..\frontend'; npm run dev"
