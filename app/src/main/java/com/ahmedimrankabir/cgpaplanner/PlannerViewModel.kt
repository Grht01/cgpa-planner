package com.ahmedimrankabir.cgpaplanner

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PlannerViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PlannerStore(app)
    // Operations run one at a time, in order. Android may recreate the app while a file picker is open and
    // deliver the chosen file before the records are loaded; that request now waits instead of being dropped.
    private val operations = Mutex()
    var data by mutableStateOf(PlannerData())
        private set
    var loaded by mutableStateOf(false)
        private set
    var busy by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    private var backupMark by mutableIntStateOf(0)
    // True once after each finished trimester until a backup is saved or the reminder is postponed.
    val backupDue: Boolean get() = AcademicEngine.finishedTrimesters(data) > backupMark
    // Session-only simulation. It is never persisted or included in exports.
    var expected by mutableStateOf<List<CourseAttempt>>(emptyList())
        private set

    init { load() }

    fun clearNotice() { notice = null }

    private fun runInOrder(block: suspend () -> Unit) {
        viewModelScope.launch {
            operations.withLock {
                busy = true
                try { block() } finally { busy = false }
            }
        }
    }

    fun load() = runInOrder {
        try {
            val (records, mark) = withContext(Dispatchers.IO) { store.load() to store.loadBackupMark() }
            data = records
            backupMark = mark
            loadError = null
            loaded = true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            loadError = "Could not read saved records. Retry or restore a valid backup. Existing data has not been reset. ${e.message ?: ""}"
        }
    }

    // Read `data` inside the block, never before it, so a queued operation sees the loaded records.
    private fun task(success: String, allowWhenLoadFailed: Boolean = false, block: suspend () -> Unit) = runInOrder {
        if (!loaded && !allowWhenLoadFailed) {
            notice = "Restore a valid backup or retry loading before making changes."
        } else {
            try { block(); notice = success }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { notice = "Operation failed: ${e.message ?: e.javaClass.simpleName}" }
        }
    }

    fun postponeBackup() = markBackedUp(data)

    private fun markBackedUp(records: PlannerData) {
        backupMark = AcademicEngine.finishedTrimesters(records)
        store.saveBackupMark(backupMark)
    }

    // Changes are applied to the latest records, so an old screen can never overwrite newer data.
    fun update(change: (PlannerData) -> PlannerData) = task("Saved on this device.") {
        val next = change(data)
        withContext(Dispatchers.IO) { store.save(next) }
        data = next
    }

    fun updateExpected(attempts: List<CourseAttempt>) {
        try {
            AcademicEngine.simulate(data, attempts)
            expected = attempts
        } catch (e: Exception) { notice = e.message ?: "Invalid scenario." }
    }

    fun restore(uri: Uri) = task("Backup restored.", allowWhenLoadFailed = true) {
        val restored = withContext(Dispatchers.IO) {
            PlannerJson.decode(store.readUri(uri)).also { store.save(it) }
        }
        data = restored
        markBackedUp(restored)
        expected = emptyList()
        loadError = null
        loaded = true
    }

    fun importCurriculum(uri: Uri) = task("Curriculum replaced with CSV courses.") {
        val current = data
        data = withContext(Dispatchers.IO) {
            val courses = Csv.importCurriculum(store.readUri(uri).toString(Charsets.UTF_8))
            current.copy(curriculum = courses).also { store.save(it) }
        }
    }

    fun backup(uri: Uri) = task("Backup saved.") {
        val current = data
        withContext(Dispatchers.IO) { store.writeUri(uri, PlannerJson.encode(current)) }
        markBackedUp(current)
    }

    fun exportCsv(uri: Uri) = task("CSV exported.") {
        val current = data
        withContext(Dispatchers.IO) { store.writeUri(uri, Csv.exportRecords(current).toByteArray(Charsets.UTF_8)) }
    }

    fun exportPdf(uri: Uri) = task("PDF exported.") {
        val current = data
        withContext(Dispatchers.IO) { store.exportPdf(uri, current) }
    }
}
