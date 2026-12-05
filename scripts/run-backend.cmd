@echo off
rem Starts PostgreSQL (if needed) and runs the Spring Boot backend on port 8080.
rem Uses the project-local JDK 21 path and the project-local Maven, so nothing
rem has to be on PATH. Edit JDK_HOME below if your JDK lives elsewhere.
setlocal
set "ROOT=%~dp0.."
set "JDK_HOME=C:\Program Files\Java\jdk-21.0.11"
set "MVN=%ROOT%\.tools\apache-maven-3.9.9\bin\mvn.cmd"

if not exist "%JDK_HOME%\bin\java.exe" (
  echo [ERROR] JDK 21 not found at "%JDK_HOME%"
  echo         Edit scripts\run-backend.cmd and set JDK_HOME to your JDK 21 folder.
  exit /b 1
)
if not exist "%MVN%" (
  echo [ERROR] Maven not found at "%MVN%"
  echo         See docs\SETUP.md section 1.
  exit /b 1
)

set "JAVA_HOME=%JDK_HOME%"
set "PATH=%JAVA_HOME%\bin;%PATH%"

call "%ROOT%\scripts\start-db.cmd"
if errorlevel 1 exit /b 1

echo.
echo Starting backend on http://127.0.0.1:8080  (health: /api/health)
echo Press Ctrl+C to stop.
echo.
cd /d "%ROOT%\backend"
call "%MVN%" -B spring-boot:run
exit /b %errorlevel%
