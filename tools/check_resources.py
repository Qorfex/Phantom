"""Checks XML syntax and that resource references resolve. Not a substitute for aapt2."""
import glob, os, re, sys, xml.dom.minidom
root = os.path.join(os.path.dirname(__file__), "..", "android", "app", "src", "main")
have, used = set(), set()
for path in glob.glob(root + "/res/*/*.xml") + [root + "/AndroidManifest.xml"]:
    text = open(path, encoding="utf-8").read()
    xml.dom.minidom.parseString(text.encode())
    folder = os.path.basename(os.path.dirname(path))
    if folder in ("drawable", "layout"):
        have.add((folder, os.path.basename(path)[:-4]))
    have.update((k, n.replace(".", "_")) for k, n in re.findall(r'<(color|string|style) name="([\w.]+)"', text))
    have.update(("id", n) for n in re.findall(r"@\+id/(\w+)", text))
    used.update((k, n.replace(".", "_")) for k, n in re.findall(r'(?<!:)@(color|string|style|drawable|id|layout)/([\w.]+)', text))
for path in glob.glob(root + "/kotlin/**/*.kt", recursive=True):
    used.update(re.findall(r"(?<!android\.)\bR\.(\w+)\.(\w+)", open(path, encoding="utf-8").read()))
missing = sorted(used - have)
print(f"{len(used)} references checked, {len(missing)} missing {missing}")
sys.exit(bool(missing))
