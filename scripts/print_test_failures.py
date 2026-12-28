"""Affiche dans le log de la CI les tests JUnit en échec (rapports XML), avec le début de la trace."""
import pathlib
import sys
import xml.etree.ElementTree as ET

root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
for report in root.rglob("*.xml"):
    try:
        tree = ET.parse(report)
    except ET.ParseError:
        continue
    for case in tree.getroot().iter("testcase"):
        for failure in list(case.findall("failure")) + list(case.findall("error")):
            name = f'{case.get("classname")}.{case.get("name")}'
            print(f"::error::{name}: {failure.get('message', '')[:300]}")
            lines = (failure.text or "").splitlines()
            print("\n".join(lines[:25]))
            # Causes et exceptions supprimées (ex. coroutine qui a échoué pendant le test précédent).
            for i, line in enumerate(lines[25:], start=25):
                if line.lstrip().startswith(("Caused by:", "Suppressed:")):
                    print("\n".join(lines[i:i + 8]))
