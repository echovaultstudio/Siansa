"""Scratch: one part of the artist page's fade taken out, to find what stops the emulator."""
import sys

UI = "app/src/main/java/app/siansa/ui/"
HERO, WASH, PIC = UI + "Hero.kt", UI + "HeroWash.kt", UI + "ArtistPicture.kt"


def sub(path, a, b, times=1):
    text = open(path).read()
    assert text.count(a) == times, (path, a, text.count(a))
    open(path, "w").write(text.replace(a, b))


def wash(): sub(HERO, ".then(wash).testTag", ".testTag")
def thin(): sub(HERO, "                .then(thinning),", "                ,")
def grain(): sub(HERO, "                .then(grain),", "                ,")
def shade(): sub(HERO, "Box(Modifier.fillMaxSize().background(shade))", "")
def layer(): sub(HERO, "                    compositingStrategy = CompositingStrategy.Offscreen\n", "")
def release(): sub(PIC, "is ArtistPicture.Release -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)", "is ArtistPicture.Release -> if (Build.VERSION.SDK_INT >= 99)")
def few(): sub(WASH, "const val STEPS = 40", "const val STEPS = 6")
def dev():
    import subprocess
    subprocess.run("git fetch -q --depth=1 origin dev && git rm -rq --cached app/src && rm -rf app/src && git checkout FETCH_HEAD -- app/src", shell=True, check=True)


# What each takes out.
VARIANTS = {
    "dev": [dev],
    "none": [wash, thin, grain, shade, layer, release],
    "onlywash": [thin, grain, shade, layer, release],
    "onlythin": [wash, grain, shade, release],
    "onlygrain": [wash, thin, shade, layer, release],
    "onlyshade": [wash, thin, grain, layer, release],
    "onlyrelease": [wash, thin, grain, shade, layer],
    "nothin": [thin, layer],
    "few": [few],
    "nowashgrain": [wash, grain],
}
for part in VARIANTS[sys.argv[1]]:
    part()
sub("app/src/androidTest/java/app/siansa/AppTourTest.kt", "    private fun step(name: String, block: () -> Unit) {\n",
    "    private fun step(name: String, block: () -> Unit) {\n        if (!name.startsWith(\"artist\")) return\n")
