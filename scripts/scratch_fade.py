"""Scratch: how the artist page's see-through fades may be drawn without stopping the emulator."""
import os
import re
import sys

name = sys.argv[1]
path = "app/src/main/java/app/siansa/ui/ScratchTry.kt"
text = open(path).read()


def put(key, value):
    global text
    text, n = re.subn(rf"const val {key} = \w+", f"const val {key} = {value}", text)
    assert n == 1, key


grid = name.startswith("fg")
if grid:
    put("NAME_SOLID", "true" if "solid" in name else "false")
elif name.startswith("bitmap"):
    put("BITMAP", "true")
else:
    thin, shade = re.match(r"t(\d+)s(\d+)", name).groups()
    put("THIN", thin)
    put("SHADE", shade)
open(path, "w").write(text)
test = "app/src/androidTest/java/app/siansa/AppTourTest.kt"
tour = open(test).read()
a = "    private fun step(name: String, block: () -> Unit) {\n"
assert tour.count(a) == 1
open(test, "w").write(tour.replace(a, a + "        if (!name.startsWith(\"artist\")) return\n"))
with open(os.environ.get("GITHUB_ENV", "/dev/null"), "a") as env:
    env.write("TEST_CLASS=app.siansa." + ("SpacingHomeTest" if grid else "AppTourTest") + "\n")
