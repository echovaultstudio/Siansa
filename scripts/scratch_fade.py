"""Scratch: one part of the artist page's fade taken out, to find what stops the emulator."""
import sys

UI = "app/src/main/java/app/siansa/ui/"
HERO, WASH, PIC = UI + "Hero.kt", UI + "HeroWash.kt", UI + "ArtistPicture.kt"


def sub(path, a, b, times=1):
    text = open(path).read()
    assert text.count(a) == times, (path, a, text.count(a))
    open(path, "w").write(text.replace(a, b))


VARIANTS = {
    "base": lambda: None,
    "nowash": lambda: sub(HERO, ".then(wash).testTag", ".testTag"),
    "nothin": lambda: sub(HERO, "                .then(thinning),", "                ,"),
    "nograin": lambda: sub(HERO, "                .then(grain),", "                ,"),
    "noblur": lambda: sub(PIC, ".blur(48.dp)", ""),
    "noshade": lambda: sub(HERO, "Box(Modifier.fillMaxSize().background(shade))", ""),
    "intcolours": lambda: sub(WASH, "Build.VERSION.SDK_INT < Build.VERSION_CODES.Q", "Build.VERSION.SDK_INT < 99"),
    "few": lambda: sub(WASH, "const val STEPS = 40", "const val STEPS = 6"),
    "norelease": lambda: sub(PIC, "is ArtistPicture.Release -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)", "is ArtistPicture.Release -> if (Build.VERSION.SDK_INT >= 99)"),
    "noscale": lambda: sub(PIC, ".graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }", ""),
}
VARIANTS[sys.argv[1]]()
sub("app/src/androidTest/java/app/siansa/AppTourTest.kt", "    private fun step(name: String, block: () -> Unit) {\n",
    "    private fun step(name: String, block: () -> Unit) {\n        if (!name.startsWith(\"artist\")) return\n")
