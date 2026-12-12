"""Index public versionné. Les informations de compte restent hors de Chroma."""
import hashlib
import json
import os
import re
import unicodedata
import uuid
from pathlib import Path

import pymupdf

from nim import HERE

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


def retrieve(db, nim, query):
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
