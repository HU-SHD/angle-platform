@echo off
setlocal
cd /d "%~dp0"
if not exist "target\angle-platform.jar" (
  echo 尚未构建，请先运行: mvn clean package
  pause
  exit /b 1
)
java -Dfile.encoding=UTF-8 -jar "target\angle-platform.jar"
