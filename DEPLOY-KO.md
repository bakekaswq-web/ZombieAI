# Zombie AI v2.0 — 서버 배포 안내

이 프로젝트에는 서버 코드와 Render 배포 설정(`render.yaml`)이 포함되어 있습니다.
**실제 HTTPS 주소는 배포가 성공한 뒤 Render가 발급합니다.** 아직 발급된 운영 주소는 없습니다.

## 1. GitHub에 올리기
1. ZIP을 PC에서 압축 해제합니다.
2. `ZombieAI` 폴더 안의 파일과 폴더 전체를 새 GitHub 저장소에 올립니다.
3. 저장소 최상위에 `render.yaml`과 `server/` 폴더가 있는지 확인합니다.

## 2. Render에서 배포
1. Render 계정에 로그인하고 New > Blueprint를 선택합니다.
2. 방금 올린 GitHub 저장소를 연결합니다.
3. `OPENAI_API_KEY`에는 서버에서 사용할 API 키를 입력합니다.
4. `OPENAI_MODEL`에는 API 계정에서 이미지 입력을 지원하는 모델명을 입력합니다.
5. Blueprint를 적용하고 배포가 완료될 때까지 기다립니다.

주의: 이 설정은 Render Starter 웹 서비스와 1GB 영구 디스크를 사용하므로 유료일 수 있습니다. 배포 전에 현재 요금과 무료 제공 여부를 확인하세요. API 사용료도 별도로 발생할 수 있습니다. 결제 설정은 보호자와 함께 확인하세요.

## 3. 주소 확인
Render 대시보드의 서비스 페이지에 표시되는 `https://...onrender.com` 주소가 서버 주소입니다.
브라우저에서 `https://...onrender.com/health`를 열어 다음과 비슷한 응답인지 확인합니다.

```json
{"ok":true,"service":"zombie-ai-vision","model_configured":true}
```

`model_configured`가 false이면 Render 서비스의 Environment에서 `OPENAI_API_KEY`와 `OPENAI_MODEL`을 확인한 뒤 재배포하세요.

## 4. 앱 연결
Zombie AI 앱의 `AI 서버 주소` 칸에는 `/health`를 붙이지 않은 기본 주소만 입력합니다.
예: `https://zombie-ai-vision.onrender.com`

## 보안과 비용
- API 키를 APK, GitHub 저장소, 채팅에 넣지 마세요. Render의 Environment 변수에만 저장합니다.
- 서버 주소가 공개되면 제3자가 분석 요청을 보낼 수 있습니다. 사용량과 API 비용을 확인하고, 공개 저장소에 비밀값을 올리지 마세요.
- 현재 서버에는 사용자별 로그인/접근 토큰이 아직 없습니다. 공개 배포 전에 인증 기능을 추가하는 것이 안전합니다.
- Render 서비스/영구 디스크 비용 및 AI API 비용은 별도일 수 있습니다.
- 이 버전은 화면 분석과 전략 제안용이며 게임을 자동 조작하지 않습니다.
