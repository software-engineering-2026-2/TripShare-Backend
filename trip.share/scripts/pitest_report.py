#!/usr/bin/env python3
"""Gera um resumo em Markdown a partir do relatório XML do PIT."""

from __future__ import annotations

import argparse
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from pathlib import Path

PREFIX = "ufcg.software.engineering.trip.share."


def text(mutation: ET.Element, tag: str) -> str:
    element = mutation.find(tag)
    return element.text if element is not None and element.text else ""


def short_class(name: str) -> str:
    return name.replace(PREFIX, "")


def status_of(mutation: ET.Element) -> str:
    return mutation.get("status", "UNKNOWN")


def pct(numerator: int, denominator: int) -> str:
    return f"{100.0 * numerator / denominator:.1f}%" if denominator else "0,0%"


def table(headers: list[str], rows: list[list[str]]) -> str:
    lines = ["| " + " | ".join(headers) + " |"]
    lines.append("|" + "|".join("---" for _ in headers) + "|")
    for row in rows:
        lines.append("| " + " | ".join(row) + " |")
    return "\n".join(lines)


def build(xml_path: Path) -> str:
    root = ET.parse(xml_path).getroot()
    mutations = list(root.findall("mutation"))

    statuses = Counter(status_of(m) for m in mutations)
    total = len(mutations)
    killed = statuses["KILLED"]
    survived = statuses["SURVIVED"]
    no_coverage = statuses["NO_COVERAGE"]
    timed_out = statuses["TIMED_OUT"]
    non_viable = statuses["NON_VIABLE"]
    memory_error = statuses["MEMORY_ERROR"]
    run_error = statuses["RUN_ERROR"]
    valid = total - non_viable - memory_error - run_error
    strength_denominator = killed + survived

    out = ["# Resumo do PIT Mutation Testing", ""]
    out.append(f"Relatório XML: `{xml_path}`")
    out.append("")
    out.append("## Totais")
    out.append("")
    out.append(
        table(
            ["Categoria", "Quantidade"],
            [
                ["Mutantes gerados", str(total)],
                ["KILLED", str(killed)],
                ["SURVIVED", str(survived)],
                ["NO_COVERAGE", str(no_coverage)],
                ["TIMED_OUT", str(timed_out)],
                ["NON_VIABLE", str(non_viable)],
                ["MEMORY_ERROR", str(memory_error)],
                ["RUN_ERROR", str(run_error)],
            ],
        )
    )
    out.append("")
    out.append("## Métricas")
    out.append("")
    out.append(
        table(
            ["Métrica", "Valor"],
            [
                ["Mutation Score (killed / válidos)", pct(killed, valid)],
                ["Mutation Coverage (killed / gerados)", pct(killed, total)],
                ["Test Strength (killed / (killed + survived))", pct(killed, strength_denominator)],
                ["Mutantes válidos", str(valid)],
            ],
        )
    )
    out.append("")
    out.append(
        "Definição adotada: mutantes válidos excluem `NON_VIABLE`, `MEMORY_ERROR` e "
        "`RUN_ERROR`. Nesta execução essas categorias ficaram em zero, então o denominador "
        f"válido é {valid}."
    )
    out.append("")

    by_class: dict[str, Counter] = defaultdict(Counter)
    by_mutator: Counter = Counter()
    for mutation in mutations:
        by_class[text(mutation, "mutatedClass")][status_of(mutation)] += 1
        by_mutator[text(mutation, "mutator").split(".")[-1]] += 1

    out.append("## Mutantes por classe")
    out.append("")
    rows = []
    for cls, counts in sorted(
        by_class.items(),
        key=lambda item: (-(item[1]["SURVIVED"] + item[1]["NO_COVERAGE"]), item[0]),
    ):
        class_total = sum(counts.values())
        rows.append(
            [
                short_class(cls),
                str(class_total),
                str(counts["KILLED"]),
                str(counts["SURVIVED"]),
                str(counts["NO_COVERAGE"]),
                pct(counts["KILLED"], class_total),
            ]
        )
    out.append(table(["Classe", "Total", "Killed", "Survived", "No coverage", "Score"], rows))
    out.append("")

    out.append("## Mutantes por operador")
    out.append("")
    out.append(
        table(
            ["Operador", "Quantidade"],
            [[name, str(count)] for name, count in by_mutator.most_common()],
        )
    )
    out.append("")

    out.append("## Mutantes sobreviventes")
    out.append("")
    survivors = [m for m in mutations if status_of(m) == "SURVIVED"]
    if survivors:
        rows = []
        for mutation in survivors:
            rows.append(
                [
                    short_class(text(mutation, "mutatedClass")),
                    text(mutation, "mutatedMethod"),
                    text(mutation, "lineNumber"),
                    text(mutation, "description"),
                    text(mutation, "mutator").split(".")[-1],
                ]
            )
        out.append(table(["Classe", "Método", "Linha", "Mutação", "Operador"], rows))
    else:
        out.append("Nenhum mutante sobrevivente.")
    out.append("")

    out.append("## Mutantes sem cobertura")
    out.append("")
    uncovered: dict[tuple[str, str], Counter] = defaultdict(Counter)
    for mutation in mutations:
        if status_of(mutation) == "NO_COVERAGE":
            key = (text(mutation, "mutatedClass"), text(mutation, "mutatedMethod"))
            uncovered[key][text(mutation, "description")] += 1
    if uncovered:
        rows = []
        for (cls, method), descriptions in sorted(
            uncovered.items(), key=lambda item: (-sum(item[1].values()), item[0])
        ):
            rows.append(
                [
                    short_class(cls),
                    method,
                    str(sum(descriptions.values())),
                    "; ".join(f"{description} ({count})" for description, count in descriptions.most_common()),
                ]
            )
        out.append(table(["Classe", "Método", "Mutantes", "Descrições"], rows))
    else:
        out.append("Nenhum mutante sem cobertura.")
    out.append("")
    return "\n".join(out)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--xml", default="target/pit-reports/mutations.xml")
    parser.add_argument("--output", default="target/pit-reports/summary.md")
    args = parser.parse_args()

    xml_path = Path(args.xml)
    if not xml_path.is_file():
        print(f"erro: relatório não encontrado: {xml_path}", file=sys.stderr)
        return 1

    report = build(xml_path)
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(report, encoding="utf-8")
    print(report)
    print(f"\nResumo gravado em {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
