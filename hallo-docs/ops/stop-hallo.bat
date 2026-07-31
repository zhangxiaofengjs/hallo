@echo off
:: ==========================================
:: 参数校验：检查是否传入了端口号
:: ==========================================
if "%~1"=="" (
    echo [ERROR] 缺少端口参数！
    echo 用法: %~nx0 ^<端口号^>
    echo 示例: %~nx0 8080
    exit /b 1
)

set PORT=%~1
echo [INFO] 正在查找占用端口 %PORT% 的进程...

:: ==========================================
:: 1. 通过端口查找 PID 
:: ==========================================
set PID=
for /f "tokens=5" %%a in ('netstat -ano ^| findstr ":%PORT%" ^| findstr "LISTENING"') do (
    set PID=%%a
)

:: ==========================================
:: 2. 判断是否找到了进程
:: ==========================================
if "%PID%"=="" (
    echo [WARN] 端口 %PORT% 未被占用，无需停止服务。
    exit /b 0
)

echo [INFO] 找到进程 PID: %PID%，正在尝试优雅停止...

:: ==========================================
:: 3. 尝试优雅停止 (触发 Spring Boot Graceful Shutdown)
:: ==========================================
taskkill /PID %PID% >nul 2>&1

:: ==========================================
:: 4. 等待进程退出 (最多等 30 秒，超时则强杀)
:: ==========================================
set COUNT=0
:wait_loop
tasklist /FI "PID eq %PID%" | findstr "%PID%" >nul 2>&1
if %errorlevel%==0 (
    set /a COUNT+=1
    if %COUNT% lss 30 (
        ping 127.0.0.1 -n 2 >nul
        goto wait_loop
    ) else (
        echo [WARN] 优雅停止超时，正在强制结束进程...
        taskkill /F /PID %PID% >nul 2>&1
    )
)

echo [OK] 端口 %PORT% 的服务已成功停止。