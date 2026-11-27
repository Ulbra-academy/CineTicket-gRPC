@echo off
rem Uso interno: rodar.bat <classe principal> [argumentos]
call "%~dp0ambiente.bat"
cd /d "%~dp0.."
set /p CP=<target\classpath.txt
chcp 65001 >nul
java -Dstdout.encoding=UTF-8 -cp "target\classes;%CP%" %*
