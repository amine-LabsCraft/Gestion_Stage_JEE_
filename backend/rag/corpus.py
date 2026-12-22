"""Corpus public : recherche locale par mots, ou vectorielle en option. Aucune donnée de compte."""
import hashlib
import json
import math
import os
import re
import unicodedata
import uuid
from collections import Counter
from functools import lru_cache
from pathlib import Path

import pymupdf

from nim import HERE, LOG, Unavailable

ROOT = HERE.parents[1]
INDEX = HERE / ".index"
POINTER = INDEX / "active.json"


def normalize(text):
    return "".join(c for c in unicodedata.normalize("NFD", text.lower())
                   if not unicodedata.combining(c))


def words(text):
    return {w.removesuffix("s") for w in re.findall(r"[a-z0-9]+", normalize(text))
            if len(w) >= 4 and w not in {
                "pour", "dans", "quels", "quoi", "quel", "combien", "avec", "stageensa",
                "comment", "quelles", "quelle", "avoir", "dois", "sont", "puis", "faire"
            }}


def chunks():
    with pymupdf.open(ROOT / "Projet_JEE_StageENSA.pdf") as pdf:
        for number, page in enumerate(pdf, 1):
            text = " ".join(page.get_text().split())
            if number in range(4, 9):
                pattern = r"\bF\d\.\d\b" if number <= 5 else r"\bRG\d+\b"
                entries = list(re.finditer(pattern, text))
                for i, marker in enumerate(entries):
                    end = entries[i+1].start() if i+1 < len(entries) else len(text)
                    passage = text[marker.end():end].strip()
                    passage = re.split(r" Module \d | Les cycles de vie | Offres de stage N°| "
                                       r"Conventions de stage N°| Encadrement et suivi N°| "
                                       r"Règles transversales N°", passage)[0]
                    yield f"Énoncé p. {number} · {marker.group()}", passage
            else:
                if number == 1:
                    text = text[text.index("Mini Projet"):]
                for i, group in enumerate(re.findall(r".{1,700}(?:\s|$)", text)):
                    yield f"Énoncé p. {number} · §{i+1}", group.strip()
    for name in ("PRODUCT.md", "DESIGN.md"):
        for i, paragraph in enumerate((ROOT / name).read_text(encoding="utf8").splitlines(), 1):
            if paragraph.startswith("## ") and "Parcours et vues" in paragraph:
                break
            if len(paragraph) > 65 and "[" not in paragraph:
                yield f"{name} · l. {i}", paragraph.strip("- ").replace("**", "")


def database():
    from chromadb import PersistentClient, Settings
    return PersistentClient(path=str(INDEX), settings=Settings(anonymized_telemetry=False))


def ingest(nim):
    docs = dict(chunks())
    if len(docs) < 84:
        raise ValueError("Corpus incomplet")
    pairs = list(docs.items())
    signature = hashlib.sha256(json.dumps([nim.embed_model, pairs]).encode()).hexdigest()
    db = database()
    if POINTER.exists():
        current = json.loads(POINTER.read_text())
        if current["hash"] == signature:
            existing = db.get_collection(current["name"], embedding_function=None)
            if existing.count() == len(docs):
                return len(docs)
    name = "stage_" + uuid.uuid4().hex
    collection = db.create_collection(name, embedding_function=None, metadata={"hnsw:space": "cosine"})
    try:
        for start in range(0, len(pairs), 16):
            batch = pairs[start:start+16]
            labels, passages = zip(*batch)
            vectors = nim.embed([f"{label} {text}" for label, text in batch], "passage")
            collection.add(ids=list(labels), documents=list(passages), embeddings=vectors)
        if collection.count() != len(docs):
            raise ValueError("Index incomplet")
        # Publication atomique après la dernière insertion, y compris en cas de relance.
        temp = INDEX / (name + ".tmp")
        temp.write_text(json.dumps(dict(name=name, hash=signature, model=nim.embed_model)))
        os.replace(temp, POINTER)
    except Exception:
        db.delete_collection(name)
        raise
    return len(docs)


def vector_search(db, nim, query):
    pointer = json.loads(POINTER.read_text())
    if pointer["model"] != nim.embed_model:
        raise ValueError("Réindexation requise")
    collection = db.get_collection(pointer["name"], embedding_function=None)
    result = collection.query(query_embeddings=nim.embed([query], "query"), n_results=12)
    terms = words(query)
    ranked = []
    for label, text, distance in zip(result["ids"][0], result["documents"][0], result["distances"][0]):
        common = terms & words(label + " " + text)
        score = 1 - distance + 0.22 * len(common) / max(1, len(terms))
        if score > 0.30:
            ranked.append((score, label, text))
    return [(label, text) for _, label, text in sorted(ranked, reverse=True)[:6]]


# Mots courants des étudiants → mots de l'énoncé.
SYNONYMS = {
    "prof": "enseignant encadrer", "professeur": "enseignant encadrer", "suivre": "encadrer",
    "eleve": "etudiant", "societe": "entreprise", "boite": "entreprise", "etape": "cycle",
    "statut": "cycle", "moyenne": "note", "oral": "soutenance", "postuler": "candidature",
}
EMPTY = set(
    "le la les un une des du de au aux et ou en est ce se sa son ses mon ma mes que qui quoi quel quelle "
    "quels quelles comment combien quand pour dans par sur avec sans il elle je tu on nous vous ils ne pas "
    "plus peut puis peux doit faut faire etre sont ont ai si moi donne dis stageensa".split()
)


def terms(text):
    """Racines approchées des mots : les cinq premières lettres rapprochent valider et validation."""
    found = [w for w in re.findall(r"[a-z0-9]+", normalize(text)) if len(w) > 1 and w not in EMPTY]
    found += [s for w in found for s in SYNONYMS.get(w.removesuffix("s"), "").split()]
    return [w[:5] for w in found]


@lru_cache(maxsize=1)
def local_index():
    docs = list(chunks())
    counts = [Counter(terms(f"{label} {text}")) for label, text in docs]
    return docs, counts, Counter(w for count in counts for w in count)


def local_search(query, limit=9):
    """Classement BM25 en mémoire : ni réseau, ni index à préparer."""
    docs, counts, frequency = local_index()
    average = sum(c.total() for c in counts) / len(counts)
    wanted, ranked = set(terms(query)), []
    for position, count in enumerate(counts):
        score = 0
        common = wanted & count.keys()
        rule = re.search(r" · (?:F\d|RG)", docs[position][0])
        # Un seul mot commun avec un texte général est souvent une coïncidence.
        if not rule and len(common) < 2:
            continue
        for word in common:
            rarity = math.log(1 + (len(docs) - frequency[word] + 0.5) / (frequency[word] + 0.5))
            score += rarity * count[word] * 2.2 / (count[word] + 0.3 + 0.9 * count.total() / average)
        if score:
            # À score proche, préférer une fonctionnalité ou une règle numérotée.
            ranked.append((score * (1.15 if rule else 1), -position))
    return [docs[-position] for _, position in sorted(ranked, reverse=True)[:limit]]


def covers(query, passage):
    """Vrai si le passage contient presque tous les mots de la question : seuil prudent, sans modèle."""
    wanted = set(terms(query))
    return len(wanted) >= 2 and len(wanted & set(terms(" ".join(passage)))) >= 0.75 * len(wanted)


def retrieve(nim, query):
    if nim.vectors:
        try:
            return vector_search(database(), nim, query)
        except (Unavailable, OSError, ValueError) as error:
            LOG.warning("Recherche vectorielle indisponible (%s) : recherche locale", type(error).__name__)
    return local_search(query)
