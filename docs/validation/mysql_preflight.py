"""Exécute les preuves MySQL sur une instance jetable, sans port TCP publié."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from contextlib import ExitStack
from pathlib import Path
from queue import Queue
import subprocess
import sys
from tempfile import TemporaryDirectory, gettempdir
from threading import Thread
from time import monotonic, sleep
from uuid import uuid4


DATABASE = "stageensa_preflight"
CLIENT = ["mysql", "-uroot", f"--database={DATABASE}", "--default-character-set=utf8mb4"]
DONE = "__stageensa_statement_finished__"


def docker(*arguments, **options):
    return subprocess.run(
        ["docker", *arguments], text=True, encoding="utf-8", capture_output=True,
        timeout=options.pop("timeout", 15), **options,
    )


def check(condition, failure):
    if not condition:
        raise AssertionError(failure)


class Session:
    def __init__(self, client):
        self.lines = Queue()
        self.process = subprocess.Popen(
            [*client, "--batch", "--skip-column-names", "--unbuffered", "--force"],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            text=True, encoding="utf-8",
        )
        Thread(target=self.read_output, daemon=True).start()

    def read_output(self):
        for line in self.process.stdout:
            self.lines.put(line.rstrip("\r\n"))
        self.lines.put(None)

    def execute(self, sql, expect_error=None):
        self.process.stdin.write(f"{sql}\nSELECT '{DONE}';\n")
        self.process.stdin.flush()
        result = []
        deadline = monotonic() + 15
        while True:
            line = self.lines.get(timeout=max(0, deadline - monotonic()))
            if line == DONE:
                break
            check(line is not None, f"Session MySQL interrompue : {result}")
            result.append(line)
        errors = [line for line in result if line.startswith("ERROR ")]
        if expect_error is None:
            check(not errors, f"Erreur SQL inattendue : {errors}")
        else:
            code, marker = expect_error
            check(len(errors) == 1 and f"ERROR {code} " in errors[0] and marker in errors[0],
                  f"Erreur SQL attendue {code} ({marker}), obtenue : {errors}")
        return [line for line in result if line not in errors]

    def close(self):
        self.process.stdin.close()
        try:
            self.process.wait(timeout=3)
        except subprocess.TimeoutExpired:
            self.process.terminate()
            self.process.wait(timeout=5)


def schedule(defense, room, teachers, start, end):
    t1, t2, t3 = sorted(teachers)
    return f"CALL book_defense({defense}, {room}, {t1}, {t2}, {t3}, '{start}', '{end}');"


def assert_contention(observer, winner, waiter, accepted, rejected, error):
    winner_id = int(winner.execute("SELECT CONNECTION_ID();")[0])
    waiter_id = int(waiter.execute("SELECT CONNECTION_ID();")[0])
    waiting = f"""
        SELECT COUNT(*)
        FROM performance_schema.data_lock_waits AS waits
        JOIN performance_schema.threads AS blocker
          ON blocker.THREAD_ID = waits.BLOCKING_THREAD_ID
        JOIN performance_schema.threads AS requester
          ON requester.THREAD_ID = waits.REQUESTING_THREAD_ID
        WHERE blocker.PROCESSLIST_ID = {winner_id} AND requester.PROCESSLIST_ID = {waiter_id};
    """
    winner.execute(f"START TRANSACTION; {accepted}")
    with ThreadPoolExecutor(max_workers=1) as executor:
        pending = executor.submit(waiter.execute, f"START TRANSACTION; {rejected}", error)
        try:
            deadline = monotonic() + 8
            while observer.execute(waiting) == ["0"]:
                pending_failure = pending.done()
                if pending_failure:
                    pending.result()
                check(not pending_failure and monotonic() < deadline, "Aucune attente de verrou InnoDB observée")
                sleep(0.1)
        finally:
            winner.execute("COMMIT;")
        pending.result(timeout=8)
    waiter.execute("ROLLBACK;")


def verify(observer, first, second):
    check(observer.execute("SELECT @@transaction_isolation;") == ["READ-COMMITTED"],
          "Isolation READ COMMITTED requise pour le contrôle après verrou")

    observer.execute(
        "INSERT INTO application (id, student_id, year_id, offer_type, offer_id, status) "
        "VALUES (9, 1, 1, 'PFE', 11, 'SOUMISE');", (1062, "uq_application_offer"),
    )
    observer.execute("UPDATE application SET status = 'CONFIRMEE' WHERE id = 2;",
                     (1062, "uq_application_confirmation"))
    check(observer.execute("SELECT COUNT(*) FROM application WHERE confirmed_guard = 1;") == ["3"],
          "Diversité des types et années perdue après rejet de la double confirmation")
    print("OK RG15/RG23 : doublon et seconde confirmation refusés, autre type ou année admis.")

    lock_student = "SELECT id FROM student WHERE id = 2 FOR UPDATE;"
    assert_contention(observer, first, second,
                      f"{lock_student} UPDATE application SET status = 'CONFIRMEE' WHERE id = 6;",
                      f"{lock_student} UPDATE application SET status = 'CONFIRMEE' WHERE id = 7;",
                      (1062, "uq_application_confirmation"))
    check(observer.execute("SELECT status FROM application WHERE id = 7;") == ["ACCEPTEE"],
          "Une confirmation perdante a quand même modifié la candidature")
    print("OK RG23 : deux confirmations simultanées pour le même étudiant, une seule réussit.")

    observer.execute("INSERT INTO agreement(application_id, reference_number) VALUES (1, 'CONV-2027-0001');")
    observer.execute("INSERT INTO agreement(application_id, reference_number) VALUES (1, 'CONV-2027-0002');",
                     (1062, "application_id"))
    observer.execute("INSERT INTO agreement(application_id, reference_number) VALUES (4, 'CONV-2027-0001');",
                     (1062, "reference_number"))
    observer.execute("INSERT INTO agreement(application_id, reference_number) VALUES (99, 'CONV-2027-0099');",
                     (1452, "FOREIGN KEY"))
    reserve = ("INSERT INTO agreement_number VALUES (2027, 1) "
               "ON DUPLICATE KEY UPDATE sequence_value = sequence_value + 1;")
    observer.execute(reserve)
    check(observer.execute(f"START TRANSACTION; {reserve} SELECT sequence_value FROM agreement_number; ROLLBACK;")
          == ["2"], "Le compteur n’a pas progressé dans la transaction")
    check(observer.execute("SELECT sequence_value FROM agreement_number;") == ["1"],
          "Une validation annulée a consommé un numéro")
    print("OK RG24/RG30 : unicité de la convention et du numéro, FK et rollback du compteur.")

    date = "2027-06-10 "
    for defense, room, teachers, start, end in [
        (101, 1, (1, 2, 3), "09:00:00", "09:45:00"),
        (102, 1, (1, 2, 3), "09:45:00", "10:30:00"),
        (103, 2, (4, 5, 6), "09:15:00", "10:00:00"),
    ]:
        book = schedule(defense, room, teachers, date + start, date + end)
        observer.execute(f"START TRANSACTION; {book} COMMIT;")
    observer.execute("UPDATE room_booking SET ends_at = starts_at WHERE defense_id = 101;",
                     (3819, "ck_room_booking_interval"))
    print("OK RG40 : créneaux adjacents et ressources séparées admis, intervalle nul refusé.")

    assert_contention(
        observer, first, second,
        schedule(201, 1, (1, 2, 3), date + "11:00:00", date + "11:45:00"),
        schedule(202, 1, (4, 5, 6), date + "11:15:00", date + "12:00:00"),
        (1644, "BOOKING_CONFLICT_ROOM"),
    )
    print("OK RG40 : attente de verrou observée, chevauchement de salle concurrent refusé.")

    assert_contention(
        observer, first, second,
        schedule(301, 1, (1, 2, 3), date + "14:00:00", date + "14:45:00"),
        schedule(302, 2, (3, 4, 5), date + "14:15:00", date + "15:00:00"),
        (1644, "BOOKING_CONFLICT_TEACHER"),
    )
    check(observer.execute("SELECT COUNT(*) FROM room_booking WHERE defense_id IN (202,302);") == ["0"],
          "Réservation de salle orpheline après rollback")
    check(observer.execute("SELECT COUNT(*) FROM teacher_booking WHERE defense_id IN (201,202,301,302);") == ["6"],
          "Réservations du jury incomplètes après la course")
    print("OK RG40 : chevauchement de juré concurrent refusé, zéro réservation partielle.")


def verify_schema(client):
    source = Path(__file__).with_name("mysql-preflight.sql").read_text(encoding="utf-8")
    schema = subprocess.run(client, input=source, text=True, encoding="utf-8",
                            capture_output=True, timeout=15)
    check(schema.returncode == 0, f"Échec du schéma de test : {schema.stderr}")
    with ExitStack() as stack:
        sessions = []
        for _ in range(3):
            session = Session(client)
            stack.callback(session.close)
            sessions.append(session)
        verify(*sessions)


def verify_container(image):
    startup = docker("run", "--pull=never", "--rm", "--detach", "--network", "none",
                     "-e", "MYSQL_ALLOW_EMPTY_PASSWORD=yes", "-e", f"MYSQL_DATABASE={DATABASE}",
                     image, "--transaction-isolation=READ-COMMITTED", "--skip-networking")
    check(startup.returncode == 0, f"Impossible de démarrer MySQL : {startup.stderr}")
    container = startup.stdout.strip()
    try:
        ready_by = monotonic() + 90
        while monotonic() < ready_by:
            process = docker("exec", container, "cat", "/proc/1/comm")
            if process.stdout.strip() == "mysqld":
                ready = docker("exec", container, *CLIENT, "--batch", "--skip-column-names", "-e", "SELECT VERSION();")
                if ready.returncode == 0:
                    print(f"MySQL {ready.stdout.strip()}", flush=True)
                    break
            sleep(1)
        else:
            raise RuntimeError("MySQL ne répond pas dans le conteneur de test")

        verify_schema(["docker", "exec", "-i", container, *CLIENT])
    finally:
        cleanup = docker("stop", container)
        check(cleanup.returncode == 0, f"Impossible de retirer le conteneur de test : {cleanup.stderr}")


def verify_native(bin_dir):
    bin_dir = bin_dir.resolve(strict=True)
    transport = "stageensa_test_" + uuid4().hex
    shared = ["--no-defaults", "--protocol=MEMORY", "--shared-memory-base-name=" + transport, "-uroot"]
    client = [str(bin_dir / "mysql.exe"), *shared, "--default-character-set=utf8mb4"]

    with TemporaryDirectory(prefix="stageensa_mysql_preflight_") as temp:
        directory = Path(temp).resolve()
        check(directory.parent == Path(gettempdir()).resolve() and directory.name.startswith("stageensa_mysql_preflight_"),
              "Dossier temporaire MySQL non autorisé")
        server = [str(bin_dir / "mysqld.exe"), "--no-defaults", f"--basedir={bin_dir.parent}",
                  f"--datadir={directory / 'data'}", "--mysqlx=OFF", "--skip-networking", "--console"]
        init = subprocess.run([*server, "--initialize-insecure"], capture_output=True,
                              text=True, encoding="utf-8", errors="replace", timeout=60)
        check(init.returncode == 0, f"Initialisation de l’instance Windows de test : {init.stderr}")

        with (directory / "server.log").open("w+", encoding="utf-8") as log:
            process = subprocess.Popen([*server, "--shared-memory", "--shared-memory-base-name=" + transport,
                                        "--transaction-isolation=READ-COMMITTED"], stdout=log, stderr=log,
                                       creationflags=subprocess.CREATE_NO_WINDOW)
            try:
                deadline = monotonic() + 35
                while monotonic() < deadline and process.poll() is None:
                    ready = subprocess.run([*client, "-NBe", "SELECT VERSION(), @@skip_networking;"],
                                           capture_output=True, text=True, encoding="utf-8", timeout=5)
                    if ready.returncode == 0:
                        version, no_tcp = ready.stdout.strip().split("\t")
                        check(no_tcp == "1", "Le serveur d’essai Windows doit rester sans TCP")
                        print(f"MySQL {version} (instance jetable Windows en mémoire partagée)", flush=True)
                        break
                    sleep(1)
                else:
                    log.seek(0)
                    raise RuntimeError(f"Démarrage de l’instance Windows de test : {log.read()[-5000:]}")

                subprocess.run([*client, "-e", f"CREATE DATABASE {DATABASE} CHARACTER SET utf8mb4;"],
                               check=True, timeout=8)
                verify_schema([*client, "--database=" + DATABASE])
            finally:
                if process.poll() is None:
                    try:
                        subprocess.run([str(bin_dir / "mysqladmin.exe"), *shared, "shutdown"],
                                       capture_output=True, timeout=10, check=True)
                    except subprocess.SubprocessError:
                        process.terminate()
                    process.wait(timeout=12)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--image", default="mysql:8.4", help="Image MySQL déjà téléchargée")
    mode.add_argument("--native-bin", type=Path, help="Dossier bin d’une installation MySQL pour Windows")
    settings = parser.parse_args()
    if settings.native_bin is None:
        verify_container(settings.image)
    elif sys.platform == "win32":
        verify_native(settings.native_bin)
    else:
        parser.error("--native-bin nécessite Windows et MySQL Server installé")


if __name__ == "__main__":
    main()
