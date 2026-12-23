"""Génère les modèles Word proposés aux étudiants dans frontend/public/modeles.

Usage, depuis la racine du dépôt : python -I docs/modeles/generer_modeles.py
Bibliothèque standard uniquement. Mêmes couleurs et même composition que les PDF de PdfService.
"""

import zipfile
from pathlib import Path
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "frontend/public/modeles"
LOGOS = ROOT / "backend/src/main/resources/pdf"
NAVY, BLUE, RED, INK, MUTED, TINT, RULE = "0D3554", "064B91", "BF1634", "102E4B", "485F77", "EFF5FB", "B7CDE3"
WIDTH = 9638  # A4 moins 2 cm de marge de chaque côté, en twips
LANDSCAPE = 14570
NS = (
    'xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
    'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" '
    'xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" '
    'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" '
    'xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"'
)
HEAD = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'


def run(text, bold=False, color=None, size=None):
    props = ("<w:b/>" if bold else "") + (f'<w:color w:val="{color}"/>' if color else "")
    props += f'<w:sz w:val="{size}"/>' if size else ""
    return f'<w:r><w:rPr>{props}</w:rPr><w:t xml:space="preserve">{escape(text)}</w:t></w:r>'


def p(content="", style=None, extra=""):
    body = content if content.startswith("<w:") else (run(content) if content else "")
    props = (f'<w:pStyle w:val="{style}"/>' if style else "") + extra
    return f"<w:p><w:pPr>{props}</w:pPr>{body}</w:p>"


def borders(**sides):
    # L'ordre haut, gauche, bas, droite est imposé par le format.
    return "".join(
        f'<w:{s} w:val="single" w:sz="{sides[s][0]}" w:space="0" w:color="{sides[s][1]}"/>'
        if s in sides
        else f'<w:{s} w:val="nil"/>'
        for s in ("top", "left", "bottom", "right")
    )


def table(widths, rows, header=False):
    """Chaque cellule : (contenu XML, fond ou None, bordures)."""
    out = f'<w:tbl><w:tblPr><w:tblW w:w="{sum(widths)}" w:type="dxa"/><w:tblLayout w:type="fixed"/>'
    out += '<w:tblCellMar><w:top w:w="70" w:type="dxa"/><w:left w:w="110" w:type="dxa"/>'
    out += '<w:bottom w:w="70" w:type="dxa"/><w:right w:w="110" w:type="dxa"/></w:tblCellMar></w:tblPr>'
    out += "<w:tblGrid>" + "".join(f'<w:gridCol w:w="{w}"/>' for w in widths) + "</w:tblGrid>"
    for i, row in enumerate(rows):
        out += "<w:tr><w:trPr><w:cantSplit/>" + ("<w:tblHeader/>" if header and i == 0 else "") + "</w:trPr>"
        for width, (content, fill, sides) in zip(widths, row):
            shade = f'<w:shd w:val="clear" w:color="auto" w:fill="{fill}"/>' if fill else ""
            out += f'<w:tc><w:tcPr><w:tcW w:w="{width}" w:type="dxa"/><w:tcBorders>{borders(**sides)}</w:tcBorders>'
            out += f'{shade}<w:vAlign w:val="center"/></w:tcPr>{content}</w:tc>'
        out += "</w:tr>"
    return out + "</w:tbl>"


def grid(headers, rows, widths):
    head = [(p(run(h, True, "FFFFFF"), "Cellule"), NAVY, {}) for h in headers]
    body = [[(p(c, "Cellule"), None, {"bottom": (6, RULE)}) for c in row] for row in rows]
    return table(widths, [head, *body], header=True)


def ribbon(values):
    width = WIDTH // len(values)
    return table(
        [width] * len(values),
        [[(p(run(k, color=MUTED, size=17), "Cellule") + p(run(v, True, NAVY), "Cellule"), TINT, {}) for k, v in values]],
    )


def entry(title, period, detail=None):
    tab = f'<w:tabs><w:tab w:val="right" w:pos="{WIDTH}"/></w:tabs>'
    out = p(run(title, True) + "<w:r><w:tab/></w:r>" + run(period, True, BLUE, 18), "Entree", tab)
    return out + (p(detail, "Precision") if detail else "")


def bullets(items, numbered=False):
    return "".join(p(i, "Numeros" if numbered else "Puces") for i in items)


def picture(rid, name, cx, cy, ident):
    return (
        f'<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="{cx}" cy="{cy}"/>'
        f'<wp:docPr id="{ident}" name="{name}" descr="{name}"/><a:graphic>'
        '<a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic>'
        f'<pic:nvPicPr><pic:cNvPr id="{ident}" name="{name}"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill>'
        f'<a:blip r:embed="{rid}"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm>'
        f'<a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom>'
        "</pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"
    )


def letterhead():
    side = {"bottom": (8, RULE)}
    names = p(run("Université Sultan Moulay Slimane", color=NAVY, size=19), "Centre")
    names += p("ENSA Khouribga", "Ecole")
    names += p(run("École Nationale des Sciences Appliquées de Khouribga", color=MUTED, size=16), "Centre")
    left = p(picture("rIdU", "Université Sultan Moulay Slimane", 570000, 660000, 1), "Centre")
    right = p(picture("rIdE", "ENSA Khouribga", 1050000, 658000, 2), "Centre")
    return table([1900, WIDTH - 3800, 1900], [[(left, None, side), (names, None, side), (right, None, side)]])


def accent():
    return p("", "Filet")


def section(landscape=False, next_page=True, first=False):
    size = '<w:pgSz w:w="16838" w:h="11906" w:orient="landscape"/>' if landscape else '<w:pgSz w:w="11906" w:h="16838"/>'
    kind = '<w:type w:val="nextPage"/>' if next_page else ""
    foot = f'<w:footerReference w:type="default" r:id="{"rIdL" if landscape else "rIdF"}"/>'
    title = "<w:titlePg/>" if first else ""
    return (
        f"<w:sectPr>{foot}{kind}{size}"
        '<w:pgMar w:top="1021" w:right="1134" w:bottom="1134" w:left="1134" w:header="567" w:footer="510" w:gutter="0"/>'
        f"{title}</w:sectPr>"
    )


def style(ident, name, size=None, color=None, bold=False, font=None, before=0, after=0, line=None, extra="", based="Normal", rpr=""):
    fonts = f'<w:rFonts w:ascii="{font}" w:hAnsi="{font}" w:cs="{font}"/>' if font else ""
    chars = fonts + ("<w:b/>" if bold else "") + rpr
    chars += (f'<w:color w:val="{color}"/>' if color else "") + (f'<w:sz w:val="{size}"/>' if size else "")
    spacing = f'<w:spacing w:before="{before}" w:after="{after}"' + (f' w:line="{line}" w:lineRule="auto"' if line else "") + "/>"
    return (
        f'<w:style w:type="paragraph" w:styleId="{ident}"><w:name w:val="{name}"/><w:basedOn w:val="{based}"/>'
        f"<w:next w:val=\"Normal\"/><w:qFormat/><w:pPr>{extra.split('|')[0]}{spacing}{(extra.split('|') + [''])[1]}</w:pPr>"
        f"<w:rPr>{chars}</w:rPr></w:style>"
    )


SERIF = "Palatino Linotype"
KEEP = "<w:keepNext/><w:keepLines/>"


def styles():
    bottom = f'<w:pBdr><w:bottom w:val="single" w:sz="6" w:space="4" w:color="{RULE}"/></w:pBdr>'
    accent_border = f'<w:pBdr><w:top w:val="single" w:sz="20" w:space="1" w:color="{RED}"/></w:pBdr>'
    out = (
        f"{HEAD}<w:styles {NS}><w:docDefaults><w:rPrDefault><w:rPr>"
        '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:eastAsia="Arial" w:cs="Arial"/>'
        f'<w:color w:val="{INK}"/><w:sz w:val="20"/><w:szCs w:val="20"/><w:lang w:val="fr-FR"/></w:rPr></w:rPrDefault>'
        '<w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>'
        '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>'
    )
    out += style("Titre", "Title", 48, NAVY, True, SERIF, 120, 40, extra=KEEP)
    out += style("SousTitre", "Subtitle", 22, MUTED, after=80)
    out += style("Heading1", "heading 1", 28, NAVY, True, SERIF, 300, 100, extra=KEEP + '|<w:outlineLvl w:val="0"/>')
    out += style("Heading2", "heading 2", 23, NAVY, True, SERIF, 220, 80, extra=KEEP + '|<w:outlineLvl w:val="1"/>')
    out += style("Rubrique", "Rubrique", 26, NAVY, True, SERIF, 280, 120, extra=KEEP + bottom)
    out += style("Fonction", "Fonction", 23, BLUE, True, after=60)
    out += style("Contact", "Contact", 19, MUTED, after=60)
    out += style("Reference", "Référence", 18, BLUE, True, before=200, after=0)
    out += style("Entree", "Entrée", 20, None, before=140, after=20, extra="<w:keepNext/>")
    out += style("Precision", "Précision", 19, MUTED, after=40)
    out += style("Cellule", "Cellule", 19, after=0, line=252)
    out += style("Centre", "Centré", after=0, extra='|<w:jc w:val="center"/>')
    out += style("Ecole", "École", 34, NAVY, True, SERIF, 20, 20, extra='|<w:jc w:val="center"/>')
    out += style("Filet", "Filet", 8, before=40, after=60, extra=accent_border + f'|<w:ind w:right="{WIDTH - 700}"/>')
    out += style("Couverture", "Titre de couverture", 60, NAVY, True, SERIF, 240, 240, extra='|<w:jc w:val="center"/>')
    out += style("Destinataire", "Destinataire", after=20, extra='|<w:ind w:left="5200"/>')
    out += style("Legende", "caption", 18, MUTED, before=80, after=160, extra='|<w:jc w:val="center"/>')
    out += style("Puces", "Puces", after=50, extra='<w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr>')
    out += style("Numeros", "Numéros", after=50, extra='<w:numPr><w:ilvl w:val="0"/><w:numId w:val="2"/></w:numPr>')
    for level in (1, 2):
        out += style(
            f"TOC{level}", f"toc {level}", after=60,
            extra=f'<w:tabs><w:tab w:val="right" w:leader="dot" w:pos="{WIDTH}"/></w:tabs>|<w:ind w:left="{(level - 1) * 300}"/>',
        )
    return out + "</w:styles>"


def numbering():
    def level(ident, fmt, text):
        return (
            f'<w:abstractNum w:abstractNumId="{ident}"><w:multiLevelType w:val="singleLevel"/><w:lvl w:ilvl="0"><w:start w:val="1"/>'
            f'<w:numFmt w:val="{fmt}"/><w:lvlText w:val="{text}"/><w:lvlJc w:val="left"/>'
            f'<w:pPr><w:ind w:left="400" w:hanging="280"/></w:pPr><w:rPr><w:b/><w:color w:val="{BLUE}"/></w:rPr></w:lvl></w:abstractNum>'
        )

    nums = "".join(f'<w:num w:numId="{i + 1}"><w:abstractNumId w:val="{i}"/></w:num>' for i in range(2))
    return f'{HEAD}<w:numbering {NS}>{level(0, "bullet", "•")}{level(1, "decimal", "%1.")}{nums}</w:numbering>'


def field(code, shown="1"):
    return (
        '<w:r><w:rPr><w:sz w:val="16"/></w:rPr><w:fldChar w:fldCharType="begin"/></w:r>'
        f'<w:r><w:rPr><w:sz w:val="16"/></w:rPr><w:instrText xml:space="preserve"> {code} </w:instrText></w:r>'
        '<w:r><w:fldChar w:fldCharType="separate"/></w:r>'
        f'<w:r><w:rPr><w:color w:val="{MUTED}"/><w:sz w:val="16"/></w:rPr><w:t>{shown}</w:t></w:r><w:r><w:fldChar w:fldCharType="end"/></w:r>'
    )


def footer(label, width):
    top = f'<w:pBdr><w:top w:val="single" w:sz="6" w:space="6" w:color="{RULE}"/></w:pBdr>'
    tab = f'<w:tabs><w:tab w:val="right" w:pos="{width}"/></w:tabs>'
    text = run(label, True, BLUE, 16) + "<w:r><w:tab/></w:r>" + run("Page ", color=MUTED, size=16) + field("PAGE")
    return f"{HEAD}<w:ftr {NS}>{p(text + run(' / ', color=MUTED, size=16) + field('NUMPAGES'), None, top + tab)}</w:ftr>"


def save(name, title, body, label, logos=False):
    rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    pkg = "http://schemas.openxmlformats.org/package/2006"
    links = [("rIdS", "styles", "styles.xml"), ("rIdN", "numbering", "numbering.xml"), ("rIdF", "footer", "footer1.xml"), ("rIdL", "footer", "footer2.xml")]
    if logos:
        links += [("rIdU", "image", "media/universite.png"), ("rIdE", "image", "media/ensa.png")]
    wml = "application/vnd.openxmlformats-officedocument.wordprocessingml"
    parts = {
        "[Content_Types].xml": f'{HEAD}<Types xmlns="{pkg}/content-types">'
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
        '<Default Extension="xml" ContentType="application/xml"/><Default Extension="png" ContentType="image/png"/>'
        f'<Override PartName="/word/document.xml" ContentType="{wml}.document.main+xml"/>'
        f'<Override PartName="/word/styles.xml" ContentType="{wml}.styles+xml"/>'
        f'<Override PartName="/word/numbering.xml" ContentType="{wml}.numbering+xml"/>'
        f'<Override PartName="/word/footer1.xml" ContentType="{wml}.footer+xml"/>'
        f'<Override PartName="/word/footer2.xml" ContentType="{wml}.footer+xml"/>'
        '<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/></Types>',
        "_rels/.rels": f'{HEAD}<Relationships xmlns="{pkg}/relationships">'
        f'<Relationship Id="rId1" Type="{rel}/officeDocument" Target="word/document.xml"/>'
        f'<Relationship Id="rId2" Type="{pkg}/relationships/metadata/core-properties" Target="docProps/core.xml"/></Relationships>',
        "docProps/core.xml": f'{HEAD}<cp:coreProperties xmlns:cp="{pkg}/metadata/core-properties" '
        f'xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>{escape(title)}</dc:title><dc:creator>StageENSA</dc:creator>'
        "<dc:language>fr-FR</dc:language></cp:coreProperties>",
        "word/document.xml": f"{HEAD}<w:document {NS}><w:body>{body}</w:body></w:document>",
        "word/styles.xml": styles(),
        "word/numbering.xml": numbering(),
        "word/footer1.xml": footer(label, WIDTH),
        "word/footer2.xml": footer(label, LANDSCAPE),
        "word/_rels/document.xml.rels": f'{HEAD}<Relationships xmlns="{pkg}/relationships">'
        + "".join(f'<Relationship Id="{i}" Type="{rel}/{t}" Target="{target}"/>' for i, t, target in links)
        + "</Relationships>",
    }
    with zipfile.ZipFile(OUT / name, "w", zipfile.ZIP_DEFLATED) as z:
        def add(path, data):
            # Date fixe : relancer le script sans changement redonne le même fichier.
            info = zipfile.ZipInfo(path, (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)

        for path, data in parts.items():
            add(path, data)
        if logos:
            for logo in ("universite.png", "ensa.png"):
                add(f"word/media/{logo}", (LOGOS / logo).read_bytes())


def identity():
    return (
        p("[Prénom NOM]", "Titre")
        + p("[Élève ingénieur en … · filière]", "Fonction")
        + p("[Ville]   |   [Téléphone]   |   [Adresse e-mail]   |   [Portfolio]", "Contact")
        + accent()
    )


def cv():
    body = identity()
    body += p("[Deux phrases : le stage recherché, sa période et le type de sujet que vous voulez traiter.]")
    body += p("Formation", "Rubrique")
    body += entry("ENSA Khouribga · Cycle ingénieur", "[2024 – 2027]", "[Filière et année en cours]")
    body += entry("ENSA Khouribga · Cycle préparatoire intégré", "[2022 – 2024]")
    body += p("Expérience", "Rubrique")
    body += entry("[Intitulé du stage] · [Entreprise]", "[Mois année]", "[Service, ville]")
    body += bullets(["[Ce que vous avez fait, avec un verbe d’action.]", "[Le résultat obtenu, chiffré si vous pouvez le prouver.]"])
    body += p("Projets académiques", "Rubrique")
    body += entry("[Nom du projet]", "[Année]", "[Problème traité, votre rôle, outils utilisés]")
    body += entry("[Nom du projet]", "[Année]", "[Problème traité, votre rôle, outils utilisés]")
    body += p("Compétences et langues", "Rubrique")
    rows = [("Techniques", "[Langages, bases de données, outils]"), ("Méthodes", "[Analyse, tests, gestion de projet]"), ("Langues", "[Langue et niveau]")]
    body += table([2200, WIDTH - 2200], [[(p(run(k, color=MUTED), "Cellule"), None, {}), (p(v, "Cellule"), None, {})] for k, v in rows])
    save("cv.docx", "Modèle de CV", body + p() + section(next_page=False), "Curriculum vitæ")


def letter():
    body = identity()
    body += p(run("[Entreprise]", True), "Destinataire", '<w:spacing w:before="300" w:after="20"/>')
    body += p("[Service ou nom du responsable]", "Destinataire") + p("[Adresse, ville]", "Destinataire")
    body += p("Khouribga, le [date]", "Destinataire", '<w:spacing w:before="200" w:after="200"/>')
    body += p("Candidature : [intitulé du stage]", "Heading1")
    for text in (
        "Madame, Monsieur,",
        "[Pourquoi cette offre : le stage visé, sa période et ce qui vous intéresse dans l’activité de l’entreprise.]",
        "[Ce que vous apportez : un projet ou un stage proche du sujet, votre rôle précis et le résultat obtenu.]",
        "[Ce que vous proposez : comment vous aborderiez les premières semaines.]",
        "Je me tiens à votre disposition pour un entretien.",
        "Je vous prie d’agréer, Madame, Monsieur, mes salutations distinguées.",
    ):
        body += p(text, None, '<w:spacing w:after="200"/>')
    body += p(run("[Prénom NOM]", True, NAVY), None, '<w:spacing w:before="500"/><w:jc w:val="right"/>')
    save("lettre-motivation.docx", "Modèle de lettre de motivation", body + section(next_page=False), "Lettre de motivation")


def progress():
    body = letterhead() + p("Année universitaire [2026-2027]   ·   Convention [CONV-2026-0000]", "Reference")
    body += p("Rapport d’avancement n° [1]", "Titre")
    body += p("[Prénom NOM]   ·   [Entreprise]   ·   [Sujet du stage]", "SousTitre") + accent()
    body += ribbon([("Période", "[du … au …]"), ("Encadrement", "[Pr. …]"), ("Tuteur en entreprise", "[Nom]")])
    body += p("Objectif de la période", "Heading1") + p("[Une ou deux phrases : ce qui devait être terminé à cette date.]")
    body += p("Travaux et résultats", "Heading1")
    body += grid(["Travail", "Résultat vérifiable", "État"], [["[Tâche]", "[Ce qui peut être montré ou testé]", e] for e in ("Terminé", "En cours", "À faire")], [2700, 5138, 1800])
    body += p("Difficultés et décisions", "Heading1") + p("[Le problème, les solutions possibles et la décision attendue du tuteur ou de l’encadrant.]")
    body += p("Prochaine période", "Heading1") + bullets(["[Action et date prévue]", "[Action et date prévue]"], True)
    save("rapport-avancement.docx", "Modèle de rapport d’avancement", body + section(next_page=False), "Rapport d’avancement", True)


def report():
    body = letterhead() + p("[Filière]", "Centre", '<w:spacing w:before="200" w:after="1900"/>')
    body += p(run("RAPPORT DE STAGE", True, BLUE), "Centre") + p("[Titre du rapport]", "Couverture")
    body += p(run("[Stage effectué chez … · Ville]", size=26), "Centre", '<w:spacing w:after="3000"/>')

    def person(label, name, detail):
        return p(run(label, color=MUTED, size=18), "Cellule") + p(run(name, True, NAVY, 22), "Cellule") + p(run(detail, color=MUTED, size=18), "Cellule")

    side = {"top": (8, RULE)}
    half = WIDTH // 2
    body += table([half, half], [
        [(person("Réalisé par", "[Prénom NOM]", "[Année et filière]"), None, side), (person("Encadrement à l’ENSA", "[Pr. Prénom NOM]", "ENSA Khouribga"), None, side)],
        [(p("", "Cellule"), None, {}), (person("Tuteur en entreprise", "[Prénom NOM]", "[Entreprise]"), None, {})],
    ])
    body += p(run("Année universitaire", color=MUTED, size=18), "Centre", '<w:spacing w:before="700"/>') + p("[2026-2027]", "Ecole")
    body += '<w:p><w:r><w:br w:type="page"/></w:r></w:p>'
    toc = field('TOC \\o "1-2" \\h \\z \\u', "Clic droit sur cette ligne, puis « Mettre à jour les champs ».")
    body += p("Remerciements", "Rubrique") + p("[Quelques lignes.]") + p("Résumé", "Rubrique")
    body += p("[Dix lignes : le besoin, la méthode, le résultat et sa limite principale. Mots clés : …]")
    body += p("Table des matières", "Rubrique") + p(toc) + '<w:p><w:r><w:br w:type="page"/></w:r></w:p>'
    chapters = [
        ("1. Entreprise et contexte", "[Activité, service d’accueil, situation avant le stage.]"),
        ("2. Besoin et objectifs", "[Qui a besoin de quoi, périmètre retenu, ce qui est exclu.]"),
        ("3. Analyse et conception", "[Choix étudiés, critères, solution retenue. Placez les grands schémas sur la page horizontale suivante.]"),
    ]
    for title, text in chapters:
        body += p(title, "Heading1") + p(text)
    body += p("", None, section(first=True))
    body += p("Schéma en pleine page", "Heading2") + p("[Insérez ici un diagramme large. Cette page est en orientation paysage.]")
    body += table([LANDSCAPE], [[(p("", "Cellule", '<w:spacing w:before="2400" w:after="2400"/>'), TINT, {})]])
    body += p("Figure 1. [Ce que montre le schéma]", "Legende") + p("", None, section(True))
    body += p("4. Réalisation", "Heading1") + p("[Étapes, difficultés rencontrées, captures utiles.]")
    body += p("5. Vérification et résultats", "Heading1")
    body += grid(["Attendu", "Preuve", "État"], [["[Objectif]", "[Test, mesure ou démonstration]", e] for e in ("Atteint", "Partiel")], [3000, 4838, 1800])
    body += p("6. Bilan et limites", "Heading1") + p("[Ce qui fonctionne, ce qui reste à faire, ce que vous avez appris.]")
    body += p("Bibliographie", "Heading1") + bullets(["[Auteur, titre, éditeur ou site, date de consultation]"], True)
    save("rapport-stage.docx", "Modèle de rapport de stage", body + section(), "Rapport de stage", True)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for build in (cv, letter, progress, report):
        build()
    for f in sorted(OUT.glob("*.docx")):
        print(f.relative_to(ROOT), f.stat().st_size)
