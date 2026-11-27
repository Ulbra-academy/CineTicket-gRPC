@echo off
rem Ajuste aqui o caminho do JDK 21, se for outro computador.
if "%JAVA_HOME%"=="" set "JAVA_HOME=%USERPROFILE%\tools\jdk-21.0.12.1+1"
set "PATH=%JAVA_HOME%\bin;%PATH%"
