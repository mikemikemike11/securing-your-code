# Auto Clicker

Simpleng auto clicker sa Python. Gumagana sa Windows, macOS at Linux (X11).

## Install

```bash
cd auto-clicker
pip install -r requirements.txt
```

## Gamitin

```bash
python auto_clicker.py
```

Magbubukas ang window. Itakda ang interval, button at ilang ulit, tapos pindutin ang **F6** (kahit nasa ibang app ka) para mag-start at mag-stop.

Terminal mode, walang window:

```bash
python auto_clicker.py --nogui --interval 0.05 --button left --clicks 500
```

| Option       | Default | Ibig sabihin                                  |
|--------------|---------|-----------------------------------------------|
| `--interval` | `0.1`   | segundo sa pagitan ng bawat click             |
| `--button`   | `left`  | `left`, `right` o `middle`                    |
| `--double`   | off     | double-click imbes na single                  |
| `--clicks`   | `0`     | huminto pagkatapos ng N clicks (0 = walang hanggan) |
| `--delay`    | `0`     | ilang segundo bago magsimula                  |
| `--hotkey`   | `f6`    | start/stop key (hal. `f8` o isang letra)      |
| `--nogui`    | off     | sa terminal lang; **Esc** para lumabas        |

## Paalala

- **macOS**: payagan ang Terminal/Python sa *System Settings → Privacy & Security → Accessibility* at *Input Monitoring*.
- **Linux**: kailangan ng X11 (hindi gumagana ang global hotkey sa purong Wayland). Kung walang tkinter: `sudo apt install python3-tk`.
- Ilang laro at website ang nagba-ban ng auto clickers; basahin muna ang rules nila.

## Tests

```bash
python -m unittest test_clicker_engine.py
```
