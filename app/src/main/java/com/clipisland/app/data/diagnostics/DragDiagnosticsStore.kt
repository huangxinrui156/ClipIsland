package com.clipisland.app.data.diagnostics

import com.clipisland.app.data.model.DragDiagnosticRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 内存级拖放遥测记录（仅保留最近 30 条，不落盘、不联网），
 * 用于在 OPPO Find X9 Pro / ColorOS 17 上验证跨应用拖放是否被系统或 ChatGPT 接受。
 */
class DragDiagnosticsStore {
    private val _records = MutableStateFlow<List<DragDiagnosticRecord>>(emptyList())
    val records: StateFlow<List<DragDiagnosticRecord>> = _records.asStateFlow()

    fun add(record: DragDiagnosticRecord) {
        val updated = (listOf(record) + _records.value).take(MAX_RECORDS)
        _records.value = updated
    }

    fun updateLatestDropResult(accepted: Boolean, note: String? = null) {
        val current = _records.value
        if (current.isEmpty()) return
        val first = current.first()
        if (first.dropAccepted != null) return
        val updatedFirst = first.copy(
            dropAccepted = accepted,
            note = note ?: first.note
        )
        _records.value = listOf(updatedFirst) + current.drop(1)
    }

    fun clear() {
        _records.value = emptyList()
    }

    companion object {
        private const val MAX_RECORDS = 30
    }
}
