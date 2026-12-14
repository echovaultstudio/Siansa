package app.siansa.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** What a restore brought back. */
data class RestoreResult(val stores: Int, val files: Int, val createdAt: Long)

/**
 * Saves and restores a backup of everything you set up in Siansa (see [BackupData]), to a file you pick or,
 * once a day, to a folder you choose. Passwords, tokens and API keys are never in a backup.
 */
class Backups(
    context: Context,
    /** How a password or key is sealed on this phone, and opened: the Android Keystore's, except in a test. */
    private val seal: (String) -> String = SecretBox::encrypt,
    private val open: (String) -> String = SecretBox::decrypt,
    /** Starts the daily backup or stops it: WorkManager's job, except in a test. */
    private val daily: ((on: Boolean) -> Unit)? = null,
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
            prefs.edit().putBoolean(KEY_BEATS_ON, true).putString(KEY_BEATS_PASS, seal(password)).remove(KEY_BEATS_LAST_ERROR).apply()
            AppLog.i("Backup", "Backups to Siansa Beats on, once a day")
        }
        schedule()
    }

    /** The daily backup runs while there's somewhere for it to go: a folder, Siansa Beats or both. */
    private fun schedule() {
        daily?.let { return it(folder != null || beatsOn) }
        if (folder == null && !beatsOn) {
            WorkManager.getInstance(app).cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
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

    /** Restores a backup locked with a backup password ([locked], as Siansa Beats handed it back), opened with [password]. */
    suspend fun restoreLocked(locked: ByteArray, password: String): RestoreResult = withContext(Dispatchers.IO) {
        restore(BackupLock.unlock(locked, password), withSecrets = true)
    }

    private fun version(): String = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()

    /** The folder chosen for automatic backups, or null when they're off. */
    val folder: Uri? get() = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse)
    val lastAutoAt: Long get() = prefs.getLong(KEY_LAST_AT, 0)
    val lastAutoError: String? get() = prefs.getString(KEY_LAST_ERROR, null)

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
            .associate { it.name to it.readText() }
        val secrets = if (withSecrets) BackupRules.secretsOf(stores, open) else emptyMap()
        BackupRules.pack(stores, files, System.currentTimeMillis(), version(), secrets).also {
            // How many, never what: a password or a key is in no log.
            AppLog.i("Backup", "Made a backup: ${stores.size} settings stores, ${files.size} files, ${it.length / 1024} KB" +
                if (withSecrets) ", ${secrets.values.sumOf { s -> s.size }} passwords and keys" else "")
        }
    }

    suspend fun saveTo(uri: Uri) = withContext(Dispatchers.IO) {
        val text = create()
        val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("The file couldn't be opened")
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /**
     * Replaces settings and on-phone data with the backup's. Passwords, tokens and keys already on the phone
     * are kept. The app must restart afterwards, since much of this is kept in memory.
     */
    suspend fun restoreFrom(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val text = app.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw BackupException("The file couldn't be opened")
        restore(text)
    }

    /**
     * Replaces settings and on-phone data with those of the backup [text]. Its passwords, tokens and keys, when it
     * has them (a backup that was locked), are sealed again for this phone; the ones it hasn't stay as they are. This
     * phone's own link to Siansa Beats stays whatever the backup says ([BackupRules.OWN_LINK]).
     */
    internal fun restore(text: String, withSecrets: Boolean = false): RestoreResult {
        // Only a backup that was locked brings passwords and keys ([withSecrets]): a file never has them, and one made
        // by hand to say it has mustn't be able to set a password or a key on this phone.
        val data = BackupRules.unpack(text).let { if (withSecrets) it else it.copy(secrets = emptyMap()) }
        val connections = app.getSharedPreferences(BackupRules.CONNECTIONS, Context.MODE_PRIVATE)
        // This phone's own link to Siansa Beats, set or not: put back as it is after the backup's settings are in.
        val ownLink = BackupRules.OWN_LINK.associateWith { connections.getString(it, null) }
        data.prefs.forEach { (name, values) ->
            val store = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            val edit = store.edit()
            // A backup with its secrets says all of them: one it hasn't (no token for a service, since it had none)
            // goes too, or the phone's old token would be sent to the address the backup brings. A file's leaves them.
            store.all.keys.filterNot { !withSecrets && BackupRules.isSecret(name, it) }.forEach { edit.remove(it) }
            values.forEach { (key, saved) ->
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
            values.forEach { (key, plain) -> edit.putString(key, seal(plain)) }
            edit.commit()
        }
        connections.edit().also { edit ->
            ownLink.forEach { (key, value) -> if (value == null) edit.remove(key) else edit.putString(key, value) }
        }.commit()
        data.files.forEach { (name, json) ->
            val file = File(app.filesDir, name)
            val tmp = File(app.filesDir, "$name.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
        AppLog.i("Backup", "Restored a backup from ${Date(data.createdAt)}: ${data.prefs.size} settings stores, ${data.files.size} files" +
            if (data.secrets.isNotEmpty()) ", ${data.secrets.values.sumOf { it.size }} passwords and keys" else "")
        return RestoreResult(data.prefs.size, data.files.size, data.createdAt)
    }

    /** Turns automatic backups on for [tree] (a folder picked in the system file picker), or off with null. */
    fun setFolder(tree: Uri?) {
        val resolver = app.contentResolver
        folder?.let { old ->
            if (old != tree) runCatching { resolver.releasePersistableUriPermission(old, RW) }
        }
        if (tree == null) {
            prefs.edit().remove(KEY_FOLDER).remove(KEY_LAST_ERROR).apply()
            schedule()
            AppLog.i("Backup", "Automatic backups off")
            return
        }
        resolver.takePersistableUriPermission(tree, RW)
        prefs.edit().putString(KEY_FOLDER, tree.toString()).remove(KEY_LAST_ERROR).apply()
        schedule()
        AppLog.i("Backup", "Automatic backups on, once a day")
    }

    /** Writes a backup to the chosen folder and deletes the oldest automatic ones beyond [BackupRules.KEEP]. */
    suspend fun backUpToFolder(): Boolean = withContext(Dispatchers.IO) {
        val tree = folder ?: return@withContext false
        try {
            val resolver = app.contentResolver
            val parentId = DocumentsContract.getTreeDocumentId(tree)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId)
            val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(Date())
            val doc = DocumentsContract.createDocument(resolver, parent, "application/json", BackupRules.autoName(stamp))
                ?: throw IOException("The folder can't be written to")
            val text = create()
            val out = resolver.openOutputStream(doc, "wt") ?: throw IOException("The backup file couldn't be opened")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }

            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            val existing = HashMap<String, String>()
            resolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    existing[name] = id
                }
            }
            BackupRules.autoBackupsToDelete(existing.keys.toList()).forEach { name ->
                val id = existing[name] ?: return@forEach
                runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
                    .onFailure { AppLog.w("Backup", "Couldn't delete an old backup: ${it.message}") }
            }
            prefs.edit().putLong(KEY_LAST_AT, System.currentTimeMillis()).remove(KEY_LAST_ERROR).apply()
            AppLog.i("Backup", "Automatic backup saved")
            true
        } catch (e: Exception) {
            prefs.edit().putString(KEY_LAST_ERROR, e.message ?: e.javaClass.simpleName).apply()
            AppLog.w("Backup", "Automatic backup failed: ${e.message ?: e.javaClass.simpleName}")
            false
        }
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
        const val RW = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

/** The daily automatic backup. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val backups = Backups(applicationContext)
        // A failure is shown in Settings → Backup; the next day's run tries again.
        if (backups.folder != null) backups.backUpToFolder()
        if (backups.beatsOn) {
            val graph = (applicationContext as? app.siansa.SiansaApp)?.graph ?: return Result.success()
            val user = app.siansa.net.BeatsListens.listener(graph.settings.state.value)
            backups.backUpToBeats { locked, device, name, version -> graph.beats.keepBackup(user, device, "phone", name, version, locked) }
        }
        return Result.success()
    }
}
