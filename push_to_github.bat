@echo off
title Push NothingiOSLauncher v5 (Complete iOS 27 Suite) to GitHub
echo =========================================================
echo   Pushing NothingiOSLauncher v5 (Complete iOS 27 Suite)
echo =========================================================
if not exist ".git" (
    git init
    git branch -M main
    git remote add origin https://github.com/aumsampat/NothingiOSLauncher.git
)
git add -A
git commit -m "NothingiOSLauncher v5: Complete iOS 26/27 Suite (Liquid Glass, StandBy, Focus, App Lock, Ambient Music, EQ, Pro Camera)"
git push -u origin main --force
echo.
echo Done! Open GitHub Actions tab to download NothingiOSLauncher-v5-iOS27-Complete-apk.
pause
