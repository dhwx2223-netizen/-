# 통통 별게임 Android 송신 앱

이 프로젝트는 동생 갤럭시에 설치하는 Android 앱 소스입니다.

## 기능
- 앱 안에 현재 통통 별게임 Netlify 사이트 표시
- 50개 게임/화면 공유 안내를 스크롤해서 확인
- 화면 공유 안내에 별도로 체크한 뒤 시작
- Android 시스템 화면 공유 확인 창을 매 세션마다 표시
- Android 시스템에서 전체 화면을 선택하면 다른 앱 화면도 공유될 수 있음
- 진행 중 알림과 알림의 '공유 중지' 버튼 제공
- 화면 프레임을 Render 중계 서버로 JPEG/WebSocket 전송
- 원격 터치, 키 입력, 마이크, 카메라 제어 기능은 포함하지 않음

## 중요한 개인정보 안내
화면 공유를 시작하고 Android 시스템에서 전체 화면을 선택하면 다른 앱과 알림이 전송될 수 있습니다. 비밀번호, 인증번호, 개인 대화, 결제 화면 등 민감한 정보가 나오지 않도록 하고, 공유할 사람과 범위를 확인하세요. 게임은 화면 공유를 시작하지 않아도 플레이할 수 있습니다.

## 서버
현재 기본 서버 주소는:
https://tongtong-screen-relay.onrender.com

서버가 절전 상태면 첫 연결에 시간이 걸릴 수 있습니다.

## APK 빌드
이 저장소의 `.github/workflows/build-android-apk.yml` 워크플로가 GitHub Actions에서 Debug APK를 자동 빌드합니다.
1. GitHub 저장소의 Actions 탭을 엽니다.
2. 'Build Android sender APK' 실행 결과를 확인합니다.
3. 성공하면 Artifacts에서 `tongtong-star-game-debug-apk`를 다운로드합니다.
4. GitHub Actions 아티팩트는 ZIP으로 제공되며, 안에 `app-debug.apk`가 들어 있습니다.

이 APK는 테스트용 Debug APK입니다. 공식 앱스토어 배포용 서명 APK가 아닙니다.

## 수동 빌드
Android Studio에서 `android-sender` 폴더를 프로젝트로 열고 Gradle sync 후 Build > Build APK(s)를 선택합니다.
