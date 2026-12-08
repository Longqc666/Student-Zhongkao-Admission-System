import csv
import json
import subprocess
import sys
import tempfile
import unittest
from collections import Counter
from pathlib import Path


SCRIPT = Path(__file__).with_name("generate_synthetic_data.py")
SAMPLES = SCRIPT.parents[1] / "docs" / "testdata" / "S2"


def read_csv(folder, filename):
    with (folder / filename).open(encoding="utf-8", newline="") as handle:
        yield from csv.DictReader(handle)


class GeneratorTest(unittest.TestCase):
    def check_rules(self, folder):
        manifest = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
        config = manifest["config"]
        for filename in manifest["files"]:
            with (folder / filename).open("rb") as actual, (SAMPLES / filename).open("rb") as expected:
                self.assertEqual(actual.readline().rstrip(b"\r\n"), expected.readline().rstrip(b"\r\n"))

        schools = {row["school_no"]: row for row in read_csv(folder, "school.csv")}
        self.assertEqual(len(schools), config["junior_schools"] + config["high_schools"])
        students = {}
        tie_counts = Counter()
        for row in read_csv(folder, "student.csv"):
            student, junior, score = row["student_no"], row["junior_school_no"], int(row["total_score"])
            self.assertNotIn(student, students)
            self.assertEqual(schools[junior]["school_type"], "JUNIOR")
            self.assertEqual(int(row["year"]), config["year"])
            self.assertTrue(0 <= score <= config["score_max"])
            tie_counts[score] += 1
            self.assertEqual(int(row["tie_seq"]), tie_counts[score])
            students[student] = junior
        self.assertEqual(len(students), config["students"])

        plans = {}
        totals = {}
        by_batch = Counter()
        for row in read_csv(folder, "plan.csv"):
            school, batch, junior = row["school_no"], int(row["batch"]), row["junior_school_no"]
            capacity, control = int(row["capacity"]), row["control_line"]
            self.assertEqual(int(row["year"]), config["year"])
            self.assertEqual(schools[school][f"has_batch{batch}"], "1")
            if batch == 2 and not junior:
                self.assertNotIn(school, totals)
                self.assertEqual((row["category"], control), ("QUOTA", ""))
                totals[school] = capacity
                continue
            key = (school, batch, junior)
            self.assertNotIn(key, plans)
            self.assertGreater(capacity, 0)
            self.assertEqual(row["category"], {1: "SELF_ENROLL", 2: "QUOTA"}.get(batch, "UNIFIED"))
            if batch in (1, 2):
                self.assertTrue(config["l_min"] <= int(control) <= config["g1"])
            else:
                self.assertEqual(control, "")
            if batch == 2:
                self.assertEqual(schools[junior]["school_type"], "JUNIOR")
            else:
                self.assertEqual(junior, "")
            plans[key] = capacity
            by_batch[school, batch] += capacity

        self.assertEqual(totals, {school: count for (school, batch), count in by_batch.items() if batch == 2})
        self.assertEqual(sum(plans.values()), max(config["high_schools"], config["students"] * config["seat_percent"] // 100))
        for school, row in schools.items():
            if row["school_type"] == "JUNIOR":
                continue
            seats = [by_batch[school, batch] for batch in range(1, 5)]
            if row["has_batch3"] == "1":
                total = sum(seats)
                self.assertEqual(seats[0], total // 10 if row["has_batch1"] == "1" else 0)
                self.assertEqual(seats[1], total // 2)
                self.assertEqual(seats[3], 0)
            else:
                self.assertEqual(seats[:3], [0, 0, 0])
                self.assertGreater(seats[3], 0)

        rank_counts = Counter()
        qualifications = set()
        for row in read_csv(folder, "qualification.csv"):
            school, student = row["school_no"], row["student_no"]
            self.assertEqual(int(row["year"]), config["year"])
            self.assertIn((school, 1, ""), plans)
            self.assertIn(student, students)
            self.assertNotIn((student, school), qualifications)
            rank_counts[school] += 1
            self.assertEqual(int(row["exam_rank"]), rank_counts[school])
            qualifications.add((student, school))

        previous = None
        targets = set()
        for row in read_csv(folder, "choice.csv"):
            student, batch, school = row["student_no"], int(row["batch"]), row["target_school_no"]
            self.assertEqual(int(row["year"]), config["year"])
            self.assertIn((school, batch, students[student] if batch == 2 else ""), plans)
            group = (student, batch)
            if group != previous:
                if previous is not None:
                    self.assertGreater(group, previous)
                targets.clear()
            self.assertNotIn(school, targets)
            targets.add(school)
            self.assertEqual(int(row["seq"]), len(targets))
            self.assertLessEqual(len(targets), (1, 3, 6, 6)[batch - 1])
            if batch == 1:
                qualifications.remove((student, school))
            previous = group
        self.assertFalse(qualifications)

    def test_known_seed_produces_reproducible_valid_csv(self):
        with tempfile.TemporaryDirectory() as temporary:
            first, second = (Path(temporary) / name for name in ("first", "second"))
            command = [
                sys.executable, str(SCRIPT), "--seed", "20261208",
                "--students", "240", "--junior-schools", "6", "--high-schools", "8",
            ]
            for folder in (first, second):
                subprocess.run(command + ["--output", str(folder)], check=True, capture_output=True)
            for path in first.iterdir():
                self.assertEqual(path.read_bytes(), (second / path.name).read_bytes())
            self.check_rules(first)
            self.assertGreater(sum(1 for _ in read_csv(first, "qualification.csv")), 0)
            self.assertEqual({row["batch"] for row in read_csv(first, "choice.csv")}, {"1", "2", "3", "4"})


if __name__ == "__main__":
    unittest.main()
