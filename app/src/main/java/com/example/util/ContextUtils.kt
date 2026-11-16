package com.example.util

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast

private const val TAG = "ContextUtils"
const val MAX_SAFE_IPC_TEXT_LENGTH = 300_000

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> if (isFinishing || isDestroyed) null else this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Context.safeShowDatePicker(
    year: Int,
    month: Int,
    dayOfMonth: Int,
    onDateSet: (year: Int, month: Int, dayOfMonth: Int) -> Unit
): Boolean {
    val hostContext = findActivity() ?: return false
    return try {
        DatePickerDialog(
            hostContext,
            { _, selectedYear, selectedMonth, selectedDay ->
                onDateSet(selectedYear, selectedMonth, selectedDay)
            },
            year,
            month.coerceIn(0, 11),
            dayOfMonth.coerceIn(1, 31)
        ).show()
        true
    } catch (t: Throwable) {
        Log.e(TAG, "Erro ao abrir seletor de data", t)
        false
    }
}

fun Context.safeShowTimePicker(
    hourOfDay: Int,
    minute: Int,
    is24Hour: Boolean = true,
    onTimeSet: (hourOfDay: Int, minute: Int) -> Unit
): Boolean {
    val hostContext = findActivity() ?: return false
    return try {
        TimePickerDialog(
            hostContext,
            { _, selectedHour, selectedMinute ->
                onTimeSet(selectedHour.coerceIn(0, 23), selectedMinute.coerceIn(0, 59))
            },
            hourOfDay.coerceIn(0, 23),
            minute.coerceIn(0, 59),
            is24Hour
        ).show()
        true
    } catch (t: Throwable) {
        Log.e(TAG, "Erro ao abrir seletor de horário", t)
        false
    }
}

fun Context.safeCopyToClipboard(
    label: String,
    text: String,
    successMessage: String = "$label copiado para a área de transferência!",
    tooLargeMessage: String = "O conteúdo é grande demais para copiar na área de transferência. Use a exportação normal sem imagens pesadas.",
    showFeedback: ((String) -> Unit)? = { msg ->
        try {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
        }
    }
): Boolean {
    if (text.length > MAX_SAFE_IPC_TEXT_LENGTH) {
        showFeedback?.invoke(tooLargeMessage)
        return false
    }
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    if (clipboard == null) {
        showFeedback?.invoke("Não foi possível acessar a área de transferência.")
        return false
    }
    return try {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        showFeedback?.invoke(successMessage)
        true
    } catch (t: Throwable) {
        Log.e(TAG, "Erro ao copiar para área de transferência", t)
        showFeedback?.invoke("Não foi possível copiar o conteúdo neste dispositivo.")
        false
    }
}

fun String.parseFiniteDoubleOrDefault(default: Double = 0.0): Double {
    val parsed = replace(",", ".").trim().toDoubleOrNull()
    return if (parsed != null && parsed.isFinite()) parsed else default
}
