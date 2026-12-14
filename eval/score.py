"""Score extraction runs against the checked test set.

Layout (see README.md):
    cases/<case_id>/expected.json      checked extraction (schema v1), written by a person
    runs/<engine>/<case_id>.json       extraction the pipeline produced from that engine's transcript

For every engine it scores customer names, hours and quantities (with unit), then applies
the go/no-go rule from CLAUDE.md: at least 9 of 10 cases fully correct.

    python score.py                    # all engines under runs/
    python score.py --engine whisper-large-v3 --verbose
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import dataclass, field
from difflib import SequenceMatcher
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCHEMA_PATH = HERE.parent / "pipeline" / "schema" / "extraction.schema.json"
GO_RATE = 0.9
GO_MIN_CASES = 10
ITEM_MATCH_THRESHOLD = 0.6
EPS = 1e-6


def norm(text: str | None) -> str:
    if text is None:
        return ""
    text = text.casefold().replace(",", ".")
    text = re.sub(r"[^\w.]+", " ", text)
    return re.sub(r"\s+", " ", text).strip()


def same_number(a, b) -> bool:
    if a is None or b is None:
        return a is None and b is None
    return abs(float(a) - float(b)) < EPS


@dataclass
class Tally:
    correct: int = 0
    total: int = 0

    def add(self, ok: bool) -> None:
        self.total += 1
        self.correct += int(ok)

    def __str__(self) -> str:
        return f"{self.correct}/{self.total}"


@dataclass
class CaseResult:
    case_id: str
    customers: Tally = field(default_factory=Tally)
    hours: Tally = field(default_factory=Tally)
    quantities: Tally = field(default_factory=Tally)
    errors: list[str] = field(default_factory=list)
    synthetic: bool = False  # made-up case: shown, but never counted for go/no-go

    @property
    def passed(self) -> bool:
        return not self.errors


def pair_by(expected: list, predicted: list, key, threshold: float = 1.0):
    """Greedy pairing by similarity of key(); returns (pairs, unmatched_expected, unmatched_predicted)."""
    candidates = sorted(
        (
            (SequenceMatcher(None, key(e), key(p)).ratio(), i, j)
            for i, e in enumerate(expected)
            for j, p in enumerate(predicted)
        ),
        reverse=True,
    )
    used_e, used_p, pairs = set(), set(), []
    for score, i, j in candidates:
        if score + EPS < threshold or i in used_e or j in used_p:
            continue
        used_e.add(i)
        used_p.add(j)
        pairs.append((expected[i], predicted[j]))
    rest_e = [e for i, e in enumerate(expected) if i not in used_e]
    rest_p = [p for j, p in enumerate(predicted) if j not in used_p]
    return pairs, rest_e, rest_p


def score_case(case_id: str, expected: dict, predicted: dict) -> CaseResult:
    r = CaseResult(case_id)
    cust = lambda j: norm(j.get("customer"))  # noqa: E731

    # Jobs pair on exact customer name; whatever is left pairs in order so hours/qty still get scored.
    pairs, rest_e, rest_p = pair_by(expected["jobs"], predicted["jobs"], cust)
    pairs += list(zip(rest_e, rest_p))
    for e in rest_e[len(rest_p):]:
        r.errors.append(f"job missing: {e.get('customer')!r}")
    for p in rest_p[len(rest_e):]:
        r.errors.append(f"extra job: {p.get('customer')!r}")

    for ej, pj in pairs:
        ok = cust(ej) == cust(pj)
        r.customers.add(ok)
        if not ok:
            r.errors.append(f"customer: expected {ej.get('customer')!r}, got {pj.get('customer')!r}")
        where = ej.get("customer")

        wpairs, we, wp = pair_by(ej["workers"], pj["workers"], lambda w: norm(w.get("name")))
        wpairs += list(zip(we, wp))
        for w in we[len(wp):]:
            r.hours.add(False)
            r.errors.append(f"[{where}] worker missing: {w.get('name')!r}")
        for w in wp[len(we):]:
            r.errors.append(f"[{where}] extra worker: {w.get('name')!r}")
        for ew, pw in wpairs:
            ok = same_number(ew.get("hours"), pw.get("hours"))
            r.hours.add(ok)
            if not ok:
                r.errors.append(f"[{where}] hours {ew.get('name')}: expected {ew.get('hours')}, got {pw.get('hours')}")

        mpairs, me, mp = pair_by(
            ej["materials"], pj["materials"], lambda m: norm(m.get("item")), ITEM_MATCH_THRESHOLD
        )
        for m in me:
            r.quantities.add(False)
            r.errors.append(f"[{where}] material missing: {m.get('item')!r}")
        for m in mp:
            r.errors.append(f"[{where}] extra material: {m.get('item')!r}")
        for em, pm in mpairs:
            ok = same_number(em.get("qty"), pm.get("qty")) and em.get("unit") == pm.get("unit")
            r.quantities.add(ok)
            if not ok:
                r.errors.append(
                    f"[{where}] {em.get('item')}: expected {em.get('qty')} {em.get('unit')}, "
                    f"got {pm.get('qty')} {pm.get('unit')}"
                )
    return r


def load_validator():
    try:
        import jsonschema
    except ImportError:
        print("warning: jsonschema not installed, predictions are not schema-checked "
              "(pip install -r requirements.txt)", file=sys.stderr)
        return None
    schema = json.loads(SCHEMA_PATH.read_text(encoding="utf-8"))
    return jsonschema.Draft202012Validator(schema)


def score_engine(engine_dir: Path, cases_dir: Path, validator) -> list[CaseResult]:
    results = []
    for case_dir in sorted(p for p in cases_dir.iterdir() if (p / "expected.json").exists()):
        case_id = case_dir.name
        expected = json.loads((case_dir / "expected.json").read_text(encoding="utf-8"))
        pred_path = engine_dir / f"{case_id}.json"
        if not pred_path.exists():
            r = CaseResult(case_id)
            r.errors.append("no prediction")
            results.append(r)
            continue
        predicted = json.loads(pred_path.read_text(encoding="utf-8"))
        schema_errors = [e.message for e in validator.iter_errors(predicted)] if validator else []
        if schema_errors:
            r = CaseResult(case_id)
            r.errors += [f"schema: {m}" for m in schema_errors[:3]]
            results.append(r)
            continue
        results.append(score_case(case_id, expected, predicted))
    for r in results:
        r.synthetic = bool(case_meta(cases_dir / r.case_id).get("synthetic"))
    return results


def case_meta(case_dir: Path) -> dict:
    meta = case_dir / "meta.json"
    return json.loads(meta.read_text(encoding="utf-8")) if meta.exists() else {}


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--cases", type=Path, default=HERE / "cases")
    ap.add_argument("--runs", type=Path, default=HERE / "runs")
    ap.add_argument("--engine", action="append", help="engine folder name under runs/ (repeatable)")
    ap.add_argument("--verbose", "-v", action="store_true", help="list every error per case")
    args = ap.parse_args(argv)

    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")

    engines = args.engine or (
        sorted(p.name for p in args.runs.iterdir() if p.is_dir()) if args.runs.exists() else []
    )
    if not engines:
        print(f"no engine runs found under {args.runs}", file=sys.stderr)
        return 1

    validator = load_validator()
    all_go = True
    for engine in engines:
        results = score_engine(args.runs / engine, args.cases, validator)
        real = [r for r in results if not r.synthetic]
        n, passed = len(real), sum(r.passed for r in real)
        tot = lambda attr: Tally(  # noqa: E731
            sum(getattr(r, attr).correct for r in real), sum(getattr(r, attr).total for r in real)
        )
        go = n >= GO_MIN_CASES and passed / n >= GO_RATE
        all_go &= go
        verdict = "GO" if go else ("NO-GO" if n >= GO_MIN_CASES else f"NO-GO (only {n} cases, need {GO_MIN_CASES})")
        print(f"\n== {engine} ==")
        print(f"cases fully correct: {passed}/{n}   customers {tot('customers')}   "
              f"hours {tot('hours')}   quantities {tot('quantities')}   -> {verdict}")
        if len(real) < len(results):
            print(f"  ({len(results) - len(real)} synthetic case(s) not counted)")
        for r in results:
            if r.passed:
                continue
            tag = " [synthetic]" if r.synthetic else ""
            print(f"  FAIL {r.case_id}{tag}: {len(r.errors)} error(s)")
            for err in r.errors if args.verbose else r.errors[:1]:
                print(f"       - {err}")
    return 0 if all_go else 1


if __name__ == "__main__":
    sys.exit(main())
