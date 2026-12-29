package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.siansa.data.normalizeKey
import app.siansa.mix.CardContents
import app.siansa.mix.CardRule
import app.siansa.mix.PinnedCard
import app.siansa.mix.RuleAbout
import app.siansa.mix.RuleField
import app.siansa.mix.RuleGroup
import app.siansa.mix.RuleKind
import app.siansa.mix.RuleOp
import app.siansa.mix.RuleSpot
import app.siansa.mix.sentence
import kotlinx.coroutines.delay

/** What's in the library for a rule to pick from; [playlists] by their ids, with their names. */
data class RuleChoices(
    val genres: List<String> = emptyList(),
    val labels: List<String> = emptyList(),
    val fileTypes: List<String> = emptyList(),
    val playlists: List<Pair<String, String>> = emptyList(),
    /** Whether the server keeps stars and they're shown. */
    val stars: Boolean = true,
) {
    fun of(field: RuleField): List<String> = when (field) {
        RuleField.GENRE -> genres
        RuleField.LABEL -> labels
        RuleField.RELEASE_TYPE -> RELEASE_TYPES
        RuleField.FILE_TYPE -> fileTypes
        else -> emptyList()
    }

    /** What a card of [contents] can go by here: no stars where none are kept, no file types where the server doesn't say. */
    fun fields(contents: CardContents): List<RuleField> = RuleField.forContents(contents).filter {
        when (it) {
            RuleField.STARS -> stars
            RuleField.FILE_TYPE -> fileTypes.isNotEmpty()
            RuleField.PLAYLIST -> playlists.isNotEmpty()
            else -> true
        }
    }

    /** Whole rules that [query] names: "jazz" is the genre Jazz, and the playlist Jazz nights. */
    fun named(query: String, contents: CardContents): List<CardRule> {
        val q = normalizeKey(query)
        if (q.length < 2) return emptyList()
        val fields = fields(contents)
        fun hits(list: List<String>) = list.filter { q in normalizeKey(it) }.take(NAMED_MOST)
        return (hits(genres).map { CardRule(RuleField.GENRE, RuleOp.IS, it) } + hits(labels).map { CardRule(RuleField.LABEL, RuleOp.IS, it) } +
            playlists.filter { q in normalizeKey(it.second) }.take(NAMED_MOST).map { (id, name) -> CardRule(RuleField.PLAYLIST, RuleOp.IN, id, name.withoutCommas()) })
            .filter { it.field in fields }
    }
}

/** Names are kept between commas, so one of its own would make two of it. */
private fun String.withoutCommas() = replace(',', ' ').trim()

/** Release types as the servers tag them, to tap. */
private val RELEASE_TYPES = listOf("Album", "EP", "Single", "Compilation", "Live", "Soundtrack", "Remix", "DJ-mix")
private const val NAMED_MOST = 6

/** A box of the card's page, on glass as any card is. */
@Composable
internal fun BuilderBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(color = glassBoxFill, shape = glassCardShape, modifier = modifier.fillMaxWidth().glassBoxEdge(glassCardShape)) { content() }
}

/** A rule read as a sentence, what was chosen standing out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuleSentence(rule: CardRule, modifier: Modifier = Modifier) = Sentence(rule.sentence.map { it.text to it.strong }, modifier)

/** Words in a line that wraps, the strong ones on the accent's tint. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Sentence(words: List<Pair<String, Boolean>>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.Tight), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        words.forEach { (text, strong) ->
            if (strong) {
                Text(
                    text, style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clip(RoundedCornerShape(Corner.Piece)).background(Accent.copy(alpha = WORD_TINT)).padding(horizontal = Space.Small, vertical = Space.Tight),
                )
            } else {
                Text(text, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Space.Tight))
            }
        }
    }
}

private const val WORD_TINT = 0.24f

/**
 * A card's rules, each a sentence that opens it ([onOpen]), and its groups, each a set that counts as one. [onAdd] adds
 * a rule to the card (null), to a group, or, past the last one, to a new group.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RulesBox(card: PinnedCard, onOpen: (RuleSpot) -> Unit, onRemove: (RuleSpot) -> Unit, onAdd: (group: Int?) -> Unit) {
    val join = if (card.matchAll) "and" else "or"
    BuilderBox(Modifier.testTag("rulesBox")) {
        Column(Modifier.padding(vertical = Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            card.rules.forEachIndexed { i, rule ->
                if (i > 0) Join(join)
                RuleLine(rule, "rule-$i", { onOpen(RuleSpot(i)) }) { onRemove(RuleSpot(i)) }
            }
            card.groups.forEachIndexed { g, group ->
                if (g > 0 || card.rules.isNotEmpty()) Join(join)
                GroupLines(group, g, card.matchAll, onOpen, onRemove, onAdd)
            }
            if (!card.hasRule) Box(Modifier.padding(horizontal = Space.Medium)) { Hint("No rules yet. Add one: a genre, a record label, years, a playlist…") }
            FlowRow(Modifier.padding(horizontal = Space.Medium), horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                AddButton("Add a rule", "addRule") { onAdd(null) }
                // A group says something only beside another rule.
                if (card.hasRule) AddButton("Add a group", "addGroup") { onAdd(card.groups.size) }
            }
        }
    }
}

@Composable
internal fun AddButton(text: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
        Icon(Icons.Rounded.Add, null)
        Text(text, Modifier.padding(start = Space.Small))
    }
}

@Composable
private fun Join(word: String) =
    Text(word, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.Medium))

@Composable
private fun RuleLine(rule: CardRule, tag: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Change the rule", onClick = onOpen).padding(start = Space.Medium).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RuleSentence(rule, Modifier.weight(1f).padding(vertical = Space.Small))
        IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Remove the rule: ${rule.text}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun GroupLines(
    group: RuleGroup, g: Int, matchAll: Boolean, onOpen: (RuleSpot) -> Unit, onRemove: (RuleSpot) -> Unit, onAdd: (Int?) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = Space.Medium).testTag("group-$g")) {
        Box(Modifier.width(GROUP_LINE).fillMaxHeight().clip(Corner.Round).background(Accent))
        Column(Modifier.weight(1f)) {
            Text(
                if (matchAll) "any of these" else "all of these", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Medium),
            )
            group.rules.forEachIndexed { i, rule -> RuleLine(rule, "group-$g-rule-$i", { onOpen(RuleSpot(i, g)) }) { onRemove(RuleSpot(i, g)) } }
            TextButton(onClick = { onAdd(g) }, modifier = Modifier.testTag("addToGroup-$g")) { Text("Add to this group") }
        }
    }
}

private val GROUP_LINE = 3.dp

/** Changing one rule, over the card's page: each change is on the card at once, and [counted] says what that leaves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleSheet(
    rule: CardRule, choices: RuleChoices, counted: String?, names: suspend (RuleField, String) -> List<String>,
    onChange: (CardRule) -> Unit, onRemove: () -> Unit, onDone: () -> Unit,
) {
    SiansaSheet(onDismiss = onDone) {
        RuleSheetBody(rule, choices, counted, names, onChange, onRemove, onDone)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuleSheetBody(
    rule: CardRule, choices: RuleChoices, counted: String?, names: suspend (RuleField, String) -> List<String> = { _, _ -> emptyList() },
    onChange: (CardRule) -> Unit, onRemove: () -> Unit, onDone: () -> Unit,
) {
    Column(Modifier.imePadding().padding(horizontal = Space.Page).padding(bottom = Space.Page).testTag("ruleSheet")) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Text(rule.field.label, style = TextStyles.Title, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("ruleName"))
            Chips {
                RuleOp.forField(rule.field).forEach { op ->
                    SiansaChip(selected = rule.op == op, onClick = { onChange(rule.copy(op = op)) }, label = { Text(op.label) }, modifier = Modifier.testTag("op-${op.name}"))
                }
            }
            when (rule.field.kind) {
                RuleKind.FLAG -> Unit
                RuleKind.TEXT -> TextValues(rule, choices.of(rule.field), names, onChange)
                RuleKind.LIST -> ListValues(rule, choices.playlists, onChange)
                RuleKind.NUMBER -> if (rule.field == RuleField.STARS) StarValues(rule, onChange) else NumberValues(rule, onChange)
                RuleKind.AGE -> AgeValues(rule, onChange)
            }
        }
        if (counted != null) Text(counted, style = TextStyles.Heading, modifier = Modifier.padding(top = Space.Page).testTag("ruleCount"))
        Row(Modifier.fillMaxWidth().padding(top = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            OutlinedButton(onClick = onRemove, modifier = Modifier.testTag("ruleRemove")) { Text("Remove") }
            Button(onClick = onDone, modifier = Modifier.weight(1f).testTag("ruleDone")) { Text("Done") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) { content() }

/** A chosen value: a tap takes it off. */
@Composable
private fun ChosenChip(text: String, onRemove: () -> Unit) =
    SiansaChip(selected = true, onClick = onRemove, label = { Text(text) }, trailingIcon = { Icon(Icons.Rounded.Close, "Take off", Modifier.size(IconSize.Small)) }, modifier = Modifier.testTag("ruleChosen"))

/**
 * Words to compare with, any of them: the ones chosen, a field to type another in, and the library's own that fit what's
 * typed. What's typed counts at once, so nothing is lost when the sheet is closed on it.
 */
@Composable
private fun TextValues(rule: CardRule, known: List<String>, names: suspend (RuleField, String) -> List<String>, onChange: (CardRule) -> Unit) {
    var chosen by remember(rule.field) { mutableStateOf(rule.value.split(',').map { it.trim() }.filter { it.isNotEmpty() }) }
    var typed by remember(rule.field) { mutableStateOf("") }
    fun say(values: List<String>, text: String) {
        chosen = values
        typed = text
        onChange(rule.copy(value = (values + text.trim()).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.joinToString(", ")))
    }
    var found by remember(rule.field) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(rule.field, typed) {
        delay(TYPING_MS)
        found = if (typed.isBlank()) emptyList() else names(rule.field, typed)
    }
    if (chosen.isNotEmpty()) Chips { chosen.forEach { v -> ChosenChip(v) { say(chosen - v, typed) } } }
    OutlinedTextField(
        typed, { text -> if (',' in text) say(chosen + text.split(',').map { it.trim() }.filter { it.isNotEmpty() }, "") else say(chosen, text) },
        singleLine = true, shape = FieldShape.Line, leadingIcon = { Icon(Icons.Rounded.Search, null) },
        placeholder = { Text(if (chosen.isEmpty()) "Type or pick one" else "Add another") },
        modifier = Modifier.fillMaxWidth().testTag("ruleValue"),
    )
    val key = normalizeKey(typed)
    val offered = (known.filter { key in normalizeKey(it) } + found).map { it.withoutCommas() }.distinctBy { it.lowercase() }
        .filter { s -> chosen.none { it.equals(s, ignoreCase = true) } }.take(OFFERED_MOST)
    Offered(offered) { say(chosen + it, "") }
}

@Composable
private fun Offered(names: List<String>, onPick: (String) -> Unit) {
    if (names.isEmpty()) return
    Chips(Modifier.heightIn(max = OFFERED_HEIGHT).verticalScroll(rememberScrollState())) {
        names.forEach { SiansaChip(selected = false, onClick = { onPick(it) }, label = { Text(it) }, modifier = Modifier.testTag("ruleOffer")) }
    }
}

/** The playlists, by their ids; their names are kept beside them to show. */
@Composable
private fun ListValues(rule: CardRule, playlists: List<Pair<String, String>>, onChange: (CardRule) -> Unit) {
    val ids = rule.value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    // A playlist that's gone keeps the name it was picked by.
    val kept = ids.zip(rule.value2.split(',').map { it.trim() }).toMap()
    val byId = playlists.toMap()
    fun name(id: String) = (byId[id] ?: kept[id] ?: "A playlist that's gone").withoutCommas()
    fun set(now: List<String>) = onChange(rule.copy(value = now.joinToString(","), value2 = now.joinToString(", ") { name(it) }))
    var typed by remember { mutableStateOf("") }
    if (ids.isNotEmpty()) Chips { ids.forEach { id -> ChosenChip(name(id)) { set(ids - id) } } }
    if (playlists.size > SEARCHED_FROM) OutlinedTextField(
        typed, { typed = it }, singleLine = true, shape = FieldShape.Line, leadingIcon = { Icon(Icons.Rounded.Search, null) },
        placeholder = { Text("Find a playlist") }, modifier = Modifier.fillMaxWidth().testTag("ruleValue"),
    )
    val key = normalizeKey(typed)
    val offered = playlists.filter { it.first !in ids && key in normalizeKey(it.second) }.take(OFFERED_MOST)
    if (offered.isNotEmpty()) Chips(Modifier.heightIn(max = OFFERED_HEIGHT).verticalScroll(rememberScrollState())) {
        offered.forEach { (id, name) ->
            SiansaChip(selected = false, onClick = { typed = ""; set(ids + id) }, label = { Text(name) }, modifier = Modifier.testTag("ruleOffer"))
        }
    }
}

@Composable
private fun StarValues(rule: CardRule, onChange: (CardRule) -> Unit) = Chips {
    (0..5).forEach { n ->
        SiansaChip(selected = rule.value.trim() == "$n", onClick = { onChange(rule.copy(value = "$n")) }, modifier = Modifier.testTag("ruleStars-$n"),
            label = { Text(if (n == 0) "None" else if (n == 1) "1 star" else "$n stars") })
    }
}

@Composable
private fun NumberValues(rule: CardRule, onChange: (CardRule) -> Unit) {
    if (rule.op == RuleOp.BETWEEN) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            NumberField("From", rule.value, Modifier.weight(1f).testTag("ruleValue"), rule.field.unit) { onChange(rule.copy(value = it)) }
            NumberField("To", rule.value2, Modifier.weight(1f).testTag("ruleValue2"), rule.field.unit) { onChange(rule.copy(value2 = it)) }
        }
    } else {
        NumberField(rule.field.label, rule.value, Modifier.fillMaxWidth().testTag("ruleValue"), rule.field.unit) { onChange(rule.copy(value = it)) }
    }
    if (rule.field == RuleField.YEAR) Chips {
        listOf(1970, 1980, 1990, 2000, 2010, 2020).forEach { d ->
            SiansaChip(selected = rule.op == RuleOp.BETWEEN && rule.value == "$d" && rule.value2 == "${d + 9}",
                onClick = { onChange(rule.copy(op = RuleOp.BETWEEN, value = "$d", value2 = "${d + 9}")) },
                label = { Text("${d % 100}s".padStart(3, '0')) })
        }
    }
}

@Composable
private fun AgeValues(rule: CardRule, onChange: (CardRule) -> Unit) {
    NumberField("Days", rule.value, Modifier.fillMaxWidth().testTag("ruleValue"), "days") { onChange(rule.copy(value = it)) }
    Chips {
        listOf(7 to "A week", 30 to "A month", 90 to "3 months", 365 to "A year").forEach { (days, name) ->
            SiansaChip(selected = rule.value == "$days", onClick = { onChange(rule.copy(value = "$days")) }, label = { Text(name) })
        }
    }
}

/** Picking what a new rule goes by, over the card's page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RulePickerSheet(contents: CardContents, choices: RuleChoices, onDismiss: () -> Unit, onPick: (CardRule) -> Unit) {
    SiansaSheet(onDismiss = onDismiss) { RulePicker(contents, choices, onPick = onPick) }
}

/** What a rule can go by, under what it asks; typing finds one by its name, or a genre, a label or a playlist as a whole rule. */
@Composable
internal fun RulePicker(contents: CardContents, choices: RuleChoices, first: String = "", onPick: (CardRule) -> Unit) {
    var query by remember { mutableStateOf(first) }
    val key = normalizeKey(query)
    val fields = choices.fields(contents).filter { key in normalizeKey(it.label) }
    val named = choices.named(query, contents)
    Column(
        Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Space.Page).padding(bottom = Space.Section).testTag("ruleFields"),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        Text("What should it go by?", style = TextStyles.Title, fontWeight = FontWeight.Bold)
        OutlinedTextField(query, { query = it }, singleLine = true, shape = FieldShape.Line, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text("Find, like year or jazz") }, modifier = Modifier.fillMaxWidth().testTag("ruleSearch"))
        if (named.isNotEmpty()) {
            SheetPart("In your library")
            Chips {
                named.forEach { rule ->
                    SiansaChip(selected = false, onClick = { onPick(rule) }, modifier = Modifier.testTag("ruleNamed"),
                        label = { Text(if (rule.field == RuleField.PLAYLIST) "Playlist: ${rule.value2}" else "${rule.field.label}: ${rule.value}") })
                }
            }
        }
        RuleAbout.entries.forEach { about ->
            val here = fields.filter { it.about == about }
            if (here.isNotEmpty()) {
                SheetPart(about.label)
                Chips {
                    here.forEach { field ->
                        SiansaChip(selected = false, onClick = { onPick(CardRule.of(field)) }, label = { Text(if (field == RuleField.LIKED) "When favourited" else field.label) }, modifier = Modifier.testTag("field-${field.name}"))
                    }
                }
            }
        }
        if (fields.isEmpty() && named.isEmpty()) Hint("Nothing found.")
    }
}

private const val TYPING_MS = 200L
private const val OFFERED_MOST = 40
private const val SEARCHED_FROM = 8
private val OFFERED_HEIGHT = 196.dp
