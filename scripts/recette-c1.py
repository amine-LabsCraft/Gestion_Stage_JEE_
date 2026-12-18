"""Sonde Schemathesis 4.36.3, uniquement sur la démo jetable de RECETTE.md."""
import contextlib
import io
import os
import re
import sys
import tempfile
from pathlib import Path

import requests
from schemathesis.cli import schemathesis

BASE = "http://127.0.0.1:8089"
PATHS = (r"^/api/v1/(session/password/(check|forgot|set)|me/password|"
         r"company/members/\{id\}/invitation|coordination/teachers/\{id\}/invitation)$")
SCHEMA = Path(__file__).resolve().parents[1] / "docs" / "api" / "openapi.json"


def run():
    if (os.getenv("STAGEENSA_API") != BASE or os.getenv("STAGEENSA_DB_NAME") != "verif_lot0_demo"
            or os.getenv("STAGEENSA_E2E_WRITE") != "1"):
        sys.exit("Utiliser uniquement la démo jetable de la recette C1.")
    session = requests.Session()
    session.trust_env = False

    def call(method, path, **opts):
        response = session.request(method, BASE + "/api/v1/session/" + path, timeout=10,
                                   allow_redirects=False, **opts)
        if response.status_code != 200:
            sys.exit("Session de recette indisponible")

    call("GET", "csrf")
    call("POST", "login", headers={"X-XSRF-TOKEN": session.cookies["XSRF-TOKEN"]},
         json={"email": "coord.info@stageensa.example", "password": os.environ["STAGEENSA_DEMO_PASSWORD"]})
    call("GET", "csrf")
    # Garder les en-têtes en mémoire, hors arguments du processus et journaux.
    args = [
        "run", str(SCHEMA), "--url", BASE, "--include-path-regex", PATHS,
        "--mode", "positive", "--phases", "fuzzing", "--max-examples", "4",
        "--checks", "not_a_server_error", "--seed", "621", "--workers", "1",
        "--generation-database", "none",
        "-H", "X-XSRF-TOKEN:" + session.cookies["XSRF-TOKEN"],
        "-H", "Cookie:" + "; ".join(f"{k}={v}" for k, v in session.cookies.items()),
    ]
    output = io.StringIO()
    code = 1
    with tempfile.TemporaryDirectory() as tmp, contextlib.chdir(tmp):
        try:
            with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
                schemathesis.main(args=args, prog_name="st")
        except SystemExit as end:
            code = end.code
    summary = output.getvalue()
    for line in summary.splitlines():
        if re.search(r"\d+ selected / \d+ total|\d+ generated, \d+ passed|^=+ .+ in [\d.]+s =+$", line):
            print(line.strip())
        elif "⚠" in line:
            for label in ["Authentication failed", "Missing test data", "Schema validation mismatch"]:
                if label in line:
                    print(label)
    if "6 selected / 96 total" not in summary or "24 generated, 24 passed" not in summary:
        sys.exit("Nombre de cas ou d'opérations différent du contrat C1.")
    return code


if __name__ == "__main__":
    sys.exit(run())
