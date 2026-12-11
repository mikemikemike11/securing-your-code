"""Core click loop, kept free of GUI and input-library imports so it can be tested."""

import threading
import time
from typing import Callable, Optional

ClickFn = Callable[[str, int], None]  # (button, count) -> None

VALID_BUTTONS = ("left", "right", "middle")
MIN_INTERVAL = 0.001  # seconds


class ClickerEngine:
    """Runs a click function on a background thread at a fixed interval.

    click_fn receives the button name and how many clicks to send (1 = single,
    2 = double). max_clicks of 0 means "click until stopped".
    """

    def __init__(self, click_fn: ClickFn, on_stop: Optional[Callable[[], None]] = None):
        self._click_fn = click_fn
        self._on_stop = on_stop
        self._stop_event = threading.Event()
        self._thread: Optional[threading.Thread] = None
        self._lock = threading.Lock()
        self.clicks_done = 0

        self.interval = 0.1
        self.button = "left"
        self.double = False
        self.max_clicks = 0
        self.start_delay = 0.0

    def configure(self, interval: float, button: str = "left", double: bool = False,
                  max_clicks: int = 0, start_delay: float = 0.0) -> None:
        if interval < MIN_INTERVAL:
            raise ValueError(f"interval must be at least {MIN_INTERVAL} seconds")
        if button not in VALID_BUTTONS:
            raise ValueError(f"button must be one of {VALID_BUTTONS}")
        if max_clicks < 0:
            raise ValueError("max_clicks cannot be negative")
        if start_delay < 0:
            raise ValueError("start_delay cannot be negative")
        self.interval = interval
        self.button = button
        self.double = double
        self.max_clicks = max_clicks
        self.start_delay = start_delay

    @property
    def running(self) -> bool:
        return self._thread is not None and self._thread.is_alive()

    def start(self) -> None:
        with self._lock:
            if self.running:
                return
            self._stop_event.clear()
            self.clicks_done = 0
            self._thread = threading.Thread(target=self._run, daemon=True)
            self._thread.start()

    def stop(self, wait: bool = True) -> None:
        self._stop_event.set()
        thread = self._thread
        if wait and thread is not None and thread is not threading.current_thread():
            thread.join(timeout=2)

    def toggle(self) -> None:
        if self.running:
            self.stop(wait=False)
        else:
            self.start()

    def _run(self) -> None:
        try:
            if self.start_delay and self._stop_event.wait(self.start_delay):
                return
            next_time = time.perf_counter()
            while not self._stop_event.is_set():
                self._click_fn(self.button, 2 if self.double else 1)
                self.clicks_done += 1
                if self.max_clicks and self.clicks_done >= self.max_clicks:
                    break
                # Schedule against a fixed timeline so the rate does not drift.
                next_time += self.interval
                delay = next_time - time.perf_counter()
                if delay < 0:
                    next_time = time.perf_counter()
                    delay = 0
                if self._stop_event.wait(delay):
                    break
        finally:
            self._stop_event.set()
            if self._on_stop:
                self._on_stop()
