# Manus 작업 지시 — Zombie AI v2.0

이 ZIP은 기존 ZombieAI v1.3 프로젝트를 기반으로 수정한 프로젝트입니다. 새 프로젝트로 다시 만들지 말고 이 소스 그대로 Android APK와 서버 프로젝트를 함께 유지하세요.

## Android APK

- `app/` 모듈을 기존 Kotlin + Jetpack Compose 구조로 유지합니다.
- 앱 버전은 2.0입니다.
- 화면 캡처 및 로컬 동영상 프레임 추출 기능을 유지합니다.
- `AiAnalysisClient.kt`가 HTTPS 서버의 `/analyze/frames`에 프레임을 전송합니다.
- 최근 실시간 프레임 1장 또는 로컬 영상에서 균등 추출한 최대 8장을 전송합니다.
- 분석 결과에서 역할, 맵, 화면 요소, 전략 제안을 표시합니다.
- `도움 됨` / `틀림` 피드백은 `/memory/feedback`으로 서버에 저장합니다.
- API 키를 Android 앱에 넣지 않습니다.
- 게임 터치 자동화, 접근성 자동 입력, 오버레이 입력 자동화는 추가하지 않습니다.
- 기존 패키지명 `com.zombieai.app`, applicationId, 데이터 저장 구조를 변경하지 않습니다.

## 서버

- `server/`의 FastAPI 프로젝트를 그대로 포함합니다.
- `GET /health`, `POST /analyze/frames`, `POST /memory/feedback`, `GET /memory/summary`를 유지합니다.
- OpenAI API 키와 모델명은 서버 환경 변수로만 받습니다.
- 이미지 입력은 Responses API의 `input_image`로 전송합니다.
- 원본 이미지 바이트는 SQLite에 저장하지 않습니다. 분석 결과와 사용자 평가만 기록합니다.
- 서버는 HTTPS로 배포해야 합니다.

## 빌드 및 검증

1. Android Studio에서 `settings.gradle.kts`가 있는 프로젝트 루트를 엽니다.
2. Gradle Sync 후 `:app:assembleDebug`를 실행합니다.
3. Kotlin 컴파일 오류가 있으면 기존 기능을 삭제하지 말고 수정합니다.
4. APK를 `app/build/outputs/apk/debug/app-debug.apk`에 생성합니다.
5. 서버는 `server/README.md` 지침으로 별도 실행합니다.
6. 앱의 AI 서버 주소 칸에 HTTPS 주소를 넣고 `/health`가 정상인 서버인지 확인한 뒤 테스트합니다.

## 정확한 기능 범위

v2.0은 시각 인식, 전략 제안, 분석 결과 평가 저장까지입니다. 사용자 피드백을 DB에 기록하지만 모델 가중치를 자동 학습하거나 스스로 게임을 플레이하는 단계는 아닙니다. 다음 버전에서 이 기록을 바탕으로 맵별 전략 메모리와 평가 루프를 추가할 수 있습니다. 자동 플레이는 허용된 개인 연습 환경에서만 별도 검토하며 온라인 대전 조작이나 부정행위 기능은 추가하지 않습니다.
