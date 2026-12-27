#!/usr/bin/env python3
"""Résumé de la couverture JaCoCo par fichier : total, puis les fichiers qui manquent le plus de lignes.

Usage : python3 scripts/coverage_summary.py app/build/reports/coverage/test/debug/report.xml [nombre]
"""
import sys
import xml.etree.ElementTree as ET


def counter(node, kind):
    for c in node.findall("counter"):
        if c.get("type") == kind:
            return int(c.get("missed")), int(c.get("covered"))
    return 0, 0


def main(path, top):
    root = ET.parse(path).getroot()
    rows = []
    for package in root.iter("package"):
        for source in package.findall("sourcefile"):
            missed, covered = counter(source, "LINE")
            if missed + covered:
                rows.append((missed, covered, f'{package.get("name")}/{source.get("name")}'))
    missed, covered = counter(root, "LINE")
    total = missed + covered
    print(f"Couverture des lignes : {100 * covered / total:.1f} % ({covered}/{total})")
    print(f"{'manquées':>8} {'couv.':>6}  fichier")
    for m, c, name in sorted(rows, reverse=True)[:top]:
        print(f"{m:>8} {100 * c / (m + c):>5.0f}%  {name}")


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 40)
