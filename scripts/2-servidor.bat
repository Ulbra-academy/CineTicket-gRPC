@echo off
rem Uso: 2-servidor.bat <porta> [--redis localhost:6379]
rem Ex.: 2-servidor.bat 50051      2-servidor.bat 50052
if "%1"=="" (echo Uso: 2-servidor.bat porta [--redis host:porta] & exit /b 1)
title Servidor de cinema (%1)
call "%~dp0rodar.bat" cineticket.server.CinemaServer %*
