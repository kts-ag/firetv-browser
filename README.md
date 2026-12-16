# FireTV AdBlock Browser

Amazon Fire TV Stick 리모컨으로 조작할 수 있는 광고/트래커 차단 및 **요소 직접 선택 차단(Element Picker)** 내장 TV 브라우저(Android 프로젝트)입니다.

## 주요 기능

1. **Fire TV 리모컨 최적화 조작**
   - **방향키(D-Pad)**: 화면 위 가상 마우스 커서 이동 (길게 누르면 가속, 화면 상·하단 끝 도달 시 자동 스크롤)
   - **가운데(OK)**: 커서 위치 클릭 (요소 선택 모드에서는 광고 영역 선택)
   - **메뉴(≡)**: 상단 도구창(주소창, 북마크, 선택 차단, 필터 관리, PC/모바일 전환) 열기/닫기
   - **재생/일시정지(⏯)**: 커서 모드 ↔ 페이지 스크롤 모드 전환
   - **되감기(⏪) / 빨리감기(⏩)**: 뒤로 / 앞으로 이동
   - **뒤로가기(↩)**: 선택 모드/메뉴 닫기 → 이전 페이지 → 홈 화면

2. **내장 광고/트래커 차단 (uBlock 스타일)**
   - 글로벌·국내 주요 광고/트래커 도메인 목록(`app/src/main/assets/adblock_hosts.txt`) 기반 네트워크 요청 차단
   - 일반 광고 컨테이너 CSS 숨김 필터 자동 주입 (`MutationObserver` 포함)

3. **광고 직접 선택 차단 (Element Picker)**
   - 웹페이지에서 `[메뉴] → [광고 직접 선택 차단]` 선택
   - 원치 않는 광고 배너·팝업 위에 커서를 올리고 `OK`를 누르면:
     - **이 요소만 숨기기** (정밀 CSS 선택자)
     - **비슷한 광고 모두 차단** (클래스/패턴 선택자)
     - **상위 박스로 넓히기** (바깥 래퍼 컨테이너까지 확장 선택)
     - **도메인 차단** (`iframe` 외부 광고일 때 도메인 자체 차단)
   - 저장된 규칙은 사이트별로 영구 보관되며, `[차단 필터 관리]`에서 언제든 삭제하거나 특정 사이트만 광고 허용(화이트리스트)할 수 있습니다.

4. **Windscribe VPN 국가 서버 선택 (`ProxyController` + 내장 SOCKS5/HTTP 릴레이)**
   - 브라우저 상단 도구창 또는 홈 화면의 **`[VPN]`** 버튼을 눌러 Windscribe 서버 정보를 등록하고 원하는 국가를 선택해 전환할 수 있습니다.
   - Windscribe 웹사이트 **Account → Config Generator → SOCKS5**에서 확인한 국가별 호스트(예: `us-east.whiskergalaxy.com`, `jp.whiskergalaxy.com`), 포트(`1080`), 전용 Username/Password를 입력하면 됩니다.
   - **[여러 국가 일괄등록]** 기능으로 `국가명 | 호스트 | 포트` 형식의 여러 국가 서버를 한 번에 추가하고, `[연결 테스트]`로 인증·접속 여부를 바로 확인할 수 있습니다.
   - *(참고: `.ovpn`/`.conf` OpenVPN·WireGuard 파일 기반 시스템 전체 VPN은 공식 Windscribe/WireGuard 앱에서 사용하며, 본 브라우저 내장 기능은 브라우저 전용 SOCKS5/HTTP 프록시 터널로 동작합니다.)*

---

## APK 빌드 방법

> 현재 PC에 Android Studio/SDK가 설치되어 있지 않다면 **방법 A(GitHub Actions)**가 가장 간편합니다.

### 방법 A: GitHub Actions로 클라우드에서 APK 자동 빌드 (권장)
1. GitHub에 새 저장소(`main` 브랜치)를 만들고 `firetv-browser` 폴더 내용을 업로드합니다.
   - **주의**: 웹 브라우저에서 드래그 앤 드롭으로 올릴 때는 숨김 폴더(`.github`)가 빠질 수 있으니, **Git / GitHub Desktop**으로 푸시하거나 GitHub 웹에서 `.github/workflows/build-apk.yml` 파일이 정상 포함되었는지 꼭 확인하세요.
2. 저장소의 **Actions** 탭으로 이동하면 `Build FireTV Browser APK` 워크플로우가 자동 실행됩니다(필요 시 **Run workflow** 버튼으로 수동 실행).
3. 빌드 완료 후 하단 **Artifacts**의 **`firetv-browser-debug-apk`**를 다운로드해 압축을 풀면 `app-debug.apk`를 얻을 수 있습니다.

### 방법 B: Android Studio로 로컬 빌드
1. **Android Studio**에서 `firetv-browser` 폴더를 엽니다.
2. Gradle 동기화 완료 후 상단 메뉴 **Build → Build Bundle(s) / APK(s) → Build APK(s)**를 실행합니다.
3. 생성된 `app/build/outputs/apk/debug/app-debug.apk`를 Fire TV Stick에 `adb install app-debug.apk`로 설치합니다.
