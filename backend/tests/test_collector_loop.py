from flipperino.collector.loop import next_cycle_delay


def test_next_cycle_delay_is_measured_from_cycle_start() -> None:
    assert next_cycle_delay(55, 0) == 55
    assert next_cycle_delay(55, 22) == 33
    assert next_cycle_delay(60, 22) == 38


def test_slow_cycle_does_not_wait() -> None:
    assert next_cycle_delay(55, 55) == 0
    assert next_cycle_delay(55, 120) == 0
