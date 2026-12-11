#!/usr/bin/env python3
"""Compara os relatórios XML do JaCoCo dos testes existentes, do Randoop e da união."""

from __future__ import annotations

import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

PREFIX = "ufcg/software/engineering/trip/share/"


def load(path: Path) -> dict:
    root = ET.parse(path).getroot()
    classes: dict[str, dict] = {}
    for package in root.findall("package"):
        for clazz in package.findall("class"):
            name = clazz.get("name", "")
            counters = {c.get("type"): _counters(c) for c in clazz.findall("counter")}
            methods = {}
            for method in clazz.findall("method"):
                key = method.get("name", "") + method.get("desc", "")
                methods[key] = {
                    "name": method.get("name", ""),
                    "desc": method.get("desc", ""),
                    "counters": {c.get("type"): _counters(c) for c in method.findall("counter")},
                }
            classes[name] = {"counters": counters, "methods": methods}
    return classes


def _counters(element: ET.Element) -> tuple[int, int]:
    return int(element.get("covered", 0)), int(element.get("missed", 0))


def _percent(covered: int, total: int) -> float:
    return 100.0 * covered / total if total else 0.0


def _pct(counter: tuple[int, int] | None) -> float:
    if not counter:
        return 0.0
    return _percent(counter[0], counter[0] + counter[1])


def _fmt(counter: tuple[int, int] | None) -> str:
    if not counter:
        return "-"
    covered, missed = counter
    total = covered + missed
    return f"{covered}/{total} ({_percent(covered, total):.1f}%)"


def _delta(a: float, b: float) -> str:
    value = b - a
    return f"{value:+.1f} pp"


def _short(name: str) -> str:
    name = name.replace(PREFIX, "").replace("/", ".")
    return name


def _method_label(method: dict) -> str:
    name = method["name"]
    if name == "<init>":
        return "<init>"
    if name == "<clinit>":
        return "<clinit>"
    return name


def _table(headers: list[str], rows: list[list[str]]) -> str:
    lines = ["| " + " | ".join(headers) + " |"]
    lines.append("|" + "|".join("---" for _ in headers) + "|")
    for row in rows:
        lines.append("| " + " | ".join(row) + " |")
    return "\n".join(lines)


def load_classlist(path: Path | None) -> set[str]:
    if not path or not path.is_file():
        return set()
    return {
        line.strip().replace(".", "/")
        for line in path.read_text(encoding="utf-8").splitlines()
        if line.strip()
    }


def _totals(data: dict, allowed: set[str] | None = None) -> dict[str, tuple[int, int]]:
    total = {kind: (0, 0) for kind in ("LINE", "BRANCH", "METHOD", "CLASS")}
    for name, clazz in data.items():
        if allowed is not None and name not in allowed:
            continue
        for kind in total:
            counter = clazz["counters"].get(kind)
            if counter:
                total[kind] = (
                    total[kind][0] + counter[0],
                    total[kind][1] + counter[1],
                )
    return total


def _summary_rows(suites: list[tuple[str, dict]]) -> list[list[str]]:
    rows = []
    for label, data in suites:
        total = _totals(data)
        rows.append(
            [
                label,
                _fmt(total["LINE"]),
                _fmt(total["BRANCH"]),
                _fmt(total["METHOD"]),
                _fmt(total["CLASS"]),
            ]
        )
    return rows


def _diff_rows(existing: dict, union: dict, allowed: set[str] | None = None) -> list[list[str]]:
    rows = []
    for kind, label in (
        ("LINE", "Linhas"),
        ("BRANCH", "Ramos"),
        ("METHOD", "Métodos"),
        ("CLASS", "Classes"),
    ):
        e_c, e_m = _totals(existing, allowed)[kind]
        u_c, u_m = _totals(union, allowed)[kind]
        rows.append(
            [
                label,
                f"+{u_c - e_c} cobertos",
                _delta(_percent(e_c, e_c + e_m), _percent(u_c, u_c + u_m)),
            ]
        )
    return rows


def build(
    existing_path: Path,
    randoop_path: Path,
    union_path: Path,
    classlist_path: Path | None = None,
) -> str:
    existing = load(existing_path)
    randoop = load(randoop_path)
    union = load(union_path)
    target_classes = load_classlist(classlist_path)

    names = sorted(set(existing) | set(randoop) | set(union))
    out: list[str] = ["# Comparação de cobertura JaCoCo", ""]

    out.append("## Resumo geral")
    out.append("")
    out.append(
        _table(
            ["Conjunto", "Linhas", "Ramos", "Métodos", "Classes"],
            _summary_rows(
                [
                    ("Testes existentes", existing),
                    ("Randoop", randoop),
                    ("União", union),
                ]
            ),
        )
    )
    out.append("")

    out.append("### Diferenças (união - existentes)")
    out.append("")
    out.append(
        _table(
            ["Métrica", "Ganho absoluto", "Ganho percentual"],
            _diff_rows(existing, union),
        )
    )
    out.append("")

    if target_classes:
        out.append("## Escopo das classes-alvo do Randoop")
        out.append("")
        scope_rows = []
        for label, data in (
            ("Testes existentes", existing),
            ("Randoop", randoop),
            ("União", union),
        ):
            total = _totals(data, target_classes)
            scope_rows.append(
                [
                    label,
                    _fmt(total["LINE"]),
                    _fmt(total["BRANCH"]),
                    _fmt(total["METHOD"]),
                    _fmt(total["CLASS"]),
                ]
            )
        out.append(
            _table(
                ["Conjunto", "Linhas", "Ramos", "Métodos", "Classes"],
                scope_rows,
            )
        )
        out.append("")
        out.append("### Diferenças no escopo das classes-alvo (união - existentes)")
        out.append("")
        out.append(
            _table(
                ["Métrica", "Ganho absoluto", "Ganho percentual"],
                _diff_rows(existing, union, target_classes),
            )
        )
        out.append("")

    gained_lines = []
    new_classes = []
    for name in names:
        e_counter = existing.get(name, {}).get("counters", {}).get("LINE")
        r_counter = randoop.get(name, {}).get("counters", {}).get("LINE")
        u_counter = union.get(name, {}).get("counters", {}).get("LINE")
        e_pct, r_pct, u_pct = _pct(e_counter), _pct(r_counter), _pct(u_counter)
        if e_counter and r_counter and e_counter[0] == 0 and r_counter[0] > 0:
            new_classes.append((_short(name), _fmt(e_counter), _fmt(r_counter), _fmt(u_counter)))
        if u_pct > e_pct + 1e-9:
            gained_lines.append(
                (
                    _short(name),
                    _fmt(e_counter),
                    _fmt(r_counter),
                    _fmt(u_counter),
                    _delta(e_pct, u_pct),
                )
            )

    out.append("## Classes que ganharam cobertura de linhas com o Randoop")
    out.append("")
    if gained_lines:
        out.append(
            _table(
                ["Classe", "Existentes", "Randoop", "União", "Delta (união)"],
                gained_lines,
            )
        )
    else:
        out.append("Nenhuma classe ganhou cobertura de linhas.")
    out.append("")

    out.append("## Classes sem cobertura nos testes existentes e cobertas pelo Randoop")
    out.append("")
    if new_classes:
        out.append(
            _table(
                ["Classe", "Existentes", "Randoop", "União"],
                new_classes,
            )
        )
    else:
        out.append("Nenhuma classe foi coberta exclusivamente pelo Randoop.")
    out.append("")

    new_methods = []
    for name in names:
        e_methods = existing.get(name, {}).get("methods", {})
        r_methods = randoop.get(name, {}).get("methods", {})
        u_methods = union.get(name, {}).get("methods", {})
        for key, method in e_methods.items():
            e_counter = method["counters"].get("LINE")
            r_counter = r_methods.get(key, {}).get("counters", {}).get("LINE")
            u_counter = u_methods.get(key, {}).get("counters", {}).get("LINE")
            if e_counter and u_counter and e_counter[0] == 0 and u_counter[0] > 0:
                new_methods.append(
                    [
                        _short(name),
                        _method_label(method),
                        _fmt(e_counter),
                        _fmt(r_counter),
                        _fmt(u_counter),
                    ]
                )

    out.append("## Métodos cobertos pelos testes gerados")
    out.append("")
    if new_methods:
        out.append(
            _table(
                ["Classe", "Método", "Existentes", "Randoop", "União"],
                new_methods,
            )
        )
    else:
        out.append("Nenhum método foi coberto exclusivamente pelo Randoop.")
    out.append("")

    new_branches = []
    for name in names:
        e_methods = existing.get(name, {}).get("methods", {})
        u_methods = union.get(name, {}).get("methods", {})
        for key, method in e_methods.items():
            e_counter = method["counters"].get("BRANCH")
            u_counter = u_methods.get(key, {}).get("counters", {}).get("BRANCH")
            if not e_counter or not u_counter:
                continue
            if u_counter[0] > e_counter[0]:
                new_branches.append(
                    [
                        _short(name),
                        _method_label(method),
                        f"{e_counter[0]}/{e_counter[0] + e_counter[1]}",
                        f"{u_counter[0]}/{u_counter[0] + u_counter[1]}",
                    ]
                )

    out.append("## Ramos adicionais cobertos pela união")
    out.append("")
    if new_branches:
        out.append(
            _table(
                ["Classe", "Método", "Existentes", "União"],
                new_branches,
            )
        )
    else:
        out.append("Nenhum ramo adicional foi coberto.")
    out.append("")

    full_rows = []
    for name in names:
        e_counter = existing.get(name, {}).get("counters", {}).get("LINE")
        r_counter = randoop.get(name, {}).get("counters", {}).get("LINE")
        u_counter = union.get(name, {}).get("counters", {}).get("LINE")
        if not any((e_counter, r_counter, u_counter)):
            continue
        full_rows.append(
            [
                _short(name),
                _fmt(e_counter),
                _fmt(r_counter),
                _fmt(u_counter),
                _delta(_pct(e_counter), _pct(u_counter)),
            ]
        )
    out.append("## Cobertura de linhas por classe")
    out.append("")
    out.append(
        _table(
            ["Classe", "Existentes", "Randoop", "União", "Delta (união)"],
            full_rows,
        )
    )
    out.append("")
    return "\n".join(out)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--existing", default="target/site/jacoco/jacoco.xml")
    parser.add_argument("--randoop", default="target/site/jacoco-randoop/jacoco.xml")
    parser.add_argument("--union", default="target/site/jacoco-union/jacoco.xml")
    parser.add_argument("--classlist", default="scripts/randoop-classes.txt")
    parser.add_argument("--output", default="target/randoop/comparison.md")
    args = parser.parse_args()

    paths = [Path(args.existing), Path(args.randoop), Path(args.union)]
    for path in paths:
        if not path.is_file():
            print(f"erro: relatório não encontrado: {path}", file=sys.stderr)
            return 1

    report = build(*paths, Path(args.classlist))
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(report, encoding="utf-8")
    print(report)
    print(f"\nRelatório gravado em {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
