#!/usr/bin/env python3
"""Variables reçues par chaque service du Compose de production.

Chaque service doit recevoir exactement ce qu'il lit : les variables de son application.yaml (et des
fichiers importés) pour les services Java, celles lues par le serveur pour la vitrine, rien pour les
sites statiques. Demande PyYAML.

    tests/deploiement/variables.py
"""

import pathlib
import re
import sys

import yaml

RACINE = pathlib.Path(__file__).resolve().parents[2]
JAVA = {
    "gateway": "gateway",
    "identity": "identity",
    "commerce": "commerce",
    "payments": "payments",
    "notifications": "notifications",
}
STATIQUES = ("backoffice", "admin", "landing")
# Variables lues par Spring sans apparaître dans un application.yaml (butiki.env.example).
EN_PLUS = {
    "identity": {"SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE"},
    "notifications": {"SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE"},
}
# Fixées à la construction de l'image ou par Node, jamais par le Compose.
CONSTRUCTION = re.compile(r"NODE_ENV|NEXT_OUTPUT|NEXT_PUBLIC_.*")
REFERENCE = re.compile(r"\$\{([A-Z][A-Z0-9_]*)")

erreurs = []


def sans_commentaires(chemin):
    return "\n".join(
        ligne for ligne in chemin.read_text().splitlines() if not ligne.lstrip().startswith(("#", "//", "*"))
    )


def variables_yaml(chemin):
    texte = sans_commentaires(chemin)
    noms = set(REFERENCE.findall(texte))
    for importe in re.findall(r"classpath:([\w.-]+\.ya?ml)", texte):
        trouves = list(RACINE.glob(f"services/*/src/main/resources/{importe}"))
        if not trouves:
            erreurs.append(f"{chemin} importe {importe}, introuvable")
        for autre in trouves:
            noms |= variables_yaml(autre)
    return noms


def variables_java(service):
    dossier = RACINE / "services" / JAVA[service]
    configurations = [
        chemin
        for chemin in dossier.glob("**/src/main/resources/application*.y*ml")
        if "target" not in chemin.parts
    ]
    if not configurations:
        erreurs.append(f"{service} : aucun application.yaml sous {dossier}")
    noms = {"SPRING_PROFILES_ACTIVE"} | EN_PLUS.get(service, set())
    for chemin in configurations:
        noms |= variables_yaml(chemin)
    for chemin in dossier.glob("**/src/main/java/**/*.java"):
        texte = chemin.read_text()
        noms |= set(REFERENCE.findall(texte))
        noms |= set(re.findall(r'getenv\("([A-Z][A-Z0-9_]*)"\)', texte))
    return noms


def variables_vitrine():
    noms = set()
    for base in ("apps/vitrine", "packages"):
        for chemin in (RACINE / base).rglob("*"):
            if chemin.suffix not in {".ts", ".tsx", ".js", ".mjs"}:
                continue
            if {"node_modules", ".next", "dist", "coverage"} & set(chemin.parts) or ".test." in chemin.name:
                continue
            texte = chemin.read_text()
            noms |= set(re.findall(r"process\.env\.([A-Z][A-Z0-9_]*)", texte))
            noms |= set(re.findall(r"process\.env\[[\"']([A-Z][A-Z0-9_]*)", texte))
    return {nom for nom in noms if not CONSTRUCTION.fullmatch(nom)}


compose = yaml.safe_load((RACINE / "infra/prod/compose.yaml").read_text())
services = compose["services"]

for nom, service in services.items():
    if "env_file" in service:
        erreurs.append(f"{nom} : env_file interdit, lister les variables sous « environment »")

attendu = {service: variables_java(service) for service in JAVA}
attendu["vitrine"] = variables_vitrine()
attendu.update({service: set() for service in STATIQUES})

interpolees = set()
for nom_service, variables in attendu.items():
    for couleur in ("bleu", "vert"):
        nom = f"{nom_service}-{couleur}"
        if nom not in services:
            erreurs.append(f"{nom} : service absent du Compose")
            continue
        recu = services[nom].get("environment") or {}
        for manquante in sorted(variables - set(recu)):
            erreurs.append(f"{nom} : {manquante} est lue mais n'est pas transmise")
        for superflue in sorted(set(recu) - variables):
            erreurs.append(f"{nom} : {superflue} est transmise mais n'est pas lue")
        # Une valeur ne reprend que sa propre variable : un secret ne change pas de nom en route.
        permises = {
            "DB_PASSWORD": {f"DB_PASSWORD_{nom_service.upper()}"},
        }
        for cle, valeur in recu.items():
            for reference in REFERENCE.findall(str(valeur)):
                if reference not in permises.get(cle, {cle, "ROOT_DOMAIN"}):
                    erreurs.append(f"{nom} : {cle} reprend la variable {reference}")
        if "DB_PASSWORD" in variables:
            if recu.get("DB_USER") != f"{nom_service}_app":
                erreurs.append(f"{nom} : DB_USER doit valoir {nom_service}_app")
            if f"DB_PASSWORD_{nom_service.upper()}" not in str(recu.get("DB_PASSWORD")):
                erreurs.append(f"{nom} : DB_PASSWORD doit venir de DB_PASSWORD_{nom_service.upper()}")

# Le fichier d'exemple et le Compose se correspondent.
texte_compose = sans_commentaires(RACINE / "infra/prod/compose.yaml")
interpolees = set(REFERENCE.findall(texte_compose))
transmises = {cle for service in services.values() for cle in (service.get("environment") or {})}
exemple = (RACINE / "infra/prod/butiki.env.example").read_text()
declarees = set(re.findall(r"^#? ?([A-Z][A-Z0-9_]*)=", exemple, re.MULTILINE))
for nom in sorted(declarees - transmises - interpolees):
    erreurs.append(f"butiki.env.example : {nom} n'arrive à aucun service")
obligatoires = set(re.findall(r"\$\{([A-Z][A-Z0-9_]*):\?", texte_compose))
for nom in sorted(obligatoires - set(re.findall(r"^([A-Z][A-Z0-9_]*)=", exemple, re.MULTILINE))):
    erreurs.append(f"butiki.env.example : {nom}, obligatoire dans le Compose, doit y figurer")

if erreurs:
    print("\n".join(erreurs), file=sys.stderr)
    sys.exit(1)
for nom_service, variables in attendu.items():
    print(f"ok : {nom_service} ({len(variables)} variables)")
