#!/bin/bash
# Crée les bases de test et de démonstration séparées et les accorde au compte applicatif dédié
# (exécuté une seule fois à l'initialisation du volume).
set -euo pipefail
TEST_DB="${STAGEENSA_TEST_DB_NAME:-stageensa_test}"
DEMO_DB="${STAGEENSA_DEMO_DB_NAME:-stageensa_demo}"
mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS \`${TEST_DB}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
GRANT ALL PRIVILEGES ON \`${TEST_DB}\`.* TO '${MYSQL_USER}'@'%';
CREATE DATABASE IF NOT EXISTS \`${DEMO_DB}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
GRANT ALL PRIVILEGES ON \`${DEMO_DB}\`.* TO '${MYSQL_USER}'@'%';
FLUSH PRIVILEGES;
SQL
