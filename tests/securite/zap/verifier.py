#!/usr/bin/env python3
"""Lit les rapports JSON de ZAP et échoue s'il reste une alerte de risque élevé.

Usage : verifier.py regles.tsv rapport.json [rapport.json...]

Un rapport absent ou illisible est un échec : une analyse qui n'a rien produit n'a rien vérifié.
"""

import json
import sys

HIGH = "3"
LEVELS = {"3": "élevé", "2": "moyen", "1": "faible", "0": "information"}


def ignored_rules(path):
    rules = {}
    with open(path, encoding="utf-8") as lines:
        for number, line in enumerate(lines, start=1):
            if not line.strip() or line.startswith("#"):
                continue
            columns = line.rstrip("\n").split("\t")
            if len(columns) != 3 or columns[1] != "IGNORE" or not columns[2].strip():
                sys.exit(f"{path}, ligne {number} : attendu « identifiant<tab>IGNORE<tab>raison »")
            rules[columns[0]] = columns[2]
    return rules


def alerts(path):
    with open(path, encoding="utf-8") as report:
        sites = json.load(report)["site"]
    if not sites:
        raise ValueError("aucun site analysé")
    for site in sites:
        yield from site.get("alerts", [])


def main(rules_path, reports):
    ignored = ignored_rules(rules_path)
    failures = []
    print("## Analyse ZAP\n")
    print("| Rapport | Risque | Règle | Alerte | Occurrences |")
    print("| --- | --- | --- | --- | --- |")
    for path in reports:
        name = path.rsplit("/", 1)[-1]
        try:
            found = sorted(alerts(path), key=lambda a: a["riskcode"], reverse=True)
        except (OSError, ValueError, KeyError) as error:
            failures.append(f"{name} : rapport inexploitable ({error})")
            continue
        for alert in found:
            if alert["pluginid"] in ignored:
                continue
            instances = alert.get("instances", [])
            risk = LEVELS.get(alert["riskcode"], alert["riskcode"])
            print(f"| {name} | {risk} | {alert['pluginid']} | {alert['name']} | {len(instances)} |")
            if alert["riskcode"] == HIGH:
                where = instances[0].get("uri", "") if instances else ""
                failures.append(f"{name} : {alert['pluginid']} {alert['name']} {where}")
    if failures:
        print("\n" + "\n".join(f"- {failure}" for failure in failures))
        return 1
    print("\nAucune alerte de risque élevé.")
    return 0


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    sys.exit(main(sys.argv[1], sys.argv[2:]))
