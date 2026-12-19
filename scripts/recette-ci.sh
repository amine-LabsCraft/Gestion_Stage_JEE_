#!/usr/bin/env bash
set -euo pipefail
export STAGEENSA_DB_PASSWORD="$(openssl rand -hex 32)"
export STAGEENSA_MYSQL_ROOT_PASSWORD="$(openssl rand -hex 32)"
export STAGEENSA_DEMO_PASSWORD="$(openssl rand -hex 24)"
export STAGEENSA_MAIL_KEY="$(openssl rand -base64 32)"
export STAGEENSA_DB_NAME=stageensa_ci_demo
export STAGEENSA_DB_PORT=3307 STAGEENSA_DEMO_SEED=true STAGEENSA_E2E_WRITE=1
export STAGEENSA_APP_URL=http://127.0.0.1:5173 STAGEENSA_E2E_URL=http://127.0.0.1:5173
export STAGEENSA_BROWSER=chrome
export STAGEENSA_CAPTURES=1
export STAGEENSA_CAPTURES_DIR="$RUNNER_TEMP/rapport"
export STAGEENSA_VISUAL_DIR="$RUNNER_TEMP/visuel"
docker compose -p stageensa-ci up -d --wait
trap 'docker compose -p stageensa-ci down -v' EXIT
(cd backend && bash mvnw -B -ntp spring-boot:run -Dspring-boot.run.profiles=demo) > "$RUNNER_TEMP/backend.log" 2>&1 &
app=$!
cd frontend
npm ci
npm run dev &
for i in {1..120}; do
  kill -0 "$app"
  if grep -q 'Démo : base' "$RUNNER_TEMP/backend.log" && curl -fsS http://127.0.0.1:5173/api/v1/session/csrf -o /dev/null; then break; fi
  sleep 2
done
grep -q 'Démo : base' "$RUNNER_TEMP/backend.log"
curl -fsS http://127.0.0.1:5173/api/v1/session/csrf -o /dev/null
npm run test:e2e -- --trace off
# Performance et sécurité web : mesurer la version compilée, pas le serveur de développement.
npm run build
npm run preview &
for _ in {1..30}; do
  if curl -fsS http://127.0.0.1:4173/api/v1/session/csrf -o /dev/null; then break; fi
  sleep 1
done
curl -fsS http://127.0.0.1:4173/api/v1/session/csrf -o /dev/null
npx --yes --package=@lhci/cli@0.18.0 lhci autorun --config=../lighthouserc.json
docker run --rm --network host ghcr.io/zaproxy/zaproxy:2.17.1 zap-baseline.py -t http://127.0.0.1:4173 -I
