#!/usr/bin/env bash
# Environnement jetable de la recette : copie du projet, MySQL 8.4, Mailpit et démonstrations isolées.
# Rien ici ne touche l'application, les bases ou les conteneurs de travail. Aucun fichier .env n'est lu.
#
#   bash environnement.sh preparer       copie + MySQL (3407) + Mailpit (8035), secrets aléatoires
#   bash environnement.sh synchroniser   recopie l'arbre de travail après une correction
#   bash environnement.sh demo N         base recette_N_demo neuve, API 8195+N, interface 5295+N (N = 1 à 3)
#   bash environnement.sh arreter N      arrête la démonstration N
#   bash environnement.sh nettoyer       arrête et supprime uniquement ce que ce script a créé
set -euo pipefail

RACINE="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
R="${STAGEENSA_RECETTE_DIR:-/tmp/stageensa-recette}"
COPIE="$R/copie"
DB=stageensa-recette-db
MAIL=stageensa-recette-mail

erreur() { echo "ERREUR : $*" >&2; exit 1; }
port_libre() { ! netstat -ano | grep LISTENING | grep -q ":$1 "; }

synchroniser() {
  if [ ! -d "$COPIE/.git" ]; then
    git clone -q -c core.autocrlf=input "$RACINE" "$COPIE"
  fi
  # Spotless et le contrat comparent à origin/main : reprendre la vraie référence, pas la branche locale main.
  git -C "$COPIE" fetch -q origin +refs/remotes/origin/main:refs/remotes/origin/main
  (cd "$RACINE" && git ls-files -coz --exclude-standard | while IFS= read -r -d '' f; do
    if [ -f "$f" ] && [ "$f" != compte.txt ]; then printf '%s\0' "$f"; fi
  done) | sort -zu > "$R/fichiers"
  (cd "$COPIE" && git ls-files -coz --exclude-standard | sort -zu | comm -z -23 - "$R/fichiers" | xargs -0 -r rm -f --)
  tar -C "$RACINE" --null -T "$R/fichiers" -cf - | tar -C "$COPIE" -xf -
  # Fins de ligne LF comme dans la CI : le poste mélange LF et CRLF, ce que Spotless refuse.
  git -C "$COPIE" add -A 2> /dev/null
  (cd "$COPIE" && git ls-files -z | xargs -0 rm -f -- && git checkout-index -a -f)
  echo "Copie à jour : $COPIE ($(tr -cd '\0' < "$R/fichiers" | wc -c) fichiers)"
}

preparer() {
  [ ! -e "$R/env.sh" ] || erreur "un environnement existe déjà dans $R. Lancer d'abord : nettoyer"
  for p in 3407 1035 8035; do port_libre "$p" || erreur "port $p occupé"; done
  mkdir -p "$R/journaux" "$R/preuves"
  MYSQL_PASSWORD="$(openssl rand -hex 24)"
  MYSQL_ROOT_PASSWORD="$(openssl rand -hex 24)"
  export MYSQL_PASSWORD MYSQL_ROOT_PASSWORD
  cat > "$R/env.sh" <<EOF
export STAGEENSA_DB_HOST=127.0.0.1 STAGEENSA_DB_PORT=3407 STAGEENSA_DB_USER=recette STAGEENSA_DB_PASSWORD=$MYSQL_PASSWORD
export STAGEENSA_TEST_DB_PORT=3407 STAGEENSA_TEST_DB_NAME=recette_test STAGEENSA_TEST_DB_USER=recette STAGEENSA_TEST_DB_PASSWORD=$MYSQL_PASSWORD
export STAGEENSA_SMTP_HOST=127.0.0.1 STAGEENSA_SMTP_PORT=1035 STAGEENSA_MAILPIT_API=http://127.0.0.1:8035
export STAGEENSA_MAIL_KEY=$(openssl rand -base64 32) STAGEENSA_DEMO_PASSWORD=$(openssl rand -hex 24)
export STAGEENSA_BROWSER=chrome
EOF
  docker run -d --name "$DB" -p 127.0.0.1:3407:3306 -e MYSQL_DATABASE=recette_test -e MYSQL_USER=recette \
    -e MYSQL_PASSWORD -e MYSQL_ROOT_PASSWORD mysql:8.4 --transaction-isolation=READ-COMMITTED \
    --default-time-zone=+00:00 --max-allowed-packet=64M --innodb-flush-log-at-trx-commit=2 > /dev/null
  docker run -d --name "$MAIL-0" -p 127.0.0.1:1035:1025 -p 127.0.0.1:8035:8025 axllent/mailpit:latest > /dev/null
  synchroniser
  for _ in {1..60}; do
    # shellcheck disable=SC2016
    if docker exec "$DB" sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -h127.0.0.1 -urecette -e "SELECT 1" recette_test' > /dev/null 2>&1; then
      echo "MySQL et Mailpit prêts. Variables : source $R/env.sh"; return
    fi
    sleep 1
  done
  erreur "MySQL ne répond pas : docker logs $DB"
}

arreter() {
  for f in "$R/api-$1.pid" "$R/web-$1.pid"; do
    if [ -f "$f" ]; then kill "$(cat "$f")" 2> /dev/null || true; rm -f "$f"; fi
  done
  docker rm -f "$MAIL-$1" > /dev/null 2>&1 || true
}

demo() {
  local n="$1" api=$((8195 + $1)) web=$((5295 + $1)) journal="$R/journaux/api-$1.log" dossier
  [[ "$n" =~ ^[1-3]$ ]] || erreur "N doit valoir 1, 2 ou 3"
  [ -f "$COPIE/backend/target/stageensa-1.0.0.jar" ] || erreur "compiler d'abord le backend"
  [ -f "$COPIE/frontend/dist/index.html" ] || erreur "compiler d'abord l'interface (npm run build)"
  arreter "$n"
  for p in "$api" "$web" $((1035 + n)) $((8035 + n)); do
    for _ in {1..10}; do if port_libre "$p"; then break; fi; sleep 1; done
    port_libre "$p" || erreur "port $p occupé"
  done
  # Jar et interface compilée propres à chaque démonstration : un « clean verify » ou un build peut tourner en même temps.
  cp "$COPIE/backend/target/stageensa-1.0.0.jar" "$R/stageensa-$n.jar"
  rm -rf "$R/web-$n" && cp -r "$COPIE/frontend/dist" "$R/web-$n"
  # shellcheck disable=SC1091
  source "$R/env.sh"
  docker run -d --name "$MAIL-$n" -p "127.0.0.1:$((1035 + n)):1025" -p "127.0.0.1:$((8035 + n)):8025" axllent/mailpit:latest > /dev/null
  docker exec -e BASE="recette_${n}_demo" "$DB" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -e "
    DROP DATABASE IF EXISTS $BASE; CREATE DATABASE $BASE CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
    GRANT ALL PRIVILEGES ON $BASE.* TO recette@\"%\";"'
  export STAGEENSA_DB_NAME="recette_${n}_demo" STAGEENSA_HTTP_PORT="$api" STAGEENSA_SMTP_PORT=$((1035 + n))
  export STAGEENSA_API="http://127.0.0.1:$api" STAGEENSA_APP_URL="http://127.0.0.1:$web"
  export SPRING_PROFILES_ACTIVE=demo STAGEENSA_DEMO_SEED=true
  cd "$COPIE/backend"
  nohup java -jar "$R/stageensa-$n.jar" > "$journal" 2>&1 < /dev/null &
  echo $! > "$R/api-$n.pid"
  # Dossier de cache distinct : Vite n'accepte qu'un serveur par cache.
  dossier="$(cygpath -m "$R" 2> /dev/null || echo "$R")"
  cat > "$R/web-$n.config.mjs" <<EOF
export default {
  root: '$dossier/copie/frontend', cacheDir: '$dossier/web-$n-cache', build: { outDir: '$dossier/web-$n' },
  preview: { host: '127.0.0.1', port: $web, strictPort: true, proxy: { '/api': { target: 'http://127.0.0.1:$api' } } },
};
EOF
  cd "$COPIE/frontend"
  nohup node node_modules/vite/bin/vite.js preview --config "$R/web-$n.config.mjs" > "$R/journaux/web-$n.log" 2>&1 < /dev/null &
  echo $! > "$R/web-$n.pid"
  for _ in {1..120}; do
    kill -0 "$(cat "$R/api-$n.pid")" 2> /dev/null || erreur "l'API $n s'est arrêtée : $journal"
    kill -0 "$(cat "$R/web-$n.pid")" 2> /dev/null || erreur "l'interface $n s'est arrêtée : $R/journaux/web-$n.log"
    if grep -q 'Démo : base' "$journal" && curl -fsS -m 3 "http://127.0.0.1:$web/api/v1/session/csrf" -o /dev/null 2> /dev/null; then
      cat > "$R/demo-$n.sh" <<EOF
source "$R/env.sh"
export STAGEENSA_API=http://127.0.0.1:$api STAGEENSA_E2E_URL=http://127.0.0.1:$web STAGEENSA_MAILPIT_API=http://127.0.0.1:$((8035 + n))
EOF
      echo "Démonstration $n prête : http://127.0.0.1:$web. Variables : source $R/demo-$n.sh"; return
    fi
    sleep 1
  done
  erreur "la démonstration $n n'est pas prête : $journal"
}

nettoyer() {
  for n in 1 2 3; do arreter "$n"; done
  docker rm -f -v "$DB" "$MAIL-0" > /dev/null 2>&1 || true
  for _ in {1..5}; do
    if rm -rf "$COPIE" "$R"/env.sh "$R"/demo-*.sh "$R"/stageensa-*.jar "$R"/web-* "$R"/fichiers 2> /dev/null; then break; fi
    sleep 1
  done
  echo "Environnement retiré. Journaux et preuves conservés dans $R."
}

case "${1:-}" in
  preparer | synchroniser | nettoyer) "$1" ;;
  demo | arreter) [[ "${2:-}" =~ ^[1-3]$ ]] || erreur "préciser 1, 2 ou 3"; "$1" "$2" ;;
  *) erreur "usage : preparer | synchroniser | demo N | arreter N | nettoyer" ;;
esac
