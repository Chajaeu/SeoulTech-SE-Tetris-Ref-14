# Team14 Tetris — Windows 포터블 배포 (압축 해제 후 더블클릭)

**목표:** Windows 사용자에게 ZIP 한 파일을 전달하면, Java/Gradle 설치 없이 압축 해제 후 `Team14Tetris.exe`를 더블클릭해 실행할 수 있게 한다.

**변경 범위:** 이 패치는 배포 스크립트·Windows 아이콘·GitHub Actions·안내 문서만 추가한다. `Game.java`·UI·Infra·`build.gradle`·기존 `scripts/package-macos.sh`를 바꾸지 않는다. 따라서 기존 macOS `.app` 배포는 그대로 유지된다.

## A. Mac에서 GitHub Actions로 ZIP 만들기 (추천)

1. 패치를 최신 `main`에서 파생된 `feature/windows-portable` 브랜치에 적용하고 GitHub로 Push한다.
2. Actions의 **Windows portable Tetris (double-click)** 작업이 Windows 머신에서 시작된다. (브랜치 Push 시 자동 실행.)
3. 작업이 녹색 **Success**가 되면 실행 기록 맨 아래 **Artifacts**의 **`Team14Tetris-Windows-DoubleClick`**을 다운로드한다.
4. GitHub가 내려주는 ZIP **그 자체가 Windows 사용자에게 보낼 파일**이다. 수신자는 **한 번 압축 해제 → `Team14Tetris.exe` 더블클릭**하면 된다. 압축 해제 위치에 `app/`, `runtime/` 폴더가 함께 있어야 한다.
5. 배포 브랜치 PR을 `main`에 병합해도 Actions에서 `main` 기준 최신 게임 코드를 다시 빌드할 수 있다. (수동 `Run workflow`는 워크플로가 기본 브랜치에 있어야 사용 가능.)

## B. Windows 컴퓨터에서 직접 ZIP 빌드

Windows 11 x64, JDK 21 설치 후 프로젝트 루트에서:

```powershell
.\scripts\package-windows.bat
```

완료 시 `build\dist\Team14Tetris-Windows-x64.zip` 생성. 이것을 팀원에게 전달하면 된다. 만드는 컴퓨터에는 JDK 21이 필요하지만 **받는 사람에게는 Java 설치가 필요 없다.**

## ZIP 압축 해제 후 내용

GitHub Actions에서 다운로드한 ZIP은 일반적으로 다음처럼 풀린다:

```
Team14Tetris.exe   <- 더블클릭
app/               <- 실행에 필요
runtime/           <- Java 21 포함
README-Windows.txt
```

Windows에서 직접 빌드해 `build/dist/Team14Tetris-Windows-x64.zip`을 사용한다면 ZIP 안에 `Team14Tetris/` 폴더가 한 단계 더 들어 있다.

**중요:** exe만 따로 복사하거나 app/runtime 폴더를 지우지 말 것.

## 테스트 범위와 주의

- Windows용 패키지는 Windows의 `jpackage --type app-image`로 생성한다. macOS에서 Windows exe를 직접 빌드하지 않는다.
- GitHub Actions의 초록색 Success는 **빌드 성공**을 뜻하며, 실제 Windows GUI 실행 성공을 증명하지는 않는다. 팀원 PC에서 `Team14Tetris.exe` 더블클릭해 테스트해야 한다.
- SmartScreen에서 서명되지 않은 앱이라는 경고가 표시될 수 있다. 다운로드 출처와 파일을 확인한 후 실행한다.
- P2P 서버 측 Windows 방화벽은 **개인 네트워크** TCP 허용이 필요할 수 있다. Windows/Mac 간 연결과 200ms 요구사항은 별도 검증해야 한다.
- 이상이 있다면 Windows 컴퓨터에서 `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\package-windows.ps1 -DebugConsole`로 디버깅용 콘솔 버전을 생성할 수 있다.
