import threading
import time
import unittest

from clicker_engine import ClickerEngine


class Recorder:
    def __init__(self):
        self.calls = []

    def __call__(self, button, count):
        self.calls.append((button, count))


class ClickerEngineTest(unittest.TestCase):
    def test_stops_after_max_clicks(self):
        rec, stopped = Recorder(), threading.Event()
        engine = ClickerEngine(rec, on_stop=stopped.set)
        engine.configure(0.001, "right", double=True, max_clicks=5)
        engine.start()
        self.assertTrue(stopped.wait(2))
        self.assertEqual(rec.calls, [("right", 2)] * 5)
        self.assertFalse(engine.running)

    def test_runs_until_stopped(self):
        rec = Recorder()
        engine = ClickerEngine(rec)
        engine.configure(0.01)
        engine.start()
        time.sleep(0.15)
        engine.stop()
        n = len(rec.calls)
        self.assertGreater(n, 5)
        time.sleep(0.05)
        self.assertEqual(len(rec.calls), n)

    def test_toggle(self):
        engine = ClickerEngine(Recorder())
        engine.configure(0.01)
        engine.toggle()
        self.assertTrue(engine.running)
        engine.toggle()
        time.sleep(0.05)
        self.assertFalse(engine.running)

    def test_stop_during_start_delay_sends_no_clicks(self):
        rec = Recorder()
        engine = ClickerEngine(rec)
        engine.configure(0.01, start_delay=1)
        engine.start()
        engine.stop()
        self.assertEqual(rec.calls, [])

    def test_rejects_bad_settings(self):
        engine = ClickerEngine(Recorder())
        for kwargs in ({"interval": 0}, {"interval": 0.1, "button": "side"},
                       {"interval": 0.1, "max_clicks": -1}, {"interval": 0.1, "start_delay": -1}):
            with self.assertRaises(ValueError):
                engine.configure(**kwargs)


if __name__ == "__main__":
    unittest.main()
