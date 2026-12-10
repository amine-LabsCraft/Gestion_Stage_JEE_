#!/bin/bash
# REC-02 : p50/p95/max des listes principales sur la base de démonstration enrichie par rec02-volume.sql.
# Prérequis : backend en profil demo sur :8080 (sans relancer le seed), STAGEENSA_DEMO_PASSWORD dans l'environnement.
# 20 requêtes de préchauffage puis 200 mesures par liste. Données fictives uniquement.
set -u
B=${STAGEENSA_API:-http://127.0.0.1:8080/api/v1}
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
login() { local j="$TMP/$1"; curl -s -c "$j" -b "$j" "$B/session/csrf" >/dev/null
  local t; t=$(grep XSRF-TOKEN "$j" | awk '{print $7}')
  printf '{"email":"%s","password":"%s"}' "$2" "$STAGEENSA_DEMO_PASSWORD" | curl -s -o /dev/null -w "%{http_code} $1\n" \
    -c "$j" -b "$j" -H "X-XSRF-TOKEN: $t" -H "Content-Type: application/json" --data-binary @- "$B/session/login"; }
measure() { local j="$TMP/$1" url="$B$2" code
  code=$(curl -s -o /dev/null -w "%{http_code}" -b "$j" "$url")
  for _ in $(seq 1 20); do curl -s -o /dev/null -b "$j" "$url"; done
  for _ in $(seq 1 200); do curl -s -o /dev/null -w "%{time_total}\n" -b "$j" "$url"; done | sort -n |
    awk -v n="$2" -v c="$code" '{a[NR]=$1*1000} END{printf "%-56s HTTP %s  p50 %6.1f  p95 %6.1f  max %6.1f ms\n", n, c, a[int(NR*0.5)], a[int(NR*0.95)], a[NR]}'; }
login coord coord.info@stageensa.example; login atlas rh@atlas.stageensa.example; login etu perf.001@etu.stageensa.example
for u in /coordination/dashboard "/coordination/accounts?role=ETUDIANT" "/coordination/accounts?q=perf" /agreements /defenses \
         /coordination/audit /coordination/exports/students-without-internship /coordination/offers/pending; do measure coord "$u"; done
measure atlas /company/applications
for u in /catalog/offers /me/applications /me/dashboard; do measure etu "$u"; done
