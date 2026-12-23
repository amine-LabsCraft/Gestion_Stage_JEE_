"""Rend les diagrammes de docs/uml en SVG.

    python -I docs/uml/generer.py CHEMIN/plantuml.jar

Graphviz doit être sur le PATH, ou désigné par GRAPHVIZ_DOT. Les SVG vont dans `rendered/`.
D2 et D6 sont aussi rendus en vues par domaine (`-vue1`, `-vue2`…), tirées de la même source :
le domaine choisi est complet, les éléments voisins sont réduits à leur nom et les liens qui
arrivent d'un autre domaine figurent dans la vue de ce domaine. D2 a aussi une vue d'ensemble, `-vue0`. D4 est rendu
en entier et en deux parties. Ces vues servent au rapport imprimé.
"""
import pathlib
import re
import subprocess
import sys
import tempfile

ICI = pathlib.Path(__file__).resolve().parent
VUES = {"D2-classes": 6, "D6-modele-relationnel": 6}
LIEN = re.compile(r'^(\w+)\s+(?:"[^"]*"\s+)?[*o|}{<>.\-]+\s+(?:"[^"]*"\s+)?(\w+)(?:\s*:.*)?$')


def vue(texte, numero):
    """Garde un paquet entier et les relations qui le touchent."""
    entete = texte[: texte.index("package ")]
    paquets = re.findall(r'^package "([^"]+)" \{\n(.*?)^\}\n', texte, re.S | re.M)
    nom, corps = paquets[numero - 1]
    genre = "entity" if "entity " in corps else "class"
    dedans = set(re.findall(r"^  (?:class|enum|entity) (\w+)", corps, re.M))
    enums = set(re.findall(r"^  enum (\w+)", corps, re.M))
    liens, voisins, lies = [], set(), set()
    for ligne in texte.splitlines():
        m = LIEN.match(ligne)
        if not m or not dedans & set(m.groups()):
            continue
        gauche, droite = m.groups()
        # Un lien venu d'un autre domaine est montré dans la vue de ce domaine, pas ici.
        entrant = droite not in dedans if genre == "entity" else "->" in ligne and gauche not in dedans
        if not entrant:
            liens.append(ligne)
            voisins |= set(m.groups()) - dedans
            lies |= set(m.groups())
    # Chaque énumération est placée près de la classe qui l'utilise.
    for classe, contenu in re.findall(r"^  class (\w+) \{\n(.*?)^  \}", corps, re.S | re.M):
        liens += [f"{classe} ..> {e}" for e in re.findall(r": (\w+)$", contenu, re.M) if e in enums]
    titre = re.sub(r"title (D\d).*", rf"title \1 (détail {numero}/{len(paquets)}) — {nom}", entete)
    notes = "".join(n for n in re.findall(r"^note .*?^end note\n", texte, re.S | re.M)
                    if re.search(r" of (\w+)", n).group(1) in dedans)
    ext = "".join(f"{genre} {v} #FFFFFF\n" for v in sorted(voisins))
    return f"{titre}\n{corps}\n{ext}{chr(10).join(liens)}\n{notes}@enduml\n"


# Paires (haut, bas) qui rangent les paquets de D2 sur deux rangées dans la vue d'ensemble.
COLONNES = [("Indisponibilite", "Offre"), ("Critere", "InscriptionAnnuelle"), ("NoteJury", "Notification")]


def ensemble(texte):
    """Vue d'ensemble : les noms, les paquets et les liens, sans attributs ni énumérations."""
    paquet = {}
    for nom, corps in re.findall(r'^package "([^"]+)" \{\n(.*?)^\}\n', texte, re.S | re.M):
        paquet.update(dict.fromkeys(re.findall(r"^  (?:class|entity) (\w+)", corps, re.M), nom))
    texte = re.sub(r"^  enum \w+ \{\n.*?^  \}\n", "", texte, flags=re.S | re.M)
    texte = re.sub(r"^note .*?^end note\n", "", texte, flags=re.S | re.M)
    texte = re.sub(r"title (D\d) — (.*)", r"title \1 (vue d’ensemble) — \2", texte)
    texte = re.sub(r"^skinparam (linetype|nodesep|ranksep).*\n", "", texte, flags=re.M)
    texte = re.sub(r"^(\w+ .*?)( : [^:\n]*)$", r"\1", texte, flags=re.M)
    lignes = []
    for ligne in texte.splitlines():
        m = LIEN.match(ligne)
        if m and paquet[m[1]] != paquet[m[2]]:
            # Sans effet sur la hauteur, pour garder les paquets sur deux rangées.
            ligne = re.sub(r"(-|\.)(-|\.)", r"\1[norank]\2", ligne.replace("..", "§"), count=1).replace("§", "..")
        lignes.append(ligne)
    texte = "\n".join(lignes) + "\n"
    texte = texte.replace("@enduml", "".join(f"{h} -[hidden]-> {b}\n" for h, b in COLONNES) + "@enduml")
    return texte.replace("@enduml", "hide members\nskinparam nodesep 12\nskinparam ranksep 32\n@enduml")


def moitie(texte, numero):
    """Coupe D4 à la ligne « ' COUPE » ; un repère A relie les deux parties."""
    haut, bas = texte.split("' COUPE\n")
    entete = haut[: haut.index("|Entreprise|\nstart")]
    titre = "Parcours complet d’un PFE"
    if numero == 1:
        haut = haut.replace("|Enseignant|\n", "").replace(titre, "PFE (partie 1/2) : de l’offre à la convention validée")
        return haut + "|Coordinateur|\n(A)\ndetach\n@enduml\n"
    entete = entete.replace(titre, "PFE (partie 2/2) : de l’encadrement à la note finale")
    return entete + "|Coordinateur|\n(A)\n" + bas.split("|Coordinateur|\n", 1)[1]


def main():
    jar = pathlib.Path(sys.argv[1]).resolve()
    with tempfile.TemporaryDirectory() as tmp:
        tmp = pathlib.Path(tmp)
        (tmp / "style.iuml").write_text((ICI / "style.iuml").read_text("utf-8"), "utf-8")
        for source in sorted(ICI.glob("D*.puml")):
            texte = source.read_text("utf-8")
            (tmp / source.name).write_text(texte, "utf-8")
            for n in range(1, VUES.get(source.stem, 0) + 1):
                (tmp / f"{source.stem}-vue{n}.puml").write_text(vue(texte, n), "utf-8")
            if source.stem == "D2-classes":
                (tmp / f"{source.stem}-vue0.puml").write_text(ensemble(texte), "utf-8")
            for n in (1, 2) if "' COUPE" in texte else ():
                (tmp / f"{source.stem}-vue{n}.puml").write_text(moitie(texte, n), "utf-8")
        subprocess.run(["java", "-Djava.awt.headless=true", "-DPLANTUML_LIMIT_SIZE=20000", "-jar", str(jar),
                        "-charset", "UTF-8", "-tsvg", "-failfast2", "-nometadata", "-nbthread", "auto",
                        "-o", str(ICI / "rendered"), *map(str, sorted(tmp.glob("D*.puml")))], check=True)
    print(len(list((ICI / "rendered").glob("*.svg"))), "SVG")


if __name__ == "__main__":
    main()
