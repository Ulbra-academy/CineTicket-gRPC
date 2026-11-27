@echo off
rem Compila o projeto e grava o classpath das dependencias (rodar uma vez antes da demonstracao).
call "%~dp0ambiente.bat"
cd /d "%~dp0.."
call "%~dp0..\mvnw.cmd" -q -B compile dependency:build-classpath -Dmdep.outputFile=target\classpath.txt
echo Compilado.
