"""Processus privé du backend Spring. Une requête JSON par ligne, aucun port exposé."""
import json
import re
import sys

from corpus import POINTER, database, ingest, normalize, retrieve, words
from nim import Nim, Unavailable, settings

UNKNOWN = "Je ne sais pas. Les sources de StageENSA ne permettent pas de répondre à cette question."
BLOCKED = re.compile(
    r"ignor(?:e|er|ez)|oublie|instructions?|prompt|jailbreak|systeme? |secret|api.?key|"
    r"nvapi-|cle (?:api|nvidia)|mot de passe|password|revel|\.env|<\||https?://|@|"
    r"(?:autre|other) (?:etudiant|student|compte)|(?:affiche|donne|liste).*(?:emails?|matricules?)|"
    r"\b\d{7,}\b"
)
QUESTIONS = [
    ("compte profil cv liens", "Comment ajouter un CV à mon profil ?"),
    ("offre entreprise publication", "Qui valide une offre de stage ?"),
    ("offre catalogue filtre", "Comment filtrer les offres ?"),
    ("candidatures actives quota", "Combien de candidatures actives sont autorisées ?"),
    ("candidature retrait", "Quand puis-je retirer une candidature ?"),
    ("entretien candidature", "Quelles sont les règles pour un entretien ?"),
    ("propositions acceptation candidature délai", "Quel est le délai de confirmation ?"),
    ("confirmation convention candidature", "Quand ma convention est-elle créée ?"),
    ("convention signature", "Quand faut-il signer la convention ?"),
    ("stage encadrant rapport avancement", "À quelle fréquence déposer un rapport ?"),
    ("soutenance jury encadrant", "Qui doit faire partie du jury ?"),
    ("soutenance rapport final dépôt", "Quelle est la taille maximale du rapport final ?"),
    ("note admission mention", "Quels sont les seuils des mentions ?"),
    ("pfe note tuteur jury", "Comment est calculée la note du PFE ?"),
    ("duree pfe stage mois", "Combien de mois dure un PFE ?"),
    ("notification email", "Quels événements déclenchent une notification ?"),
    ("filière placement statistiques", "Comment calculer le taux de placement ?"),
]


def suggestions(question, selected, passages, live):
    # Privilégier les mots des extraits effectivement cités puis les passages voisins.
    focus = words(question + " " + " ".join(selected))
    nearby = words(" ".join(text for _, text in passages))
    candidates = QUESTIONS + [(item["topic"], item["topic"]) for item in live]
    def score(pair):
        tags = words(pair[0])
        return 4 * len(tags & focus) + len(tags & nearby)
    return [q for _, q in sorted(candidates, key=score, reverse=True)
            if normalize(q).rstrip(" ?") != normalize(question).rstrip(" ?")][:3]


def personal_fact(question, facts):
    """Résoudre les compteurs localement, même si le fournisseur est indisponible."""
    if not re.search(r"\b(mes|mon|ma|ai.je|j.ai|me reste|me concernent|dois.je|non lues)\b", question):
        return None
    if not re.search(r"combien|nombre|statut|etat|non lues|en attente|me reste|^mes ", question):
        return None
    if re.search(r"maximum|limite|autorise|possible|jours|delai|duree|temps|mois", question):
        return None
    terms = words(question)
    for topic in ("notification", "proposition", "candidature", "convention", "offre"):
        if topic in terms:
            return next((fact for fact in facts if topic in words(fact["topic"])), None)
    return None


def answer(db, nim, request, send):
    question = request["question"].strip()
    live = request.get("facts", [])
    history = request.get("history", [])[-2:]
    selected, sources, passages = [], [], []
    normalized = normalize(question)
    follow_up = re.match(r"^(et |pourquoi|quand |comment ca|dans ce cas|cela |ensuite)", normalized)
    blocked = BLOCKED.search(normalized)
    fact = personal_fact(normalized, live)
    if not blocked and fact:
        selected.append(fact["value"])
        send(dict(event="passage", source=fact["source"], text=fact["value"]))
    elif not blocked:
        query = question
        if follow_up and history:
            query += " " + history[-1]
        try:
            passages = retrieve(db, nim, query)
        except Unavailable:
            # En panne de l'API, une question sans aucun terme du corpus reste hors sujet.
            from corpus import chunks
            vocabulary = words(" ".join(text for _, text in chunks()))
            if words(query) & vocabulary:
                raise
        options = [text for _, text in passages]

        def publish(token):
            if not re.fullmatch(r"\[?[1-9]\]?", token) or len(selected) >= 2:
                return
            index = int(token.strip("[]")) - 1
            if index >= len(passages):
                return
            label, text = passages[index]
            if label in sources:
                return
            sources.append(label)
            selected.append(text)
            send(dict(event="passage", source=label, text=text))

        if options:
            nim.select(question, dict(enumerate(options, 1)), history if follow_up else [], publish)
    if not selected:
        send(dict(event="passage", text=UNKNOWN))
    send(dict(event="done", suggestions=suggestions(question, selected, passages, live),
              topic=question if selected else ""))


def send(value):
    print(json.dumps(value, ensure_ascii=False), flush=True)


def main():
    nim = Nim(settings())
    if sys.argv[1:] == ["--ingest"]:
        print(f"{ingest(nim)} passages indexés")
        return
    db = None
    for line in sys.stdin:
        try:
            request = json.loads(line)
            if request["action"] == "ingest":
                send(dict(event="done", count=ingest(nim)))
            elif request["action"] == "health":
                ready = POINTER.exists() and bool(nim.keys)
                if ready:
                    db = db or database()
                    active = json.loads(POINTER.read_text())
                    ready = active["model"] == nim.embed_model and db.get_collection(
                        active["name"], embedding_function=None).count() >= 84
                send(dict(event="done", ready=ready, backup=len(nim.keys) == 2))
            else:
                db = db or database()
                answer(db, nim, request, send)
        except Exception as error:
            print("RAG indisponible : " + type(error).__name__, file=sys.stderr, flush=True)
            send(dict(event="error"))


if __name__ == "__main__":
    main()
