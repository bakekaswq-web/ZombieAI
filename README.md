# ZombieAI v3.0 — 오프라인 기본 전략 코치

## 이번 버전
- 외부 AI 서버 주소, API 키, 유료 서버 없이 기본 코칭 실행
- 실시간 화면 캡처 및 동영상 프레임 추출 기능 유지
- 선택한 역할(인간/좀비/공통)과 맵 정보를 바탕으로 규칙형 전략 조언 제공
- 기존 학습 자료의 기기 내 저장 기능 유지

## 중요한 제한
이 버전은 게임 화면의 캐릭터, 스위치, 맵 오브젝트를 인식하는 비전 AI 모델을 포함하지 않습니다. 프레임 파일의 기본 정보만 확인하고, 게임 규칙을 바탕으로 코칭 문구를 제공합니다. YouTube URL을 직접 내려받거나 자동 분석하지 않습니다. 영상 파일을 기기에서 직접 선택해야 프레임을 추출할 수 있습니다.

## 빌드
GitHub Actions에서 `./gradlew assembleDebug` 실행 후 `app/build/outputs/apk/debug/`의 APK 아티팩트를 받으세요.

이 앱은 게임을 자동 조작하지 않습니다.


## v3.1 additions
- Offline map strategy templates with an explicit "map unspecified" fallback.
- Local mistake logging and cumulative report from user-entered events.
- Android TextToSpeech read-aloud coach (offline voice availability depends on installed Korean TTS data).
- YouTube links remain references; for actual frame extraction, choose a video file available on the device. The app does not download YouTube videos.
- Automatic visual semantics (recognizing human/zombie/switch identities) are not implemented; current frame processing remains basic file/frame analysis and rule-based coaching.
- No cloud server, paid API, game control, anti-cheat bypass, or autonomous multiplayer play.
