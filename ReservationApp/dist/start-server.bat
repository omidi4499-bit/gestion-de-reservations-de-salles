@echo off
cd /d "%~dp0"
echo Demarrage de ReservationServer sur le port 5000...
start "" javaw -jar "%~dp0ReservationServer.jar"
