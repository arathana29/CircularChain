@echo off
rem Runs the backend test suite (34 tests) against circularchain_test on port 5433.
setlocal
set "ROOT=%~dp0.."
set "JDK_HOME=C:\Program Files\Java\jdk-21.0.11"
set "MVN=%ROOT%\.tools\apache-maven-3.9.9\bin\mvn.cmd"

set "JAVA_HOME=%JDK_HOME%"
set "PATH=%JAVA_HOME%\bin;%PATH%"

call "%ROOT%\scripts\start-db.cmd"
if errorlevel 1 exit /b 1

cd /d "%ROOT%\backend"
call "%MVN%" -B test
exit /b %errorlevel%
