# Zombie AI Vision Server v2.0

## Run locally

```bash
cd server
python -m venv .venv
. .venv/bin/activate   # Windows: .venv\\Scripts\\activate
pip install -r requirements.txt
export OPENAI_API_KEY='...'
export OPENAI_MODEL='your-vision-capable-model'
uvicorn main:app --host 0.0.0.0 --port 8000
```

Use a public HTTPS deployment for the Android app. Do not expose a plain HTTP server to the internet. The Android client intentionally accepts HTTPS URLs only.

## Endpoints

- `GET /health`: service and configuration check.
- `POST /analyze/frames`: accepts one live frame or up to eight sampled video frames as base64 JPEGs.
- `POST /memory/feedback`: records whether an analysis was useful; this is feedback logging, not model fine-tuning.
- `GET /memory/summary`: counts saved analyses and feedback.

The server stores structured analysis records in SQLite. It does not store the uploaded image bytes. Configure a model that supports image input in your API account. The API key stays on the server.

## Request shape

```json
{
  "source": "live",
  "frames": [{"index": 0, "image_base64": "BASE64_JPEG"}]
}
```

This v2 release performs visual recognition and proposes decisions. It does not send taps or control the game. Validate suggestions manually and use only permitted practice environments.
