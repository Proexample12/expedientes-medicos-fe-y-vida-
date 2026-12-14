@echo off
cd /d "%~dp0"
if not defined JAVA_HOME set "JAVA_HOME=%USERPROFILE%\.jdks\ms-21.0.11"
call "%~dp0mvnw.cmd" javafx:run
