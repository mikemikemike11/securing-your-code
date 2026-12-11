"""Auto Clicker - press the hotkey (default F6) to start/stop clicking.

Run with a window:   python auto_clicker.py
Run without one:     python auto_clicker.py --nogui --interval 0.05
"""

import argparse
import sys

from clicker_engine import VALID_BUTTONS, ClickerEngine

try:
    from pynput import keyboard, mouse
except ImportError:  # pragma: no cover
    sys.exit("Kailangan ang pynput. I-install muna:  pip install pynput")

BUTTONS = {"left": mouse.Button.left, "right": mouse.Button.right, "middle": mouse.Button.middle}
_mouse = mouse.Controller()


def click(button: str, count: int) -> None:
    _mouse.click(BUTTONS[button], count)


def parse_hotkey(name: str):
    try:
        return getattr(keyboard.Key, name.lower())
    except AttributeError:
        if len(name) == 1:
            return keyboard.KeyCode.from_char(name.lower())
        raise argparse.ArgumentTypeError(f"Unknown hotkey: {name}")


def start_hotkey_listener(hotkey, on_toggle, on_quit=None):
    def on_press(key):
        if key == hotkey:
            on_toggle()
        elif on_quit and key == keyboard.Key.esc:
            on_quit()
            return False

    listener = keyboard.Listener(on_press=on_press)
    listener.daemon = True
    listener.start()
    return listener


def run_cli(args) -> None:
    import threading

    done = threading.Event()
    engine = ClickerEngine(click, on_stop=lambda: print("Stopped."))
    engine.configure(args.interval, args.button, args.double, args.clicks, args.delay)

    def toggle():
        if not engine.running:
            print(f"Clicking ({args.button}, every {args.interval}s)... "
                  f"pindutin ang {args.hotkey.upper()} para huminto.")
        engine.toggle()

    print(f"Ready. {args.hotkey.upper()} = start/stop, Esc = exit.")
    start_hotkey_listener(args.hotkey_key, toggle, on_quit=done.set)
    try:
        done.wait()
    except KeyboardInterrupt:
        pass
    engine.stop()


def run_gui(args) -> None:
    import tkinter as tk
    from tkinter import ttk, messagebox

    root = tk.Tk()
    root.title("Auto Clicker")
    root.resizable(False, False)
    root.attributes("-topmost", True)

    status = tk.StringVar(value="Stopped")
    hours, mins, secs, ms = (tk.StringVar(value=v) for v in ("0", "0", "0", str(int(args.interval * 1000))))
    button_var = tk.StringVar(value=args.button)
    double_var = tk.BooleanVar(value=args.double)
    repeat_mode = tk.StringVar(value="count" if args.clicks else "forever")
    count_var = tk.StringVar(value=str(args.clicks or 100))
    delay_var = tk.StringVar(value=str(args.delay))

    def on_engine_stop():
        root.after(0, refresh)

    engine = ClickerEngine(click, on_stop=on_engine_stop)

    def refresh():
        running = engine.running and not engine._stop_event.is_set()
        status.set(f"Clicking... ({engine.clicks_done})" if running else f"Stopped ({engine.clicks_done} clicks)")
        start_btn.config(state="disabled" if running else "normal")
        stop_btn.config(state="normal" if running else "disabled")

    def start():
        try:
            interval = (int(hours.get() or 0) * 3600 + int(mins.get() or 0) * 60
                        + int(secs.get() or 0) + int(ms.get() or 0) / 1000)
            max_clicks = int(count_var.get()) if repeat_mode.get() == "count" else 0
            engine.configure(interval, button_var.get(), double_var.get(), max_clicks,
                             float(delay_var.get() or 0))
        except ValueError as exc:
            messagebox.showerror("Invalid settings", str(exc))
            return
        engine.start()
        refresh()

    def stop():
        engine.stop(wait=False)
        refresh()

    def toggle():
        root.after(0, stop if engine.running else start)

    def tick():
        if engine.running:
            refresh()
        root.after(200, tick)

    pad = {"padx": 6, "pady": 4}

    f = ttk.LabelFrame(root, text="Click interval")
    f.grid(row=0, column=0, sticky="ew", **pad)
    for i, (var, label) in enumerate(((hours, "hrs"), (mins, "mins"), (secs, "secs"), (ms, "ms"))):
        ttk.Entry(f, textvariable=var, width=6).grid(row=0, column=i * 2, **pad)
        ttk.Label(f, text=label).grid(row=0, column=i * 2 + 1)

    f = ttk.LabelFrame(root, text="Click options")
    f.grid(row=1, column=0, sticky="ew", **pad)
    ttk.Label(f, text="Button:").grid(row=0, column=0, **pad)
    ttk.Combobox(f, textvariable=button_var, values=VALID_BUTTONS, state="readonly", width=8).grid(row=0, column=1, **pad)
    ttk.Checkbutton(f, text="Double click", variable=double_var).grid(row=0, column=2, **pad)
    ttk.Label(f, text="Start delay (s):").grid(row=1, column=0, **pad)
    ttk.Entry(f, textvariable=delay_var, width=8).grid(row=1, column=1, **pad)

    f = ttk.LabelFrame(root, text="Repeat")
    f.grid(row=2, column=0, sticky="ew", **pad)
    ttk.Radiobutton(f, text="Repeat", variable=repeat_mode, value="count").grid(row=0, column=0, **pad)
    ttk.Entry(f, textvariable=count_var, width=8).grid(row=0, column=1, **pad)
    ttk.Label(f, text="times").grid(row=0, column=2)
    ttk.Radiobutton(f, text="Until stopped", variable=repeat_mode, value="forever").grid(row=1, column=0, columnspan=3, sticky="w", **pad)

    f = ttk.Frame(root)
    f.grid(row=3, column=0, sticky="ew", **pad)
    hk = args.hotkey.upper()
    start_btn = ttk.Button(f, text=f"Start ({hk})", command=start)
    start_btn.grid(row=0, column=0, **pad)
    stop_btn = ttk.Button(f, text=f"Stop ({hk})", command=stop, state="disabled")
    stop_btn.grid(row=0, column=1, **pad)
    ttk.Label(f, textvariable=status).grid(row=0, column=2, **pad)

    start_hotkey_listener(args.hotkey_key, toggle)

    def on_close():
        engine.stop()
        root.destroy()

    root.protocol("WM_DELETE_WINDOW", on_close)
    tick()
    root.mainloop()


def main(argv=None) -> None:
    p = argparse.ArgumentParser(description="Simple auto clicker with a start/stop hotkey.")
    p.add_argument("--interval", type=float, default=0.1, help="seconds between clicks (default 0.1)")
    p.add_argument("--button", choices=VALID_BUTTONS, default="left")
    p.add_argument("--double", action="store_true", help="double-click instead of single")
    p.add_argument("--clicks", type=int, default=0, help="stop after N clicks (0 = until stopped)")
    p.add_argument("--delay", type=float, default=0.0, help="seconds to wait after starting")
    p.add_argument("--hotkey", default="f6", help="start/stop key, e.g. f6, f8, or a letter")
    p.add_argument("--nogui", action="store_true", help="run in the terminal without a window")
    args = p.parse_args(argv)
    args.hotkey_key = parse_hotkey(args.hotkey)

    if args.nogui:
        run_cli(args)
    else:
        try:
            run_gui(args)
        except ImportError:
            print("Walang tkinter, terminal mode ang gagamitin.")
            run_cli(args)


if __name__ == "__main__":
    main()
