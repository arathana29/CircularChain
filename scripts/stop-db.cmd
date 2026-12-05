@echo off
rem Stops the project-local PostgreSQL cluster in .pgdata.
setlocal
set "ROOT=%~dp0.."

set "PGCTL=C:\Program Files\PostgreSQL\17\bin\pg_ctl.exe"
if not exist "%PGCTL%" set "PGCTL=pg_ctl"

"%PGCTL%" status -D "%ROOT%\.pgdata" >nul 2>&1
if not %errorlevel%==0 (
  echo PostgreSQL is not running.
  exit /b 0
)

"%PGCTL%" -D "%ROOT%\.pgdata" -m fast -w stop
exit /b %errorlevel%
