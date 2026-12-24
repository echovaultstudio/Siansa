package app.siansa.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

fun <T> Load<T>.valueOrNull(): T? = if (this is Load.Ok<T>) value else null

/** Runs [block] when [key] changes and exposes loading / result / error. */
// Lint can't see the assignment through the generic result; it's on the last line of the producer.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T> loadState(key: Any?, block: suspend () -> T): State<Load<T>> =
    produceState<Load<T>>(Load.Loading, key) {
        val result: Load<T> = try {
            Load.Ok(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading failed: ${e.message}")
            Load.Err(e.message ?: e.javaClass.simpleName)
        }
        this.value = result
    }

/**
 * [loadState] for a [part] of a [page] (its route): it starts with what the page showed last
 * ([app.siansa.data.ShownPages]), there in the first frame, and what [block] reads takes its place. It's read again when
 * [key] changes. A read that fails leaves what the page shows. When [block] asks a server, [onPhone] is what the phone
 * has of it meanwhile, a few frames after a page is opened for the first time; null when it has nothing.
 */
@Composable
fun <T> pageState(page: String, part: String, key: Any? = null, onPhone: (suspend () -> T?)? = null, block: suspend () -> T): State<Load<T>> =
    shownState(LocalGraph.current.shownPages, page, part, key, onPhone, block)

/** [pageState], from what's kept in [shown]. */
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
internal fun <T> shownState(
    shown: app.siansa.data.ShownPages, page: String, part: String, key: Any?, onPhone: (suspend () -> T?)? = null, block: suspend () -> T,
): State<Load<T>> {
    @Suppress("UNCHECKED_CAST")
    val first = remember<Load<T>>(page, part) { shown.of<Any>(page, part)?.let { Load.Ok(it as T) } ?: Load.Loading }
    return produceState(first, page, part, key) {
        if (value !is Load.Ok) onPhone?.let { read -> tried("$page ($part) on the phone", read)?.let { value = Load.Ok(it) } }
        try {
            value = Load.Ok(block().also { shown.keep(page, part, it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading $page ($part) failed: ${e.message}" + if (value is Load.Ok) " (showing what it had)" else "")
            if (value !is Load.Ok) value = Load.Err(e.message ?: e.javaClass.simpleName)
        }
    }
}

/** What [read] gives, or null when it fails: something else is read next. */
private suspend fun <T> tried(what: String, read: suspend () -> T?): T? = try {
    read()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppLog.w("Ui", "Reading $what failed: ${e.message}")
    null
}

/**
 * The title of a page named after what it shows: its [name], and nothing while that's still being read ([load]). A
 * stand-in word there ("Album") flashed before the name whenever a page took a moment. What [kind] of page it is shows
 * only when there's no name to come: it can't be read, or it has none.
 */
fun pageTitle(name: String?, load: Load<*>, kind: String): String = name ?: if (load is Load.Loading) "" else kind

/**
 * Like [loadState], for one of Home's rows ([name]): it starts with what the row showed last ([app.siansa.data.HomeStore]),
 * from memory at once or from the phone a moment later, and what [block] fetches takes its place when it's there. The
 * row is never empty in between, and a fetch that fails leaves what it showed. A list fetched for
 * the same [key] less than [freshMs] ago isn't fetched again.
 */
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T> keptLoadState(
    store: app.siansa.data.HomeStore,
    name: String,
    key: Any?,
    serializer: kotlinx.serialization.KSerializer<T>,
    freshMs: Long = 0,
    block: suspend () -> T,
): State<Load<T>> {
    val first: Load<T> = store.held<T>(name)?.let { Load.Ok(it.value) } ?: Load.Loading
    return produceState(first, key) {
        val wanted = key.toString()
        val held = store.read(name, serializer)
        if (held != null && value !is Load.Ok) value = Load.Ok(held.value)
        if (store.fresh(held, wanted, freshMs)) return@produceState
        try {
            val fetched = block()
            store.keep(name, wanted, fetched, serializer)
            value = Load.Ok(fetched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading $name failed: ${e.message}" + if (held != null) " (showing what it had)" else "")
            if (held == null) value = Load.Err(e.message ?: e.javaClass.simpleName)
        }
    }
}

/**
 * A part of Home ([name]) that's worked out a moment after it's drawn: it starts with what it showed last while the app
 * has been running ([app.siansa.data.HomeStore.seen]) and [initial] the first time, so coming back to Home draws it at
 * once, and what [producer] makes takes its place.
 */
@Composable
fun <T : Any> seenState(name: String, initial: T, vararg keys: Any?, producer: suspend () -> T): State<T> {
    val store = LocalGraph.current.homeStore
    return produceState(store.seen<T>(name) ?: initial, *keys) { value = producer().also { store.see(name, it) } }
}

/** [loadState] for a part of Home ([name]), starting with what it showed last while the app has been running ([seenState]). */
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T : Any> seenLoadState(name: String, key: Any?, block: suspend () -> T): State<Load<T>> {
    val store = LocalGraph.current.homeStore
    val seen: T? = store.seen(name)
    val first: Load<T> = if (seen != null) Load.Ok(seen) else Load.Loading
    return produceState(first, key) {
        try {
            value = Load.Ok(block().also { store.see(name, it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading $name failed: ${e.message}")
            // What it can't show any more (a card whose service is down) says so, as before.
            value = Load.Err(e.message ?: e.javaClass.simpleName)
        }
    }
}

/**
 * Like [loadState], but back to [Load.Loading] as soon as [key] changes, so a page shows the spinner while
 * the new choice loads instead of the old result, which looks like the app hanging (issue #189, time machine).
 */
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T> loadStateFresh(key: Any?, block: suspend () -> T): State<Load<T>> =
    produceState<Load<T>>(Load.Loading, key) {
        this.value = Load.Loading
        val result: Load<T> = try {
            Load.Ok(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading failed: ${e.message}")
            Load.Err(e.message ?: e.javaClass.simpleName)
        }
        this.value = result
    }

@Composable
fun <T> LoadBox(load: Load<T>, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    when (load) {
        is Load.Loading -> LateSpinner(modifier)
        is Load.Err -> ErrorText(load.message, modifier)
        // [modifier] (a page's padding) applies once it has loaded too: search's show-all pages started under the
        // title bar (issue #488). Pages pass their Scaffold padding here once, not again inside. Without a modifier
        // the content stays in its parent, so it can still align itself there (the lyrics' "No lyrics").
        is Load.Ok -> if (modifier == Modifier) content(load.value) else Box(modifier) { content(load.value) }
    }
}

/**
 * The spinner of what's being loaded, across the page. It shows only when that takes a while ([SPINNER_AFTER_MS]): most
 * of what the app shows is on the phone and there within a few frames, where a spinner only flashed. Its room is there
 * from the start.
 */
@Composable
fun LateSpinner(modifier: Modifier = Modifier, color: Color = ProgressIndicatorDefaults.circularColor) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SPINNER_AFTER_MS)
        late = true
    }
    Box(modifier.fillMaxWidth().padding(Space.Large).heightIn(min = SPINNER), contentAlignment = Alignment.Center) {
        if (late) CircularProgressIndicator(color = color)
    }
}

/** How long something is loaded before a spinner says so. */
private const val SPINNER_AFTER_MS = 400L

/** The spinner's own size. */
private val SPINNER = 40.dp

@Composable
fun ErrorText(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = TextStyles.Detail,
        modifier = modifier.padding(Space.Page),
    )
}
