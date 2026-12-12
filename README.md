# Zombie AI v2.0

기존 v1.3 앱을 기반으로 한 화면 인식 및 전략 분석 연결 버전입니다.

- Android: Kotlin / Jetpack Compose
- Live screen capture: Android MediaProjection
- Local video frame extraction: MediaMetadataRetriever
- AI bridge: HTTPS JSON API
- Backend: FastAPI + OpenAI Responses API image input
- Memory: SQLite analysis and feedback log

See `MANUS-v2.0-INSTRUCTIONS.md` and `server/README.md` before building/deploying.

**Scope:** visual analysis and non-executing suggestions only. No automated game input is included.
