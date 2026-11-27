@echo off
rem Extra: balanceamento automatico do gRPC. Uso: 4-cliente-automatico.bat [quantidade]
title Cliente automatico (round_robin do gRPC)
set N=%1
if "%N%"=="" set N=6
call "%~dp0rodar.bat" cineticket.client.AutoBalancedClient localhost:50050 %N%
