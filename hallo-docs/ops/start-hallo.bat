rem @echo off

title hallo-service

color 3E

set hallodir="D:\WEB-site\Hallo"
SET JAVA=C:\Program Files\Java\jdk-17.0.2\bin\java.exe
SET hallo_VER=run
SET hallo_LIB=%hallodir%\prog\lib
SET hallo_JAR=%hallodir%\prog\hallo-%hallo_VER%.jar
SET hallo_CFG=%hallodir%\prog\hallo-%hallo_VER%.yml

"%JAVA%" -Dloader.path="%hallo_LIB%" -jar "%hallo_JAR%" --spring.config.location="%hallo_CFG%"

echo "%JAVA%" -Dloader.path="%hallo_LIB%" -jar "%hallo_JAR%" --spring.config.location="%hallo_CFG%"

echo .
echo ------------ 正在启动Hallo chat系统 --------------
echo .


:: 3秒后启动完成
ping 127.0.0.1 -n 3
echo .
echo ------------ 社内系统启动成功 --------------
echo .
echo .
echo   社内系统内网地址：
echo   http://172.24.8.205:8013
echo   http://58.221.27.146:xxx
