package app.siansa.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.siansa.log.AppLog
import app.siansa.net.EmbyLogins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Date
import java.util.concurrent.TimeUnit

/** What a restore brought back. */
data class RestoreResult(val stores: Int, val files: Int, val createdAt: Long)

/**
 * Saves and restores a backup of everything you set up in Siansa (see [BackupData]): to a file you pick, without
 * passwords, tokens and API keys, or to Siansa Beats, locked with a backup password and with them.
 */
class Backups(
    context: Context,
    /** How a password or key is sealed on this phone, and opened: the Android Keystore's, except in a test. */
    private val seal: (String) -> String = SecretBox::encrypt,
    private val open: (String) -> String = SecretBox::decrypt,
    /** Starts the backup's job with this plan, or stops it (null): WorkManager's, except in a test. */
    private val daily: ((plan: BackupPlan?) -> Unit)? = null,
) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("backup", Context.MODE_PRIVATE)

    /** Whether backups go to Siansa Beats (issue #1735): switched on, with a backup password kept on this phone. */
    val beatsOn: Boolean get() = prefs.getBoolean(KEY_BEATS_ON, false) && beatsPassword().isNotEmpty()
    val beatsLastAt: Long get() = prefs.getLong(KEY_BEATS_LAST_AT, 0)
    val beatsLastError: String? get() = prefs.getString(KEY_BEATS_LAST_ERROR, null)

    /** The backup password, sealed on this phone so the daily backup needs no asking; empty when none is set. */
    fun beatsPassword(): String = open(prefs.getString(KEY_BEATS_PASS, "").orEmpty())

    /** This phone's own id for Siansa Beats, which keeps the last backups of each device. Made once; never in a backup. */
    val deviceId: String
        get() = prefs.getString(KEY_DEVICE, null) ?: ("phone-" + java.util.UUID.randomUUID().toString().replace("-", "").take(12))
            .also { prefs.edit().putString(KEY_DEVICE, it).apply() }

    /** Backups to Siansa Beats on, locked with [password]; off with null, and the password is forgotten here. */
    fun setBeats(password: String?) {
        if (password == null) {
            prefs.edit().remove(KEY_BEATS_ON).remove(KEY_BEATS_PASS).remove(KEY_BEATS_LAST_ERROR).apply()
            AppLog.i("Backup", "Backups to Siansa Beats off")
        } else {
            require(password.length >= BackupLock.SHORTEST) { "A backup password has ${BackupLock.SHORTEST} characters or more" }
            val now = plan  // kept as it is, so a job started from here has a plan ([planJobOnce] leaves it be)
            prefs.edit().putBoolean(KEY_BEATS_ON, true).putString(KEY_BEATS_PASS, seal(password)).remove(KEY_BEATS_LAST_ERROR)
                .putString(KEY_EVERY, now.every.name).putString(KEY_TIME, now.time.name).putBoolean(KEY_CHARGING, now.charging).apply()
            AppLog.i("Backup", "Backups to Siansa Beats on: ${plan.every.label.lowercase()}, ${plan.time.label.lowercase()}")
        }
        schedule()
    }

    /** How often the backup to Siansa Beats runs, around which time, and whether only while charging (issue #1744). */
    val plan: BackupPlan
        get() = BackupPlan(
            BackupEvery.parse(prefs.getString(KEY_EVERY, null)), BackupTime.parse(prefs.getString(KEY_TIME, null)),
            prefs.getBoolean(KEY_CHARGING, false),
        )

    fun setPlan(plan: BackupPlan) {
        prefs.edit().putString(KEY_EVERY, plan.every.name).putString(KEY_TIME, plan.time.name).putBoolean(KEY_CHARGING, plan.charging).apply()
        AppLog.i("Backup", "Backup to Siansa Beats: ${plan.every.label.lowercase()}, ${plan.time.label.lowercase()}" + if (plan.charging) ", only while charging" else "")
        schedule()
    }

    /**
     * A job started before there was a plan (once a day, from whenever it was turned on, with no network needed) is
     * started again on the plan's times, once.
     */
    fun planJobOnce() {
        if (!beatsOn || prefs.contains(KEY_EVERY)) return
        setPlan(plan)
    }

    /** The backup's job runs while the backup to Siansa Beats is on, as [plan] says; it's stopped when it's off. */
    private fun schedule() {
        val now = if (beatsOn) plan else null
        daily?.let { return it(now) }
        val work = WorkManager.getInstance(app)
        if (now == null) {
            work.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(now.every.days.toLong(), TimeUnit.DAYS)
            .setInitialDelay(now.delayMs(System.currentTimeMillis(), java.util.TimeZone.getDefault()), TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiresCharging(now.charging)
                    // Offline it waits for a network instead of failing and waiting for the next time.
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        // Started again from the new time: an update would keep the time it was first started from.
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    /**
     * Sends a backup to Siansa Beats, locked with the backup password, with the passwords and keys in it. [keep] is
     * the call that hands the locked backup over ([app.siansa.net.BeatsApi.keepBackup]).
     */
    suspend fun backUpToBeats(keep: suspend (locked: ByteArray, device: String, name: String, version: String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val password = beatsPassword()
        if (!prefs.getBoolean(KEY_BEATS_ON, false) || password.isEmpty()) return@withContext false
        try {
            val locked = BackupLock.lock(create(withSecrets = true), password)
            keep(locked, deviceId, android.os.Build.MODEL.orEmpty(), version())
            prefs.edit().putLong(KEY_BEATS_LAST_AT, System.currentTimeMillis()).remove(KEY_BEATS_LAST_ERROR).apply()
            AppLog.i("Backup", "Backup sent to Siansa Beats (${locked.size / 1024} KB, locked)")
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            prefs.edit().putString(KEY_BEATS_LAST_ERROR, e.message ?: e.javaClass.simpleName).apply()
            AppLog.w("Backup", "The backup to Siansa Beats failed: ${e.message ?: e.javaClass.simpleName}")
            false
        }
    }

    /** Which backup was restored before Siansa started again (its date), once; null after that or when none was. */
    fun takeRestored(): Long? {
        val at = prefs.getLong(KEY_RESTORED, 0).takeIf { it > 0 } ?: return null
        prefs.edit().remove(KEY_RESTORED).commit()
        return at
    }

    /** Whether the restored backup file had another address for a login of this phone's, which then has to sign in again; once. */
    fun takeSignInAgain(): Boolean = prefs.getBoolean(KEY_SIGN_IN_AGAIN, false).also { prefs.edit().remove(KEY_SIGN_IN_AGAIN).commit() }

    /** Restores a backup locked with a backup password ([locked], as Siansa Beats handed it back), opened with [password]. */
    suspend fun restoreLocked(locked: ByteArray, password: String): RestoreResult = withContext(Dispatchers.IO) {
        restore(BackupLock.unlock(locked, password), withSecrets = true)
    }

    private fun version(): String = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()

    /** The backup as text; [withSecrets] only for one that's then locked with a backup password. */
    suspend fun create(withSecrets: Boolean = false): String = withContext(Dispatchers.IO) {
        val names = File(app.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty()
            .map { it.name }
            .filter { it.endsWith(".xml") }
            .map { it.removeSuffix(".xml") }
            .filter { BackupRules.includesPrefs(it) }
        val stores = names.associateWith { app.getSharedPreferences(it, Context.MODE_PRIVATE).all }
        val files = app.filesDir.listFiles().orEmpty()
            .filter { it.isFile && BackupRules.includesFile(it.name) }
            .associate { it.name to it.readText() } + playHistories()
        val secrets = if (withSecrets) BackupRules.secretsOf(stores, open) else emptyMap()
        BackupRules.pack(stores, files, System.currentTimeMillis(), version(), secrets).also {
            // How many, never what: a password or a key is in no log.
            AppLog.i("Backup", "Made a backup: ${stores.size} settings stores, ${files.size} files, ${it.length / 1024} KB" +
                if (withSecrets) ", ${secrets.values.sumOf { s -> s.size }} passwords and keys" else "")
        }
    }

    /** Each login's play history, which is in a database on the phone and the file it used to be in a backup ([PlayHistory.export]). */
    private suspend fun playHistories(): Map<String, String> = Users.ids(app).filter { PlayHistory.exists(app, it) }.mapNotNull { user ->
        val history = PlayHistory(app, user)
        try {
            history.export()?.let { UserFiles.scoped(PlayHistory.OLD_FILE, user) to it }
        } finally {
            history.close()
        }
    }.toMap()

    suspend fun saveTo(uri: Uri) = withContext(Dispatchers.IO) {
        val text = create()
        val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("The file couldn't be opened")
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /**
     * Replaces settings and on-phone data with the backup's. Passwords, tokens and keys already on the phone
     * are kept where the backup has the same address for them ([BackupLogins]). The app must restart afterwards, since
     * much of this is kept in memory.
     */
    suspend fun restoreFrom(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val text = app.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw BackupException("The file couldn't be opened")
        restore(text)
    }

    /**
     * Replaces settings and on-phone data with those of the backup [text]. Its passwords, tokens and keys, when it
     * has them (a backup that was locked), are sealed again for this phone. A file has none: this phone's own stay, but for
     * a login whose address the file changes ([BackupLogins]), or a made-up file would have them sent to its server. This
     * phone's own link to Siansa Beats stays whatever the backup says ([BackupRules.OWN_LINK]), and with a file the one
     * to AudioMuse-AI too ([BackupRules.OWN_AUDIOMUSE]).
     */
    internal fun restore(text: String, withSecrets: Boolean = false): RestoreResult = Users.withoutClearing { restoreNow(text, withSecrets) }

    private fun restoreNow(text: String, withSecrets: Boolean): RestoreResult {
        // Only a backup that was locked brings passwords and keys ([withSecrets]): a file never has them, and one made
        // by hand to say it has mustn't be able to set a password or a key on this phone. Only the Last.fm API key an
        // earlier file still has comes back, on a phone without one.
        val data = BackupRules.unpack(text).let { if (withSecrets) it else it.copy(secrets = missingHere(it.secrets)) }
        // The plays in the backup are added to the ones here when the app starts again, so an older backup takes none
        // away. Those of another login don't stay beside them.
        for (user in data.prefs.keys.filter { UserFiles.base(it) == "settings" }.map(UserFiles::userOf)) {
            if (!sameLogin(data, user)) PlayHistory.empty(app, user) else kotlinx.coroutines.runBlocking { PlayHistory.settle(app, user) }
        }
        // First of all, so a password is never kept beside an address from the file, not even when this is cut short.
        val signInAgain = !withSecrets && dropMovedLogins(data)
        // This phone's own links, set or not: left as they are.
        val ownLinks = if (withSecrets) BackupRules.OWN_LINK else BackupRules.OWN_LINK + BackupRules.OWN_AUDIOMUSE + SEEDED
        // Which of AudioMuse-AI's servers is a user's goes with its address, though it's in each user's own settings.
        fun isOwn(store: String, key: String) = key in ownLinks && (store == BackupRules.CONNECTIONS || key == "am_server")
        data.prefs.forEach { (name, values) ->
            val store = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            val edit = store.edit()
            // A backup with its secrets says all of them: one it hasn't (no token for a service, since it had none)
            // goes too, or the phone's old token would be sent to the address the backup brings. A file's leaves them.
            store.all.keys.filterNot { isOwn(name, it) || !withSecrets && BackupRules.isSecret(name, it) }.forEach { edit.remove(it) }
            values.filterKeys { !isOwn(name, it) }.forEach { (key, saved) ->
                when (val value = BackupRules.decodeValue(saved)) {
                    is String -> edit.putString(key, value)
                    is Boolean -> edit.putBoolean(key, value)
                    is Int -> edit.putInt(key, value)
                    is Long -> edit.putLong(key, value)
                    is Float -> edit.putFloat(key, value)
                    is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
                    else -> AppLog.w("Backup", "Skipped a setting that couldn't be read: $name/$key")
                }
            }
            edit.commit()
        }
        data.secrets.forEach { (name, values) ->
            val edit = app.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            values.filterKeys { !isOwn(name, it) }.forEach { (key, plain) -> edit.putString(key, if (BackupRules.isUnsealed(name, key)) plain else seal(plain)) }
            edit.commit()
        }
        data.files.forEach { (name, json) ->
            val file = File(app.filesDir, name)
            val tmp = File(app.filesDir, "$name.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
        // Said when Siansa is back; this store is in no backup, so the restore doesn't wipe it.
        prefs.edit().putLong(KEY_RESTORED, data.createdAt.coerceAtLeast(1)).putBoolean(KEY_SIGN_IN_AGAIN, signInAgain).commit()
        AppLog.i("Backup", "Restored a backup from ${Date(data.createdAt)}: ${data.prefs.size} settings stores, ${data.files.size} files" +
            if (data.secrets.isNotEmpty()) ", ${data.secrets.values.sumOf { it.size }} passwords and keys" else "")
        return RestoreResult(data.prefs.size, data.files.size, data.createdAt)
    }

    /**
     * Forgets this phone's passwords, tokens and keys for each login that has another address in the backup file [data]
     * ([BackupLogins]). Whether there were any to sign in with again.
     */
    private fun dropMovedLogins(data: BackupData): Boolean {
        // The address AudioMuse-AI and others had in a user's own settings before they were shared is taken over from there
        // while this isn't set ([sharedStore]): a file's would come in that way.
        app.getSharedPreferences(BackupRules.CONNECTIONS, Context.MODE_PRIVATE).edit().putBoolean(SEEDED, true).commit()
        val moved = BackupLogins.moved(data.prefs) { app.getSharedPreferences(it, Context.MODE_PRIVATE).all }
        var dropped = false
        moved.forEach { (name, secrets) ->
            val store = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            val had = secrets.filter { !store.getString(it, "").isNullOrEmpty() }
            if (had.isEmpty()) return@forEach
            store.edit().also { edit -> had.forEach { edit.remove(it) } }.commit()
            AppLog.i("Backup", "The backup has another address for a login in $name: ${had.size} passwords and keys forgotten")
            // Siansa gets a new Emby token by itself, with the password.
            if (UserFiles.base(name) != EmbyLogins.STORE) dropped = true
        }
        return dropped
    }

    /** Of a backup file's [secrets], the ones the settings keep unsealed and this phone has none of. */
    private fun missingHere(secrets: Map<String, Map<String, String>>): Map<String, Map<String, String>> =
        secrets.mapValues { (name, values) ->
            val here = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            values.filterKeys { BackupRules.isUnsealed(name, it) && here.getString(it, "").isNullOrEmpty() }
        }.filterValues { it.isNotEmpty() }

    /** Whether [user] is on the same server under the same name in the backup [data] as on this phone now. */
    private fun sameLogin(data: BackupData, user: Int): Boolean {
        val name = UserFiles.scoped("settings", user)
        val here = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        val there = data.prefs[name].orEmpty()
        fun same(key: String, plain: (String) -> String?): Boolean =
            plain(here.getString(key, "").orEmpty()) == plain(there[key]?.let(BackupRules::decodeValue) as? String ?: "")
        return same("nd_url", UserFiles::serverKey) && same("nd_user") { it.trim().lowercase() }
    }

    /**
     * The automatic backup to a folder is gone (issue #1744): a phone that had one lets go of the folder it was given.
     * Its backups stay in the folder.
     */
    fun forgetFolder() {
        val tree = prefs.getString(KEY_FOLDER, null) ?: return
        runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(tree), RW) }
        prefs.edit().remove(KEY_FOLDER).remove(KEY_LAST_AT).remove(KEY_LAST_ERROR).apply()
        AppLog.i("Backup", "The automatic backup to a folder is gone: the folder was let go")
        schedule()
    }

    private companion object {
        const val WORK = "daily-backup"
        const val KEY_FOLDER = "folder"
        const val KEY_LAST_AT = "last_at"
        const val KEY_LAST_ERROR = "last_error"
        const val KEY_BEATS_ON = "beats_on"
        const val KEY_BEATS_PASS = "beats_pass"
        const val KEY_BEATS_LAST_AT = "beats_last_at"
        const val KEY_BEATS_LAST_ERROR = "beats_last_error"
        const val KEY_DEVICE = "device_id"
        const val KEY_EVERY = "beats_every"
        const val KEY_TIME = "beats_time"
        const val KEY_CHARGING = "beats_charging"
        const val KEY_RESTORED = "restored_from"
        const val KEY_SIGN_IN_AGAIN = "sign_in_again"
        const val RW = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

/** The backup to Siansa Beats, when [Backups.plan] says. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val backups = Backups(applicationContext)
        // A failure is shown in Settings › Backup; the next run tries again.
        if (backups.beatsOn) {
            val graph = (applicationContext as? app.siansa.SiansaApp)?.graph ?: return Result.success()
            val user = app.siansa.net.BeatsListens.listener(graph.settings.state.value)
            backups.backUpToBeats { locked, device, name, version -> graph.beats.keepBackup(user, device, "phone", name, version, locked) }
        }
        // Last, as either starts the job again, which would stop this run: an old folder let go, and a job from before
        // there was a plan put on the plan's times.
        backups.forgetFolder()
        backups.planJobOnce()
        return Result.success()
    }
}

/** How often the backup to Siansa Beats runs. */
enum class BackupEvery(val label: String, val days: Int) {
    DAY("Every day", 1), THREE_DAYS("Every 3 days", 3), WEEK("Every week", 7);

    companion object {
        fun parse(saved: String?): BackupEvery = entries.firstOrNull { it.name == saved } ?: DAY
    }
}

/** Around which time it runs: Android picks the moment, after this hour, when the phone allows. */
enum class BackupTime(val label: String, val hour: Int) {
    NIGHT("Night", 3), MORNING("Morning", 8), AFTERNOON("Afternoon", 14), EVENING("Evening", 20);

    companion object {
        fun parse(saved: String?): BackupTime = entries.firstOrNull { it.name == saved } ?: NIGHT
    }
}

/** When the backup to Siansa Beats runs: how often, from which hour, and whether only while charging. */
data class BackupPlan(val every: BackupEvery = BackupEvery.DAY, val time: BackupTime = BackupTime.NIGHT, val charging: Boolean = false) {
    /** From [nowMs] to the next [time]'s hour on the clock of [zone]: when the first run may start. */
    fun delayMs(nowMs: Long, zone: java.util.TimeZone): Long {
        val hour = time.hour  // outside: inside the calendar's block, "time" is the calendar's own
        val next = java.util.Calendar.getInstance(zone).apply {
            timeInMillis = nowMs
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs) add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        return next.timeInMillis - nowMs
    }
}
