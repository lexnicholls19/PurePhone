package com.lexnicholls.purephone

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class CleanableCategory(val title: String) {
    APK_INSTALLERS("Instaladores APK"),
    LARGE_FILES("Archivos Grandes (> 50 MB)"),
    EMPTY_FOLDERS("Carpetas Vacías")
}

data class CleanableItem(
    val id: String,
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val category: CleanableCategory,
    val isSelected: Boolean
)

class CleanerViewModel(application: Application) : AndroidViewModel(application) {

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasScanned = MutableStateFlow(false)
    val hasScanned: StateFlow<Boolean> = _hasScanned.asStateFlow()

    private val _scannedItems = MutableStateFlow<List<CleanableItem>>(emptyList())
    val scannedItems: StateFlow<List<CleanableItem>> = _scannedItems.asStateFlow()

    private val _snackbarEvent = MutableSharedFlow<String>()
    val snackbarEvent: SharedFlow<String> = _snackbarEvent.asSharedFlow()

    fun scanStorage() {
        viewModelScope.launch {
            _isScanning.value = true
            val items = withContext(Dispatchers.IO) {
                val list = mutableListOf<CleanableItem>()
                val rootDir = Environment.getExternalStorageDirectory()
                if (rootDir != null && rootDir.exists()) {
                    scanDir(rootDir, list)
                }
                list.sortWith(compareByDescending { it.sizeBytes })
                list
            }
            _scannedItems.value = items
            _isScanning.value = false
            _hasScanned.value = true
        }
    }

    private fun scanDir(dir: File, result: MutableList<CleanableItem>) {
        val pathLower = dir.absolutePath.lowercase(Locale.ROOT)
        if (pathLower.contains("/android/data") || pathLower.contains("/android/obb") || pathLower.contains("/.android_secure")) {
            return
        }

        val children = try {
            dir.listFiles()
        } catch (_: Exception) {
            null
        } ?: return

        if (children.isEmpty()) {
            if (dir.absolutePath != Environment.getExternalStorageDirectory()?.absolutePath) {
                result.add(
                    CleanableItem(
                        id = dir.absolutePath,
                        path = dir.absolutePath,
                        name = dir.name,
                        sizeBytes = 0L,
                        category = CleanableCategory.EMPTY_FOLDERS,
                        isSelected = true
                    )
                )
            }
            return
        }

        for (file in children) {
            if (file.isDirectory) {
                val nameLower = file.name.lowercase(Locale.ROOT)
                if (nameLower.startsWith(".") && nameLower != ".download") {
                    continue
                }
                scanDir(file, result)
            } else if (file.isFile) {
                val nameLower = file.name.lowercase(Locale.ROOT)
                val size = file.length()
                if (nameLower.endsWith(".apk")) {
                    result.add(
                        CleanableItem(
                            id = file.absolutePath,
                            path = file.absolutePath,
                            name = file.name,
                            sizeBytes = size,
                            category = CleanableCategory.APK_INSTALLERS,
                            isSelected = true
                        )
                    )
                } else if (size >= 50 * 1024 * 1024L) {
                    result.add(
                        CleanableItem(
                            id = file.absolutePath,
                            path = file.absolutePath,
                            name = file.name,
                            sizeBytes = size,
                            category = CleanableCategory.LARGE_FILES,
                            isSelected = false // Default unchecked for security
                        )
                    )
                }
            }
        }
    }

    fun toggleItemSelection(id: String) {
        _scannedItems.value = _scannedItems.value.map { item ->
            if (item.id == id) item.copy(isSelected = !item.isSelected) else item
        }
    }

    fun toggleCategorySelection(category: CleanableCategory, select: Boolean) {
        _scannedItems.value = _scannedItems.value.map { item ->
            if (item.category == category) item.copy(isSelected = select) else item
        }
    }

    fun deleteSelectedItems() {
        viewModelScope.launch {
            val selected = _scannedItems.value.filter { it.isSelected }
            if (selected.isEmpty()) return@launch

            val (deletedBytes, remaining) = withContext(Dispatchers.IO) {
                var freed = 0L
                val remainingList = _scannedItems.value.toMutableList()

                selected.forEach { item ->
                    val file = File(item.path)
                    val bytes = item.sizeBytes
                    val deleted = if (file.isDirectory) {
                        file.deleteRecursively()
                    } else {
                        file.delete()
                    }
                    if (deleted) {
                        freed += bytes
                        remainingList.removeAll { it.id == item.id }
                    }
                }
                Pair(freed, remainingList)
            }

            _scannedItems.value = remaining
            val formatted = formatBytes(deletedBytes)
            _snackbarEvent.emit("Se liberaron $formatted de almacenamiento")
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0) return "0 B"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
                mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
                kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
                else -> "$bytes B"
            }
        }
    }
}
