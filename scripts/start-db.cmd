@echo off
rem Starts the project-local PostgreSQL cluster in .pgdata on port 5433.
rem Safe to run repeatedly: it does nothing if the server is already up.
setlocal
set "ROOT=%~dp0.."

set "PGCTL=C:\Program Files\PostgreSQL\17\bin\pg_ctl.exe"
if not exist "%PGCTL%" set "PGCTL=pg_ctl"

if not exist "%ROOT%\.pgdata\PG_VERSION" (
  echo [ERROR] No database cluster found in .pgdata
  echo         See docs\SETUP.md section 2 to create the databases first.
  exit /b 1
)

"%PGCTL%" status -D "%ROOT%\.pgdata" >nul 2>&1
if %errorlevel%==0 (
  echo PostgreSQL is already running on port 5433.
  exit /b 0
)

echo Starting PostgreSQL on port 5433...
"%PGCTL%" -D "%ROOT%\.pgdata" -l "%ROOT%\.pgdata\server.log" -o "-p 5433 -c listen_addresses=127.0.0.1" -w start
if errorlevel 1 (
  echo [ERROR] PostgreSQL did not start. Last lines of .pgdata\server.log:
  powershell -NoProfile -Command "Get-Content '%ROOT%\.pgdata\server.log' -Tail 15"
  exit /b 1
)
echo PostgreSQL started.
exit /b 0
