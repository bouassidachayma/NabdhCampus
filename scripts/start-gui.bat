@echo off
rem Starts the graphical client. Arguments: [serverHost] [yourName]
cd /d "%~dp0..\client-gui"
call mvn -q exec:java -Dexec.args="%*"
