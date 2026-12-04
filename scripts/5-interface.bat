@echo off
title Interface Swing (CineTicket)
rem Uso: 5-interface.bat [--redis localhost:6379]
call "%~dp0rodar.bat" cineticket.ui.CineTicketApp %*
