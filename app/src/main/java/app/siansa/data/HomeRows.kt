package app.siansa.data

/**
 * One row of Home, as Arrange Home lists it: one of Home's own sections, or one of your cards (the owner, 1 Dec: "there's
 * no Your Sound card though, which I named it"). A card is a row of its own, with its own name, eye and cog, moved
 * anywhere; Your cards, which held them all, is no row any more ([HomeSection.CARDS] stays, for the saved order).
 */
data class HomeRow(val section: HomeSection, val card: String? = null) {
    /** What it's saved by: the section's id, or "card:" and the card's. */
    val key: String get() = card?.let { CARD + it } ?: section.id

    companion object {
        const val CARD = "card:"

        fun of(section: HomeSection) = HomeRow(section)

        fun card(id: String) = HomeRow(HomeSection.CARDS, id)

        /**
         * Home's rows, in their order: [saved] ("notices,card:c1,quick,…", as Arrange Home last left them), else
         * [order] with your [cards] where Your cards was, in their own order. A section [saved] doesn't have (new in a
         * later version) goes after the one before it in [order]; a card it doesn't have (new) goes first, after the
         * notices, so a card you make shows at once at the top; a card that's gone is dropped.
         */
        fun of(order: List<HomeSection>, saved: String, cards: List<String>): List<HomeRow> {
            if (saved.isBlank()) return order.flatMap { s -> if (s == HomeSection.CARDS) cards.map(::card) else listOf(of(s)) }
            val known = cards.toSet()
            val rows = saved.split(',').map { it.trim() }.mapNotNull { key ->
                if (key.startsWith(CARD)) key.removePrefix(CARD).takeIf { it in known }?.let(::card)
                else HomeSection.entries.firstOrNull { it.id == key && it != HomeSection.CARDS }?.let(::of)
            }.distinct().toMutableList()
            for (section in order) {
                if (section == HomeSection.CARDS || rows.any { it.card == null && it.section == section }) continue
                val before = order.subList(0, order.indexOf(section)).lastOrNull { b -> rows.any { it.card == null && it.section == b } }
                rows.add(if (before == null) 0 else rows.indexOfFirst { it.card == null && it.section == before } + 1, of(section))
            }
            val placed = rows.mapNotNull { it.card }.toSet()
            return withFirst(rows, cards.filter { it !in placed }.map(::card))
        }

        /** [rows] with [first] at the top, after the notices (a card just made: the owner, 1 Dec). */
        fun withFirst(rows: List<HomeRow>, first: List<HomeRow>): List<HomeRow> {
            if (first.isEmpty()) return rows
            val rest = rows - first.toSet()
            val at = if (rest.firstOrNull()?.section == HomeSection.NOTICES) 1 else 0
            return rest.take(at) + first + rest.drop(at)
        }

        fun format(rows: List<HomeRow>): String = rows.joinToString(",") { it.key }

        /** The sections' order of [rows], Your cards where the first card is (or where it was, [before], with none). */
        fun sections(rows: List<HomeRow>, before: List<HomeSection>): List<HomeSection> {
            val out = rows.filter { it.card == null }.map { it.section }.toMutableList()
            val first = rows.indexOfFirst { it.card != null }
            if (first >= 0) out.add(rows.take(first).count { it.card == null }, HomeSection.CARDS)
            else if (HomeSection.CARDS in before) {
                val after = before.subList(0, before.indexOf(HomeSection.CARDS)).lastOrNull { it in out }
                out.add(if (after == null) 0 else out.indexOf(after) + 1, HomeSection.CARDS)
            }
            return out
        }
    }
}
