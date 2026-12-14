"""Génère les tableaux LaTeX du rapport à partir de docs/TRACABILITE.md.

Usage, depuis la racine du projet :
    python -I docs/rapport-latex/outils/generer_tables.py

Sorties : docs/rapport-latex/generes/*.tex (fichiers régénérés à chaque exécution).
"""
import os
import re
import sys

RACINE = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
SOURCE = os.path.join(RACINE, 'docs', 'TRACABILITE.md')
SORTIE = os.path.join(RACINE, 'docs', 'rapport-latex', 'generes')

MODULES = {
    '1': 'Comptes, profils et sécurité',
    '2': 'Gestion des offres',
    '3': 'Candidatures et entretiens',
    '4': 'Conventions de stage',
    '5': 'Encadrement et suivi du stage',
    '6': 'Soutenances et notes',
    '7': 'Notifications et tableaux de bord',
}

DOMAINES_RG = [
    (1, 6, 'Comptes et sécurité'),
    (7, 14, 'Offres'),
    (15, 24, 'Candidatures'),
    (25, 32, 'Conventions et encadrement'),
    (33, 38, 'Suivi et évaluation'),
    (39, 43, 'Soutenances et notes'),
    (44, 48, 'Transversal'),
]

TEST = re.compile(r'\b([A-Z][A-Za-z]+(?:IT|Test))\b')
REMPLACEMENTS = {
    '\\': r'\textbackslash{}', '&': r'\&', '%': r'\%', '$': r'\$', '#': r'\#',
    '_': r'\_', '{': r'\{', '}': r'\}', '~': r'\textasciitilde{}', '^': r'\textasciicircum{}',
}
SYMBOLES = {
    '→': r'$\rightarrow$', '←': r'$\leftarrow$', '≥': r'$\geq$', '≤': r'$\leq$',
    '×': r'$\times$', '≠': r'$\neq$', '…': r'\ldots{}', '\u202f': '~', '\u00a0': '~',
}


def echapper(texte):
    """Échappe un texte Markdown simple ; le code entre accents graves passe en \\texttt."""
    morceaux = re.split(r'(`[^`]*`)', texte)
    rendu = []
    for m in morceaux:
        code = m.startswith('`') and m.endswith('`') and len(m) >= 2
        if code:
            m = m[1:-1]
        m = ''.join(REMPLACEMENTS.get(c, c) for c in m)
        for s, r in SYMBOLES.items():
            m = m.replace(s, r)
        if not code:
            m = re.sub(r'\[([^\]]+)\]\([^)]+\)', r'\1', m)      # liens Markdown -> texte
            m = re.sub(r'\*\*([^*]+)\*\*', r'\\textbf{\1}', m)
        rendu.append(r'\texttt{' + m + '}' if code else m)
    return ''.join(rendu)


def lignes(prefixe):
    resultat = []
    with open(SOURCE, encoding='utf-8') as f:
        for ligne in f:
            if re.match(r'^\| ' + prefixe + r'\d', ligne):
                cellules = [c.strip() for c in ligne.strip().strip('|').split('|')]
                resultat.append(cellules)
    return resultat


def statut(texte):
    couleur = 'ok' if texte.lower().startswith('conforme') else 'attente'
    return r'\statut{' + couleur + '}{' + echapper(texte) + '}'


def tests_de(preuve):
    vus = []
    for t in TEST.findall(preuve):
        if t not in vus:
            vus.append(t)
    return ', '.join(vus) if vus else ('Playwright' if 'Playwright' in preuve or 'e2e' in preuve else '—')


def ecrire(nom, contenu):
    os.makedirs(SORTIE, exist_ok=True)
    chemin = os.path.join(SORTIE, nom)
    with open(chemin, 'w', encoding='utf-8', newline='\n') as f:
        f.write('% Fichier généré par outils/generer_tables.py depuis docs/TRACABILITE.md : ne pas modifier.\n')
        f.write(contenu)
    print('écrit', os.path.relpath(chemin, RACINE))


def main():
    fonctions = lignes('F')
    regles = lignes('RG')
    if len(fonctions) != 36 or len(regles) != 48:
        sys.exit(f'Matrice inattendue : {len(fonctions)} F et {len(regles)} RG')

    # Chapitre 2 : fonctionnalités par module.
    blocs = []
    for num, titre in MODULES.items():
        rangs = [c for c in fonctions if c[0].startswith('F' + num + '.')]
        corps = '\n'.join(f'{echapper(c[0])} & {echapper(c[2])} & {statut(c[5])} \\\\' for c in rangs)
        blocs.append(
            '\\begin{xltabular}{\\linewidth}{@{}l X l@{}}\n'
            f'\\caption{{Module {num} -- {titre}}}\\label{{tab:module{num}}}\\\\\n'
            '\\toprule\n\\textbf{Réf.} & \\textbf{Fonctionnalité} & \\textbf{Statut} \\\\\n\\midrule\n\\endfirsthead\n'
            '\\toprule\n\\textbf{Réf.} & \\textbf{Fonctionnalité} & \\textbf{Statut} \\\\\n\\midrule\n\\endhead\n'
            f'{corps}\n\\bottomrule\n\\end{{xltabular}}\n')
    ecrire('fonctionnalites.tex', '\n'.join(blocs))

    # Annexe A : matrice des fonctionnalités.
    corps = '\n'.join(
        f'{echapper(c[0])} & {echapper(c[1])} & {echapper(c[3])} & {echapper(tests_de(c[4]))} & {statut(c[5])} \\\\'
        for c in fonctions)
    ecrire('tracabilite-f.tex',
           '\\begin{xltabular}{\\linewidth}{@{}l c >{\\raggedright\\arraybackslash}p{4.2cm} X l@{}}\n'
           '\\caption{Traçabilité des 36 fonctionnalités}\\label{tab:trace-f}\\\\\n'
           '\\toprule\n\\textbf{Réf.} & \\textbf{Page} & \\textbf{Tâche, diagramme, scénario} & \\textbf{Preuves automatisées} & \\textbf{Statut} \\\\\n\\midrule\n\\endfirsthead\n'
           '\\toprule\n\\textbf{Réf.} & \\textbf{Page} & \\textbf{Tâche, diagramme, scénario} & \\textbf{Preuves automatisées} & \\textbf{Statut} \\\\\n\\midrule\n\\endhead\n'
           f'{corps}\n\\bottomrule\n\\end{{xltabular}}\n')

    # Annexe A : matrice des règles, regroupées par domaine.
    lignes_rg = []
    for debut, fin, titre in DOMAINES_RG:
        lignes_rg.append(f'\\multicolumn{{4}}{{@{{}}l}}{{\\textcolor{{ensableu}}{{\\textbf{{RG{debut}--RG{fin} · {titre}}}}}}} \\\\[2pt]')
        for c in regles:
            n = int(c[0][2:])
            if debut <= n <= fin:
                lignes_rg.append(f'{echapper(c[0])} & {echapper(c[2])} & {echapper(tests_de(c[4]))} & {statut(c[5])} \\\\')
        lignes_rg.append('\\midrule')
    lignes_rg[-1] = '\\bottomrule'
    ecrire('tracabilite-rg.tex',
           '\\begin{xltabular}{\\linewidth}{@{}l X >{\\raggedright\\arraybackslash}p{4.1cm} l@{}}\n'
           '\\caption{Traçabilité des 48 règles de gestion}\\label{tab:trace-rg}\\\\\n'
           '\\toprule\n\\textbf{Réf.} & \\textbf{Règle de gestion (énoncé)} & \\textbf{Tests} & \\textbf{Statut} \\\\\n\\midrule\n\\endfirsthead\n'
           '\\toprule\n\\textbf{Réf.} & \\textbf{Règle de gestion (énoncé)} & \\textbf{Tests} & \\textbf{Statut} \\\\\n\\midrule\n\\endhead\n'
           + '\n'.join(lignes_rg) + '\n\\end{xltabular}\n')

    conformes_f = sum(1 for c in fonctions if c[5].lower().startswith('conforme'))
    conformes_rg = sum(1 for c in regles if c[5].lower().startswith('conforme'))
    ecrire('compteurs.tex',
           f'\\newcommand{{\\nbFonctionsConformes}}{{{conformes_f}}}\n'
           f'\\newcommand{{\\nbReglesConformes}}{{{conformes_rg}}}\n')


if __name__ == '__main__':
    main()
