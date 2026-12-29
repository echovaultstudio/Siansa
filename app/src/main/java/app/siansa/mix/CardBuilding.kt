package app.siansa.mix

/** Where a rule stands on a card: at [index] of its own rules, or of the group [group]. */
data class RuleSpot(val index: Int, val group: Int? = null)

private fun <T> List<T>.with(i: Int, item: T): List<T> = toMutableList().apply { set(i, item) }
private fun <T> List<T>.without(i: Int): List<T> = filterIndexed { at, _ -> at != i }

/** The rule at [spot], or null when it's gone. */
fun PinnedCard.ruleAt(spot: RuleSpot): CardRule? =
    if (spot.group == null) rules.getOrNull(spot.index) else groups.getOrNull(spot.group)?.rules?.getOrNull(spot.index)

/** The card with [rule] at [spot], in place of the one there. */
fun PinnedCard.withRule(spot: RuleSpot, rule: CardRule): PinnedCard = when {
    ruleAt(spot) == null -> this
    spot.group == null -> copy(rules = rules.with(spot.index, rule))
    else -> copy(groups = groups.with(spot.group, RuleGroup(groups[spot.group].rules.with(spot.index, rule))))
}

/** The card without the rule at [spot]; a group's last rule takes the group with it. */
fun PinnedCard.withoutRule(spot: RuleSpot): PinnedCard = when {
    ruleAt(spot) == null -> this
    spot.group == null -> copy(rules = rules.without(spot.index))
    groups[spot.group].rules.size == 1 -> copy(groups = groups.without(spot.group))
    else -> copy(groups = groups.with(spot.group, RuleGroup(groups[spot.group].rules.without(spot.index))))
}

/** The card with [rule] added, and where it went: to its own rules, to [group], or, past the last group, to a new one. */
fun PinnedCard.adding(rule: CardRule, group: Int? = null): Pair<PinnedCard, RuleSpot> = when {
    group == null -> copy(rules = rules + rule) to RuleSpot(rules.size)
    group in groups.indices -> copy(groups = groups.with(group, RuleGroup(groups[group].rules + rule))) to RuleSpot(groups[group].rules.size, group)
    else -> copy(groups = groups + RuleGroup(listOf(rule))) to RuleSpot(0, groups.size)
}

/** The card listing [contents] instead: with the rules those have, and without what only the others can be. */
fun PinnedCard.showing(contents: CardContents): PinnedCard {
    fun fits(rule: CardRule) = !contents.fromBooks && if (contents == CardContents.ALBUMS) rule.field.albums else rule.field.songs
    return copy(
        contents = contents,
        source = if (contents != CardContents.SONGS) CardSource.LIBRARY else source,
        rules = rules.filter(::fits),
        groups = groups.map { g -> RuleGroup(g.rules.filter(::fits)) }.filter { it.rules.isNotEmpty() },
        picks = if (contents == CardContents.ALBUMS) picks else emptyList(),
        // Another kind of thing comes in its own look: books and episodes as a List, whose lines say how far you are.
        row = if (contents.fromBooks != this.contents.fromBooks) null else row,
        look = when {
            contents.fromBooks -> CardLook.COVER_ROWS
            this.contents.fromBooks -> CardLook.TILES
            contents == CardContents.ALBUMS && look == CardLook.ALBUMS -> CardLook.TILES
            else -> look
        },
        sort = if (contents.fromBooks && sort !in BOOK_SORTS) CardSort.ADDED else sort,
    )
}

/** A word of a rule read as a sentence; a [strong] one is what was chosen. */
data class RuleWord(val text: String, val strong: Boolean = false)

/** The rule as a sentence: "Genre is Jazz or Soul", "Played not in the last month", "In Gym". */
val CardRule.sentence: List<RuleWord>
    get() {
        fun strong(text: String) = RuleWord(text.ifBlank { "…" }, strong = true)
        fun either(text: String): List<RuleWord> =
            text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("") }
                .flatMapIndexed { i, v -> if (i == 0) listOf(strong(v)) else listOf(RuleWord("or"), strong(v)) }
        val unit = if (field.unit.isEmpty()) "" else " ${field.unit}"
        return when {
            field.kind == RuleKind.LIST -> listOf(RuleWord(op.label.replaceFirstChar { it.uppercase() })) + either(value2)
            field.kind == RuleKind.FLAG -> listOf(strong(field.label), RuleWord(op.label))
            field.kind == RuleKind.TEXT -> listOf(strong(field.label), RuleWord(op.label)) + either(value)
            field.kind == RuleKind.AGE -> listOf(strong(field.label), RuleWord(op.label), strong(AGES[value.trim()] ?: if (value.isBlank()) "" else value.trim() + unit))
            op == RuleOp.BETWEEN -> listOf(strong(field.label), RuleWord("between"), strong(value.trim()), RuleWord("and"), strong(if (value2.isBlank()) "" else value2.trim() + unit))
            else -> listOf(strong(field.label), RuleWord(op.label), strong(if (value.isBlank()) "" else value.trim() + unit))
        }
    }

/** Days that have a name of their own. */
private val AGES = mapOf("7" to "week", "30" to "month", "90" to "3 months", "365" to "year")

/** What a card comes to as it's being made: the first of what it [content] shows, how many it [shown], and where they come from. */
data class CardPreview(val content: CardContent, val shown: Int, val picked: Int, val matching: Int)

/** "40 albums · 2 picked, 38 by rules", and how many match when the card shows fewer. */
fun CardPreview.words(card: PinnedCard): String {
    fun things(n: Int) = "$n " + if (card.contents == CardContents.ALBUMS) (if (n == 1) "album" else "albums") else if (n == 1) "song" else "songs"
    if (card.notice) return "${things(matching)} ${if (matching == 1) "matches" else "match"}"
    val ruled = shown - picked
    return listOfNotNull(
        things(shown),
        "$picked picked, $ruled by rules".takeIf { picked > 0 && card.hasRule },
        "$matching match".takeIf { matching > ruled },
    ).joinToString(" · ")
}
