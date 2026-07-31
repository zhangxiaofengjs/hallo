@echo off
echo === 开始全栈自动化部署 ===

:: 1. 停止旧服务
echo [1/5] 正在停止旧服务...
call "D:\WEB-site\Hallo\prog\stop-hallo.bat" 8013

cd D:\WEB-site\commonprogs\nginx-1.28.3
"nginx.exe" -s stop

:: 2. 备份后端旧文件
echo [2/5] 正在备份后端文件...
xcopy /Y "D:\WEB-site\hallo\prog\hallo-run.jar" D:\WEB-site\hallo\prog\backup\hallo_%date:~0,4%%date:~5,2%%date:~8,2%.jar.bak

:: 3. 替换后端新文件 (注意：这里假设你的后端代码在 backend 文件夹下)
echo [3/5] 正在替换后端文件...
xcopy /Y D:\WEB-site\commonprogs\jenkins_workspace\hallo\src\hallo-be\target\hallo-*.jar D:\WEB-site\hallo\prog\hallo-run.jar

:: 4. 替换前端新文件 (假设前端打包产物在 dist 文件夹)
echo [4/5] 正在替换前端文件...
xcopy /E /Y D:\WEB-site\commonprogs\jenkins_workspace\hallo\src\hallo-fe\dist\* D:\WEB-site\hallo\prog\hallo\

:: 5. 启动新服务
echo [5/5] 正在启动新服务...
set BUILD_ID=dontKillMe
set JENKINS_NODE_COOKIE=dontKillMe

start "hallo-service" cmd /c "D:\WEB-site\hallo\prog\start-hallo.bat"

ping 127.0.0.1 -n 6 >nul

start "nginx-service" cmd /c "D:\WEB-site\commonprogs\nginx-1.28.3\start-nginx.bat"
ping 127.0.0.1 -n 6 >nul

echo === 全栈部署完成！ ===