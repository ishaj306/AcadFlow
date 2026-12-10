"""Feasibility pre-check tests, focused on the slot/duration alignment rule.

The engine only places a practical when a run of back-to-back teaching periods
sums to *exactly* its duration. These tests pin the pre-check to that same rule
so it can no longer report FEASIBLE for a problem the engine will reject.

Run standalone (no pytest needed):

    .venv\\Scripts\\python.exe test_feasibility.py
"""

from app.engine import solve
from app.feasibility import audit
from app.models import FacultyIn, LabIn, PracticalIn, SolveRequest, TimeSlotIn


def _request(slots, duration, sessions_per_week=1):
    return SolveRequest(
        days=["MONDAY", "TUESDAY"],
        time_slots=slots,
        labs=[LabIn(id=1, capacity=30, lab_type="Programming")],
        faculty=[FacultyIn(id=1, max_weekly_minutes=30 * 60, qualified_subject_ids=[101])],
        practicals=[PracticalIn(id=1, subject_id=101, batch_id=11, student_count=24,
                                required_lab_type="Programming", duration_minutes=duration,
                                sessions_per_week=sessions_per_week)],
        max_seconds=5.0,
    )


# One single 210-minute teaching block, 07:00-10:30.
ONE_LONG_BLOCK = [TimeSlotIn(id=1, order=1, start_minute=420, end_minute=630)]

# Hourly periods 09:00-12:00 (three contiguous 60-minute slots).
HOURLY = [
    TimeSlotIn(id=1, order=1, start_minute=540, end_minute=600),
    TimeSlotIn(id=2, order=2, start_minute=600, end_minute=660),
    TimeSlotIn(id=3, order=3, start_minute=660, end_minute=720),
]


def test_misaligned_duration_is_infeasible():
    """120 min against a single 210 min block: pre-check must say INFEASIBLE,
    and it must agree with the engine (which also cannot place it)."""
    req = _request(ONE_LONG_BLOCK, duration=120)
    report = audit(req)
    assert report.verdict == "INFEASIBLE", report.verdict
    codes = {b.code for b in report.blockers}
    assert "DURATION_NOT_ALIGNED" in codes, codes
    # The engine agrees - no feasible placement exists.
    assert solve(req).status != "SUCCESS"


def test_exact_fit_block_is_feasible():
    """210 min exactly fills the 210 min block."""
    req = _request(ONE_LONG_BLOCK, duration=210)
    report = audit(req)
    assert report.verdict in ("FEASIBLE", "TIGHT"), report.verdict
    assert not report.blockers, [b.code for b in report.blockers]
    assert solve(req).status == "SUCCESS"


def test_multi_slot_exact_fit_is_feasible():
    """120 min == two contiguous 60 min periods."""
    req = _request(HOURLY, duration=120)
    report = audit(req)
    assert report.verdict in ("FEASIBLE", "TIGHT"), report.verdict
    assert not report.blockers, [b.code for b in report.blockers]
    assert solve(req).status == "SUCCESS"


def test_odd_duration_not_expressible_is_infeasible():
    """90 min cannot be formed from 60 min periods: must be blocked, not passed."""
    req = _request(HOURLY, duration=90)
    report = audit(req)
    assert report.verdict == "INFEASIBLE", report.verdict
    assert any(b.code == "DURATION_NOT_ALIGNED" for b in report.blockers)


def _run():
    tests = [v for k, v in sorted(globals().items()) if k.startswith("test_")]
    for t in tests:
        t()
        print(f"PASS  {t.__name__}")
    print(f"\nAll {len(tests)} feasibility tests passed.")


if __name__ == "__main__":
    _run()
