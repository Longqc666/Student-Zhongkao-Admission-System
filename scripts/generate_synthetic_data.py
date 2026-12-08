"""Generate a reproducible six-CSV dataset for the admission simulator."""

import argparse
import csv
import hashlib
import json
import random
import tempfile
from collections import Counter, defaultdict
from contextlib import ExitStack
from pathlib import Path


FORMAT_VERSION = 1
HEADERS = {
    "school": "school_no,name,school_type,has_batch1,has_batch2,has_batch3,has_batch4",
    "student": "student_no,name,year,junior_school_no,total_score,tie_seq",
    "plan": "year,school_no,batch,category,capacity,control_line,junior_school_no",
    "qualification": "year,school_no,student_no,exam_rank",
    "choice": "year,student_no,batch,seq,target_school_no",
    "rule_param": "year,l_min,g1,delta,score_max",
}


def distribute_seats(total, weights):
    """Round weighted shares down and award the remainder in stable order."""
    weight_sum = sum(weights)
    shares = [divmod(total * weight, weight_sum) for weight in weights]
    seats = [share for share, _ in shares]
    by_remainder = sorted(range(len(shares)), key=lambda index: -shares[index][1])
    for index in by_remainder[: total - sum(seats)]:
        seats[index] += 1
    return seats


def write_schools_and_plans(config, rng, writers, juniors, rows):
    high_count = config["high_schools"]
    third_count = max(1, high_count * 4 // 5)
    seat_count = max(high_count, config["students"] * config["seat_percent"] // 100)
    extra_seats = distribute_seats(
        seat_count - high_count, [rng.randint(7, 13) for _ in range(high_count)]
    )
    year = config["year"]
    l_min = config["l_min"]
    g1 = config["g1"]
    targets = {1: [], 3: [], 4: []}
    quota_targets = defaultdict(list)

    for junior in juniors:
        writers["school"].writerow((junior, f"模拟初中{junior[2:]}", "JUNIOR", 0, 0, 0, 0))

    for index, extra in enumerate(extra_seats):
        school = f"H-{index + 1:06d}"
        capacity = extra + 1
        batch = 3 if index < third_count else 4
        self_seats = capacity // 10 if batch == 3 and index % 4 == 0 else 0
        quota = capacity // 2 if batch == 3 else 0
        writers["school"].writerow((
            school, f"模拟高中{school[2:]}", "SENIOR",
            int(self_seats > 0), int(quota > 0), int(batch == 3), int(batch == 4),
        ))
        writers["plan"].writerow((year, school, batch, "UNIFIED", capacity - self_seats - quota, "", ""))
        targets[batch].append(school)
        rows["plan"] += 1

        if self_seats:
            writers["plan"].writerow((year, school, 1, "SELF_ENROLL", self_seats, rng.randint(l_min, g1), ""))
            targets[1].append(school)
            rows["plan"] += 1

        if quota:
            writers["plan"].writerow((year, school, 2, "QUOTA", quota, "", ""))
            feeders = rng.sample(juniors, min(config["quota_feeders"], len(juniors), quota))
            base, remainder = divmod(quota, len(feeders))
            control_line = rng.randint(l_min, g1)
            for feeder_index, junior in enumerate(feeders):
                seats = base + int(feeder_index < remainder)
                writers["plan"].writerow((year, school, 2, "QUOTA", seats, control_line, junior))
                quota_targets[junior].append(school)
            rows["plan"] += 1 + len(feeders)

    rows["school"] = len(juniors) + high_count
    return targets, quota_targets


def write_students_and_choices(config, rng, writers, juniors, targets, quota_targets, rows):
    year = config["year"]
    g1 = config["g1"]
    score_max = config["score_max"]
    score_mean = (config["l_min"] + g1) / 2
    score_deviation = max(1, (score_max - config["l_min"]) / 3)
    ties = Counter()
    ranks = Counter()

    for number in range(1, config["students"] + 1):
        student = f"C-{number:08d}"
        junior = rng.choice(juniors)
        score = min(score_max, max(0, round(rng.gauss(score_mean, score_deviation))))
        ties[score] += 1
        writers["student"].writerow((student, f"模拟考生{student[2:]}", year, junior, score, ties[score]))

        if targets[1] and score >= g1 and rng.randrange(2) == 0:
            school = rng.choice(targets[1])
            ranks[school] += 1
            writers["qualification"].writerow((year, school, student, ranks[school]))
            writers["choice"].writerow((year, student, 1, 1, school))
            rows["qualification"] += 1
            rows["choice"] += 1

        for batch, limit, schools in (
            (2, 3, quota_targets.get(junior, ())),
            (3, 6, targets[3]),
            (4, 6, targets[4]),
        ):
            count = rng.randint(0, min(limit, len(schools)))
            for sequence, school in enumerate(rng.sample(schools, count), start=1):
                writers["choice"].writerow((year, student, batch, sequence, school))
            rows["choice"] += count

    rows["student"] = config["students"]


def generate(config, output):
    """Write a complete dataset to a new directory."""
    output = Path(output)
    if output.exists():
        raise FileExistsError(f"输出目录已存在 {output}")
    output.parent.mkdir(parents=True, exist_ok=True)
    rng = random.Random(config["seed"])
    rows = dict.fromkeys(HEADERS, 0)
    juniors = [f"J-{number:06d}" for number in range(1, config["junior_schools"] + 1)]

    with tempfile.TemporaryDirectory(prefix=".zhongkao-", dir=output.parent) as temporary:
        staging = Path(temporary) / "dataset"
        staging.mkdir()
        with ExitStack() as stack:
            writers = {}
            for name, header in HEADERS.items():
                handle = stack.enter_context((staging / f"{name}.csv").open("w", encoding="utf-8", newline=""))
                writers[name] = csv.writer(handle, lineterminator="\n")
                writers[name].writerow(header.split(","))
            targets, quota_targets = write_schools_and_plans(config, rng, writers, juniors, rows)
            write_students_and_choices(config, rng, writers, juniors, targets, quota_targets, rows)
            writers["rule_param"].writerow(tuple(config[key] for key in HEADERS["rule_param"].split(",")))
            rows["rule_param"] = 1

        files = {}
        for name, row_count in rows.items():
            filename = f"{name}.csv"
            checksum = hashlib.sha256()
            with (staging / filename).open("rb") as handle:
                for block in iter(lambda: handle.read(1024 * 1024), b""):
                    checksum.update(block)
            files[filename] = {"rows": row_count, "sha256": checksum.hexdigest()}
        manifest = {"format_version": FORMAT_VERSION, "config": config, "files": files}
        (staging / "manifest.json").write_bytes((json.dumps(manifest, indent=2, sort_keys=True) + "\n").encode("utf-8"))
        staging.rename(output)
    return manifest


def main():
    parser = argparse.ArgumentParser(description="生成六个可导入的模拟数据 CSV")
    parser.add_argument("--output", required=True, type=Path, help="尚不存在的输出目录")
    parser.add_argument("--seed", type=int, default=20261208)
    parser.add_argument("--year", type=int, default=2026)
    parser.add_argument("--students", type=int, default=150_000)
    parser.add_argument("--junior-schools", type=int, default=500)
    parser.add_argument("--high-schools", type=int, default=150)
    parser.add_argument("--seat-percent", type=int, default=70, help="总招生计划约占考生人数的百分比")
    parser.add_argument("--quota-feeders", type=int, default=16, help="单校二批名额最多分配的初中数")
    parser.add_argument("--l-min", type=int, default=600)
    parser.add_argument("--g1", type=int, default=720)
    parser.add_argument("--delta", type=int, default=40)
    parser.add_argument("--score-max", type=int, default=810)
    config = vars(parser.parse_args()).copy()
    output = config.pop("output")
    if not 1 <= config["students"] <= 200_000:
        parser.error("考生数须为 1 至 200000（项目当前支持范围）")
    for field in ("junior_schools", "high_schools", "quota_feeders"):
        if not 1 <= config[field] <= 999_999:
            parser.error(f"{field} 须为 1 至 999999")
    if not 1 <= config["year"] <= 9999 or not 1 <= config["seat_percent"] <= 100:
        parser.error("年度须为 1 至 9999，名额比例须为 1 至 100")
    if not 0 <= config["l_min"] <= config["g1"] <= config["score_max"] <= 32_767:
        parser.error("分数须满足 0 ≤ L ≤ G1 ≤ 最高分 ≤ 32767")
    if not 1 <= config["delta"] <= 32_767:
        parser.error("梯度差须为 1 至 32767")
    try:
        manifest = generate(config, output)
    except OSError as error:
        parser.exit(1, f"生成失败 {error}\n")
    print(f"已生成 {output}")
    for name, info in manifest["files"].items():
        print(f"{name}  {info['rows']:,} 行")


if __name__ == "__main__":
    main()
