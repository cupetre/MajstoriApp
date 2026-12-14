import copy
import json
import unittest
from pathlib import Path

from score import score_case

EXAMPLE = json.loads(
    (Path(__file__).resolve().parent.parent / "pipeline" / "schema" / "example.extraction.json").read_text(
        encoding="utf-8"
    )
)


class ScoreCaseTests(unittest.TestCase):
    def setUp(self):
        self.expected = copy.deepcopy(EXAMPLE)
        self.predicted = copy.deepcopy(EXAMPLE)

    def test_identical_passes(self):
        r = score_case("c", self.expected, self.predicted)
        self.assertTrue(r.passed, r.errors)
        self.assertEqual((r.customers.total, r.hours.total, r.quantities.total), (2, 3, 5))

    def test_job_order_and_case_do_not_matter(self):
        self.predicted["jobs"].reverse()
        self.predicted["jobs"][0]["customer"] = "МАРИЈА"
        self.assertTrue(score_case("c", self.expected, self.predicted).passed)

    def test_item_wording_may_differ_but_quantity_must_match(self):
        self.predicted["jobs"][0]["materials"][0]["item"] = "кабел ППЈ 3x2.5мм"
        self.assertTrue(score_case("c", self.expected, self.predicted).passed)
        self.predicted["jobs"][0]["materials"][0]["qty"] = 15
        r = score_case("c", self.expected, self.predicted)
        self.assertFalse(r.passed)
        self.assertEqual(r.quantities.correct, 4)

    def test_wrong_unit_fails(self):
        self.predicted["jobs"][0]["materials"][0]["unit"] = "ролна"
        self.assertFalse(score_case("c", self.expected, self.predicted).passed)

    def test_wrong_hours_fails(self):
        self.predicted["jobs"][0]["workers"][1]["hours"] = 6
        r = score_case("c", self.expected, self.predicted)
        self.assertFalse(r.passed)
        self.assertIn("hours Дарко", r.errors[0])

    def test_misheard_customer_fails_but_still_scores_hours(self):
        self.predicted["jobs"][0]["customer"] = "Петрески"
        r = score_case("c", self.expected, self.predicted)
        self.assertFalse(r.passed)
        self.assertEqual((r.customers.correct, r.hours.correct), (1, 3))

    def test_invented_material_fails(self):
        self.predicted["jobs"][1]["materials"].append({"item": "сијалица", "qty": 2, "unit": "ком"})
        self.assertFalse(score_case("c", self.expected, self.predicted).passed)

    def test_dropped_job_fails(self):
        self.predicted["jobs"].pop()
        r = score_case("c", self.expected, self.predicted)
        self.assertIn("job missing: 'Марија'", r.errors)


if __name__ == "__main__":
    unittest.main()
