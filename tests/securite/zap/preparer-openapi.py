#!/usr/bin/env python3
"""Prépare un contrat OpenAPI pour ZAP : adresse de la passerelle locale et données de démonstration.

Usage : preparer-openapi.py contrat.json boutique.json sortie.json

Sans cela, les routes publiques seraient appelées avec une boutique inventée et ne répondraient que 404.
"""

import json
import sys

GATEWAY = "http://localhost:8080"


def fill(operation, values):
    """Donne aux paramètres de chemin connus la valeur de la boutique de démonstration."""
    for parameter in operation.get("parameters", []):
        if parameter.get("in") == "path" and parameter.get("name") in values:
            parameter["example"] = values[parameter["name"]]


def main(source, shop_path, target):
    with open(source, encoding="utf-8") as file:
        contract = json.load(file)
    with open(shop_path, encoding="utf-8") as file:
        shop = json.load(file)
    values = {"slug": shop["slug"], "productId": shop["products"][0]["id"]}
    contract["servers"] = [{"url": GATEWAY}]
    for path in contract["paths"].values():
        fill(path, values)
        for operation in path.values():
            if isinstance(operation, dict):
                fill(operation, values)
    with open(target, "w", encoding="utf-8") as file:
        json.dump(contract, file)


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
