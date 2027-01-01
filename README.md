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

5. **내장 한글(두벌식)/영문/특수문자 가상 키보드**
   - Fire TV 기본 키보드에 한글이 없어도, **홈 검색창·상단 주소창·웹페이지 내 검색창/입력란(`input`, `textarea`, `contenteditable`)**을 리모컨 `OK`로 누르면 내장 한글 키보드가 자동으로 열립니다.
   - 상단 도구창(`[메뉴] → [한글 키보드]`)에서도 언제든 수동으로 열 수 있습니다.
   - **표준 두벌식 한글 조합**(쌍자음·복합모음·겹받침·도깨비불·자모 단위 삭제) 및 리모컨 단축키(`[⏪]` 지우기, `[⏯]` 한/영 전환, `[⏩]` 띄어쓰기, `[≡]` 쌍자음/대문자, `[↩]` 닫기)를 지원합니다.

6. **동영상 페이지 외부 강제이동·팝업 차단 (Redirect Guard)**
   - 영상 재생·클릭 시 광고나 스크립트가 `window.open`, `target="_blank"`, `location.href`, 투명 오버레이, `intent://` 등으로 다른 사이트로 강제 이동시키려 할 때 이를 차단하고 현재 동영상 페이지에 머뭅니다.
   - 기본으로 켜져 있으며, 상단 도구창(`[메뉴] → [이탈차단]`)에서 켜고 끌 수 있고 `[차단 필터 관리]`에서 특정 사이트를 **외부이동 완전잠금**으로 지정할 수도 있습니다.

7. **광고 차단 & 사용자 필터 내보내기 / 불러오기**
   - `[메뉴] → [차단 필터 관리] → [내보내기 / 불러오기]`에서 광고 차단 설정, 사용자 차단 도메인, 요소 선택 CSS 규칙, 광고 허용 사이트, 외부이동 완전잠금 사이트를 JSON(`Download/firetv_browser_filters.json`)으로 백업하고 복원할 수 있습니다.
   - 파일 내보내기 시 클립보드에도 자동 복사되며, **파일 불러오기(병합/덮어쓰기)**, **JSON 텍스트/클립보드 붙여넣기**, **다른 파일 선택(지원 기기)**을 모두 지원합니다.

8. **GitHub Release 기반 앱 내 수동 업데이트**
   - 홈 화면의 **`[업데이트 확인]`** 또는 상단 도구창의 **`[메뉴] → [업데이트]`**에서 GitHub 최신 릴리스(`version.json` / `firetv-browser.apk`)를 확인하고 앱 내에서 바로 다운로드·설치할 수 있습니다.
   - `v1.3.0`부터 고정 디버그 서명 키(`app/debug.keystore`)가 적용되어, `v1.3.0`을 한 번 설치한 뒤부터는 기존 앱을 삭제하지 않고 북마크·필터·VPN 설정을 유지한 채 덮어쓰기 업데이트가 가능합니다.
   - *(저장소가 Public이면 별도 설정 없이 바로 동작하며, Private 저장소일 경우 업데이트 화면에서 GitHub 토큰(PAT)을 한 번 저장하면 동일하게 앱 내 업데이트를 사용할 수 있습니다.)*

---

## APK 빌드 및 Fire TV 설치 방법

> `main` 브랜치에 푸시되거나 GitHub Actions에서 워크플로우를 실행하면 자동으로 테스트·빌드 후 **`latest` Release**에 `firetv-browser.apk`와 `version.json`이 함께 배포됩니다.

### 방법 A: 앱 내에서 바로 수동 업데이트 (`v1.3.0` 이상)
1. 홈 화면의 **`[업데이트 확인]`** 또는 **`[메뉴] → [업데이트]`**를 누릅니다.
2. 새 버전이 감지되면 **`[다운로드 및 설치]`**를 눌러 바로 덮어쓰기 업데이트합니다.
   - 처음 1회 `알 수 없는 앱 설치` 권한 허용 안내가 뜨면 Fire TV 설정에서 이 앱을 허용해 주세요.

### 방법 B: Fire TV에서 바로 설치 (GitHub Release + Downloader 앱)
1. **저장소가 Public인 경우** (PC 없이 바로 설치 가능):
   - Fire TV Stick에 **Downloader** 앱을 설치하고, 개발자 옵션에서 `알 수 없는 출처 앱 설치`를 허용합니다.
   - Downloader 주소창에 아래 고정 URL을 입력하면 최신 APK가 바로 다운로드되어 설치됩니다:
     ```
     https://github.com/kts-ag/firetv-browser/releases/download/latest/firetv-browser.apk
     ```
2. **저장소가 Private인 경우**:
   - Downloader 앱은 GitHub 로그인이 되지 않아 Private Release에 직접 접근할 수 없습니다.
   - 스마트폰/PC에서 GitHub 로그인 후 저장소의 **Releases → `latest` → `firetv-browser.apk`**를 다운로드한 뒤,
     - **스마트폰**: *Send Files to TV* 또는 *Easy Fire Tools* 앱으로 Fire TV에 전송해 설치하거나,
     - **PC**: 아래 ADB 명령으로 설치하세요.

### 방법 C: PC에서 ADB로 설치
```bash
adb connect <FireTV_IP>:5555
adb install -r firetv-browser.apk
```
*(참고: `v1.2.0` 이하 구버전에서 `v1.3.0`으로 처음 올릴 때만 서명 키 변경으로 인해 기존 앱 삭제 후 설치가 필요하며, `v1.3.0` 이후부터는 삭제 없이 덮어쓰기 업데이트가 가능합니다.)*

### 방법 D: Android Studio로 로컬 빌드
1. **Android Studio**에서 `firetv-browser` 폴더를 엽니다.
2. Gradle 동기화 완료 후 상단 메뉴 **Build → Build Bundle(s) / APK(s) → Build APK(s)**를 실행합니다.
3. 생성된 `app/build/outputs/apk/debug/app-debug.apk`를 Fire TV Stick에 `adb install app-debug.apk`로 설치합니다.
