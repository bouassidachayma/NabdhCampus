@echo off
rem Builds the project and starts the server. Optional argument: campus time, default MONDAY_09:30
cd /d "%~dp0.."
call mvn -q -DskipTests install || exit /b 1
cd server
if "%1"=="" (call mvn -q exec:java -Dnabdh.demoTime=MONDAY_09:30) else (call mvn -q exec:java -Dnabdh.demoTime=%1)
