package com.example.util

import android.net.Uri
import com.example.data.model.AppSettings
import com.example.data.model.Appointment
import com.example.data.model.BlockedTime
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Product
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class PublicBusySlot(
    val date: String,
    val startTime: String,
    val durationMinutes: Int,
    val professionalId: String = ""
)

data class DayScheduleWindow(
    val startHour: String,
    val endHour: String
)

enum class PublicBookingPublishLayer(val labelPt: String) {
    FULL("Completo"),
    WITHOUT_DAY_HOURS("Sem horários por dia"),
    COMPACT_STOREFRONT("Vitrine compacta"),
    NO_IMAGES("Vitrine sem imagens"),
    MINIMAL_LEGACY("Mínimo básico")
}

data class PublicBookingLayerCandidate(
    val layer: PublicBookingPublishLayer,
    val payload: MutableMap<String, Any>
)

data class PublicBookingSyncOutcome(
    val layer: PublicBookingPublishLayer = PublicBookingPublishLayer.FULL,
    val warningMessage: String? = null
)

object BookingLinkUtils {

    const val DEFAULT_HOSTING_BASE_URL = "https://marqeiagendamento.vercel.app"

    private val SLUG_REGEX = Regex("^[a-z0-9][a-z0-9\\-]{2,38}[a-z0-9]$")
    private val HOUR_MINUTE_REGEX = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
    private val DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE
    private val BR_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun sanitizeSlug(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val ascii = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val replaced = ascii
            .replace(Regex("[^a-z0-9]+"), "-")
            .replace(Regex("-{2,}"), "-")
            .trim('-')
        return replaced.take(40).trimEnd('-')
    }

    fun isValidSlug(slug: String): Boolean {
        val trimmed = slug.trim()
        return trimmed.length in 4..40 && SLUG_REGEX.matches(trimmed)
    }

    fun generateDefaultSlug(businessName: String, ownerUid: String): String {
        val base = sanitizeSlug(businessName)
            .ifBlank { "agenda" }
            .take(28)
            .trimEnd('-')
            .ifBlank { "agenda" }
        val uidSuffix = ownerUid
            .filter { it.isLetterOrDigit() }
            .lowercase(Locale.ROOT)
            .takeLast(6)
            .ifBlank {
                UUID.randomUUID().toString().replace("-", "").lowercase(Locale.ROOT).take(6)
            }
        val combined = sanitizeSlug("$base-$uidSuffix")
        return if (isValidSlug(combined)) combined else "agenda-$uidSuffix".take(40).trimEnd('-')
    }

    fun generateRandomSlug(businessName: String): String {
        val base = sanitizeSlug(businessName)
            .ifBlank { "agenda" }
            .take(28)
            .trimEnd('-')
            .ifBlank { "agenda" }
        val suffix = UUID.randomUUID().toString().replace("-", "").lowercase(Locale.ROOT).take(6)
        val combined = sanitizeSlug("$base-$suffix")
        return if (isValidSlug(combined)) combined else "agenda-$suffix"
    }

    fun parseWorkingDays(
        raw: String,
        fallback: List<Int> = listOf(1, 2, 3, 4, 5, 6)
    ): List<Int> {
        if (raw.isBlank()) return fallback
        val parsed = raw.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .distinct()
            .sorted()
        return parsed.ifEmpty { fallback }
    }

    fun formatWorkingDays(days: Collection<Int>): String {
        return days.filter { it in 1..7 }
            .distinct()
            .sorted()
            .joinToString(",")
    }

    fun isValidHourMinute(value: String): Boolean {
        return HOUR_MINUTE_REGEX.matches(value.trim())
    }

    fun weekdayNamePt(day: Int): String = when (day) {
        1 -> "Segunda"
        2 -> "Terça"
        3 -> "Quarta"
        4 -> "Quinta"
        5 -> "Sexta"
        6 -> "Sábado"
        7 -> "Domingo"
        else -> ""
    }

    fun weekdayShortPt(day: Int): String = when (day) {
        1 -> "Seg"
        2 -> "Ter"
        3 -> "Qua"
        4 -> "Qui"
        5 -> "Sex"
        6 -> "Sáb"
        7 -> "Dom"
        else -> ""
    }

    fun parseDayHoursJson(rawJson: String): Map<Int, DayScheduleWindow> {
        if (rawJson.isBlank()) return emptyMap()
        return try {
            val obj = org.json.JSONObject(rawJson)
            buildMap {
                for (day in 1..7) {
                    val dayObj = obj.optJSONObject(day.toString()) ?: continue
                    val rawStart = dayObj.optString("startHour", "").ifBlank { dayObj.optString("start", "") }.trim()
                    val rawEnd = dayObj.optString("endHour", "").ifBlank { dayObj.optString("end", "") }.trim()
                    if (isValidHourMinute(rawStart) && isValidHourMinute(rawEnd) &&
                        timeToMinutes(rawEnd) > timeToMinutes(rawStart)
                    ) {
                        put(day, DayScheduleWindow(rawStart, rawEnd))
                    }
                }
            }
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun encodeDayHoursJson(dayHours: Map<Int, DayScheduleWindow>): String {
        val validEntries = dayHours.entries
            .filter { (day, win) ->
                day in 1..7 &&
                    isValidHourMinute(win.startHour) &&
                    isValidHourMinute(win.endHour) &&
                    timeToMinutes(win.endHour) > timeToMinutes(win.startHour)
            }
            .sortedBy { it.key }
        if (validEntries.isEmpty()) return ""
        val root = org.json.JSONObject()
        validEntries.forEach { (day, win) ->
            val child = org.json.JSONObject().apply {
                put("startHour", win.startHour.trim())
                put("endHour", win.endHour.trim())
            }
            root.put(day.toString(), child)
        }
        return root.toString()
    }

    fun resolveWeeklySchedule(
        workingDays: List<Int>,
        defaultStartHour: String,
        defaultEndHour: String,
        rawDayHoursJson: String
    ): Map<Int, DayScheduleWindow> {
        val safeStart = defaultStartHour.trim().takeIf { isValidHourMinute(it) } ?: "08:00"
        val safeEnd = defaultEndHour.trim().takeIf {
            isValidHourMinute(it) && timeToMinutes(it) > timeToMinutes(safeStart)
        } ?: "19:00"
        val custom = parseDayHoursJson(rawDayHoursJson)
        return workingDays
            .filter { it in 1..7 }
            .distinct()
            .sorted()
            .associateWith { day ->
                custom[day] ?: DayScheduleWindow(safeStart, safeEnd)
            }
    }

    fun buildPublicDayHoursPayload(
        workingDays: List<Int>,
        defaultStartHour: String,
        defaultEndHour: String,
        rawDayHoursJson: String
    ): Map<String, Map<String, String>> {
        val resolved = resolveWeeklySchedule(workingDays, defaultStartHour, defaultEndHour, rawDayHoursJson)
        return resolved.entries
            .sortedBy { it.key }
            .associate { (day, win) ->
                day.toString() to mapOf(
                    "startHour" to win.startHour,
                    "endHour" to win.endHour
                )
            }
    }

    fun formatWeeklyScheduleSummary(
        workingDays: List<Int>,
        defaultStartHour: String,
        defaultEndHour: String,
        rawDayHoursJson: String
    ): String {
        val resolved = resolveWeeklySchedule(workingDays, defaultStartHour, defaultEndHour, rawDayHoursJson)
        if (resolved.isEmpty()) return "Consulte os horários"
        val orderedDays = listOf(1, 2, 3, 4, 5, 6, 7).filter { it in resolved }
        val uniqueWindows = orderedDays.mapNotNull { resolved[it] }.distinct()
        if (uniqueWindows.size == 1) {
            val w = uniqueWindows.first()
            val daysText = if (orderedDays.size == 7) {
                "Todos os dias"
            } else {
                orderedDays.joinToString(", ") { weekdayShortPt(it) }
            }
            return "$daysText · ${w.startHour} às ${w.endHour}"
        }
        val segments = mutableListOf<String>()
        var idx = 0
        while (idx < orderedDays.size) {
            val startDay = orderedDays[idx]
            val win = resolved.getValue(startDay)
            var endIdx = idx
            while (endIdx + 1 < orderedDays.size &&
                orderedDays[endIdx + 1] == orderedDays[endIdx] + 1 &&
                resolved[orderedDays[endIdx + 1]] == win
            ) {
                endIdx++
            }
            val endDay = orderedDays[endIdx]
            val daySpan = when {
                startDay == endDay -> weekdayShortPt(startDay)
                endDay == startDay + 1 -> "${weekdayShortPt(startDay)}, ${weekdayShortPt(endDay)}"
                else -> "${weekdayShortPt(startDay)}–${weekdayShortPt(endDay)}"
            }
            segments.add("$daySpan ${win.startHour}–${win.endHour}")
            idx = endIdx + 1
        }
        return segments.joinToString(" · ")
    }

    fun timeToMinutes(value: String): Int {
        val parts = value.trim().split(":")
        val h = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: 0
        val m = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        return h * 60 + m
    }

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.trimEnd('/')
    }

    fun buildBookingUrl(slug: String, customBaseUrl: String = ""): String {
        val cleanSlug = sanitizeSlug(slug)
        if (!isValidSlug(cleanSlug)) return ""
        val base = normalizeBaseUrl(customBaseUrl).ifBlank { DEFAULT_HOSTING_BASE_URL }
        return if (base.contains("?")) {
            "$base&p=$cleanSlug"
        } else {
            "$base/?p=$cleanSlug"
        }
    }

    /**
     * Generates sanitized future busy intervals (date, startTime, durationMinutes) without any client PII,
     * appointment notes, phone numbers, or IDs.
     */
    fun computeFutureBusySlots(
        appointments: List<Appointment>,
        blockedTimes: List<BlockedTime>,
        startDate: LocalDate = LocalDate.now(),
        maxDaysAhead: Int = 30,
        pendingRequests: List<OnlineBookingRequest> = emptyList(),
        activeProfessionals: List<Professional> = emptyList()
    ): List<PublicBusySlot> {
        val clampedMaxDays = maxDaysAhead.coerceIn(1, 90)
        val endDate = startDate.plusDays(clampedMaxDays.toLong())
        val uniqueAppointments = appointments.distinctBy { it.id }
        val knownAppointmentIds = uniqueAppointments.map { it.id }.toSet()
        val hasKnownActiveProfs = activeProfessionals.isNotEmpty()
        val activeProfIds = activeProfessionals
            .filter { it.active }
            .map { it.id.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        fun resolvePublicProfId(rawProfId: String?): String {
            val clean = rawProfId?.trim().orEmpty()
            if (clean.isEmpty()) return ""
            if (hasKnownActiveProfs && clean !in activeProfIds) {
                // Orphaned or deactivated professional must still block studio availability instead of leaking as free
                return ""
            }
            return clean
        }

        val slots = mutableListOf<PublicBusySlot>()

        uniqueAppointments
            .forEach { appt ->
                if (appt.status.trim().equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) return@forEach
                val parsedDate = parseDateOrNull(appt.date) ?: return@forEach
                if (parsedDate.isBefore(startDate) || parsedDate.isAfter(endDate)) return@forEach
                val startTime = normalizeHourMinute(appt.time) ?: return@forEach
                val duration = appt.duration.coerceIn(5, 720)
                slots.add(
                    PublicBusySlot(
                        date = parsedDate.format(DATE_FORMATTER),
                        startTime = startTime,
                        durationMinutes = duration,
                        professionalId = resolvePublicProfId(appt.professionalId)
                    )
                )
            }

        blockedTimes
            .distinctBy { it.id }
            .forEach { block ->
                val parsedDate = parseDateOrNull(block.date) ?: return@forEach
                if (parsedDate.isBefore(startDate) || parsedDate.isAfter(endDate)) return@forEach
                val startTime = normalizeHourMinute(block.startTime) ?: return@forEach
                val endTime = normalizeHourMinute(block.endTime) ?: return@forEach
                val startMins = timeToMinutes(startTime)
                val endMins = timeToMinutes(endTime)
                if (endMins <= startMins) return@forEach
                slots.add(
                    PublicBusySlot(
                        date = parsedDate.format(DATE_FORMATTER),
                        startTime = startTime,
                        durationMinutes = (endMins - startMins).coerceIn(5, 1440),
                        professionalId = ""
                    )
                )
            }

        pendingRequests
            .distinctBy { it.id }
            .forEach { req ->
                if (!req.isPending || req.isProductOrder) return@forEach
                val linkedApptId = req.appointmentId?.trim().orEmpty()
                if (linkedApptId.isNotEmpty() && linkedApptId in knownAppointmentIds) {
                    // Request already produced a tracked appointment (including later-cancelled ones)
                    return@forEach
                }
                val parsedDate = parseDateOrNull(req.date) ?: return@forEach
                if (parsedDate.isBefore(startDate) || parsedDate.isAfter(endDate)) return@forEach
                val startTime = normalizeHourMinute(req.time) ?: return@forEach
                val duration = req.durationMinutes.coerceIn(5, 720)
                slots.add(
                    PublicBusySlot(
                        date = parsedDate.format(DATE_FORMATTER),
                        startTime = startTime,
                        durationMinutes = duration,
                        professionalId = resolvePublicProfId(req.professionalId)
                    )
                )
            }

        return slots
            .sortedWith(compareBy<PublicBusySlot> { it.date }.thenBy { it.startTime })
            .take(400)
    }

    fun normalizeBrazilPhoneForWhatsApp(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (digits.startsWith("55") && digits.length >= 12) {
            digits
        } else {
            "55$digits"
        }
    }

    fun buildApprovalWhatsAppUrl(
        request: OnlineBookingRequest,
        businessName: String
    ): String? {
        val waDigits = normalizeBrazilPhoneForWhatsApp(request.clientPhone)
        if (waDigits.length < 10) return null
        val products = request.resolvedProducts()
        val productsSummary = Appointment.joinProductLabels(products)
        val totalFormatted = String.format(Locale("pt", "BR"), "R$ %.2f", request.totalAmount())
        val msg = if (request.isProductOrder) {
            val itemsPart = if (productsSummary.isNotBlank()) productsSummary else request.serviceName.ifBlank { "Produtos selecionados" }
            "Olá, ${request.clientName}! 😊 Seu pedido em $businessName foi *confirmado*!\n\n" +
                "• Produtos: $itemsPart\n" +
                "• Total: $totalFormatted\n\n" +
                "Já estamos separando para você!"
        } else {
            val displayDate = formatIsoDateShort(request.date)
            val profLine = request.professionalName.trim()
                .takeIf { it.isNotEmpty() }
                ?.let { "\n• Profissional: $it" }
                .orEmpty()
            val prodLine = productsSummary
                .takeIf { it.isNotEmpty() }
                ?.let { "\n• Produtos: $it" }
                .orEmpty()
            "Olá, ${request.clientName}! 😊 Seu agendamento em $businessName foi *confirmado*!\n\n" +
                "• Serviço: ${request.serviceName}$profLine$prodLine\n" +
                "• Data: $displayDate às ${request.time}\n\n" +
                "Te esperamos!"
        }
        return "https://wa.me/$waDigits?text=${Uri.encode(msg)}"
    }

    fun buildRejectionWhatsAppUrl(
        request: OnlineBookingRequest,
        businessName: String,
        reason: String?
    ): String? {
        val waDigits = normalizeBrazilPhoneForWhatsApp(request.clientPhone)
        if (waDigits.length < 10) return null
        val reasonPart = reason?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "\nMotivo: $it" }
            .orEmpty()
        val msg = if (request.isProductOrder) {
            val productsSummary = Appointment.joinProductLabels(request.resolvedProducts())
                .ifBlank { request.serviceName.ifBlank { "produtos selecionados" } }
            "Olá, ${request.clientName}! Sobre seu pedido em $businessName ($productsSummary), infelizmente não foi possível confirmar no momento.$reasonPart"
        } else {
            val displayDate = formatIsoDateShort(request.date)
            "Olá, ${request.clientName}! Sobre sua solicitação em $businessName para ${request.serviceName} ($displayDate às ${request.time}), infelizmente esse horário não está disponível.$reasonPart\n\nPodemos escolher outro horário?"
        }
        return "https://wa.me/$waDigits?text=${Uri.encode(msg)}"
    }

    fun formatIsoDateShort(isoDate: String): String {
        return try {
            val date = LocalDate.parse(isoDate.trim(), DATE_FORMATTER)
            date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        } catch (_: Throwable) {
            isoDate
        }
    }

    fun normalizeOptionalHexColor(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withHash = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
        return if (Regex("^#[0-9a-fA-F]{6}$").matches(withHash)) {
            withHash.uppercase(Locale.ROOT)
        } else {
            ""
        }
    }

    fun normalizeInstagramHandleOrUrl(raw: String): String {
        val trimmed = raw.trim().take(80)
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            trimmed.take(80)
        } else {
            val handle = trimmed.removePrefix("@").replace(Regex("\\s+"), "")
            if (handle.isEmpty()) "" else "@$handle".take(80)
        }
    }

    fun calculateTotalAdvanceDeposit(
        services: List<ServiceItem> = emptyList(),
        products: List<Pair<Product, Int>> = emptyList()
    ): Double {
        val serviceDeposits = services.sumOf { it.computeAdvanceDeposit() }
        val productDeposits = products.sumOf { (prod, qty) ->
            val safeQty = qty.coerceAtLeast(0)
            if (safeQty <= 0) 0.0 else prod.computeAdvanceDeposit() * safeQty
        }
        val grandTotal = services.sumOf { it.effectivePrice() } +
            products.sumOf { (prod, qty) -> prod.effectivePrice() * qty.coerceAtLeast(0) }
        val clamped = (serviceDeposits + productDeposits).coerceIn(0.0, grandTotal.coerceAtLeast(0.0))
        return kotlin.math.round(clamped * 100.0) / 100.0
    }

    fun generateAdvancePixBrCode(
        pixKey: String,
        recipientName: String,
        city: String,
        amount: Double,
        txId: String = "MARQEI"
    ): String {
        if (pixKey.isBlank() || !amount.isFinite() || amount <= 0.0) return ""
        return PixPayloadGenerator.generatePixPayload(
            key = pixKey,
            name = recipientName,
            city = city,
            amount = amount,
            txId = txId
        )
    }

    /**
     * Ensures the public_booking/{slug} payload safely stays below Firestore's 1 MiB (1,048,576 B) limit
     * by progressively trimming optional heavy media fields while always preserving core schedule,
     * busySlots, services, and professionals metadata.
     */
    fun fitPublicBookingPayloadToBudget(
        payload: MutableMap<String, Any>,
        maxBytes: Int = 820_000
    ): MutableMap<String, Any> {
        fun estimateSize(): Int = estimateAnyUtf8Size(payload)
        if (estimateSize() <= maxBytes) return payload

        // Step 1: drop optional service thumbnails if needed
        @Suppress("UNCHECKED_CAST")
        val services = (payload["services"] as? List<Map<String, Any>>)?.map { it.toMutableMap() }
        if (services != null) {
            services.forEach { it.remove("photoDataUrl") }
            payload["services"] = services
            if (estimateSize() <= maxBytes) return payload
        }

        // Step 1b: drop optional product thumbnails if needed
        @Suppress("UNCHECKED_CAST")
        val products = (payload["products"] as? List<Map<String, Any>>)?.map { it.toMutableMap() }
        if (products != null) {
            products.forEach { it.remove("photoDataUrl") }
            payload["products"] = products
            if (estimateSize() <= maxBytes) return payload
        }

        // Step 2: drop optional professional thumbnails if still large
        @Suppress("UNCHECKED_CAST")
        val profs = (payload["professionals"] as? List<Map<String, Any>>)?.map { it.toMutableMap() }
        if (profs != null) {
            profs.forEach { it.remove("photoDataUrl") }
            payload["professionals"] = profs
            if (estimateSize() <= maxBytes) return payload
        }

        // Step 3: shrink gallery photos one by one, removing key if empty
        @Suppress("UNCHECKED_CAST")
        val gallery = (payload["galleryPhotos"] as? List<String>)?.toMutableList()
        if (gallery != null) {
            while (gallery.isNotEmpty() && estimateSize() > maxBytes) {
                gallery.removeAt(gallery.lastIndex)
            }
            if (gallery.isEmpty()) {
                payload.remove("galleryPhotos")
            } else {
                payload["galleryPhotos"] = gallery.toList()
            }
            if (estimateSize() <= maxBytes) return payload
        }

        // Step 4: drop cover photo and logo keys as last resort
        if (estimateSize() > maxBytes) {
            payload.remove("coverPhotoDataUrl")
        }
        if (estimateSize() > maxBytes) {
            payload.remove("logoDataUrl")
        }
        return payload
    }

    fun buildPublicBookingLayerCandidates(
        slug: String,
        ownerUid: String,
        enabled: Boolean,
        businessName: String,
        businessSubtitle: String,
        workingDays: List<Int>,
        startHour: String,
        endHour: String,
        dayHours: Map<String, Map<String, String>>,
        slotStepMinutes: Int,
        minAdvanceHours: Int,
        maxDaysAhead: Int,
        services: List<Map<String, Any>>,
        busySlots: List<Map<String, Any>>,
        professionals: List<Map<String, Any>>,
        primaryColorHex: String,
        secondaryColorHex: String,
        backgroundColorHex: String,
        logoDataUrl: String,
        compactLogoDataUrl: String,
        coverPhotoDataUrl: String,
        address: String,
        whatsapp: String,
        instagram: String,
        galleryPhotos: List<String>,
        updatedAtValue: Any,
        autoConfirmOnlineBooking: Boolean = false,
        products: List<Map<String, Any>> = emptyList(),
        pixEnabled: Boolean = false,
        pixMode: String = AppSettings.PIX_MODE_MANUAL,
        pixAutoEnabled: Boolean = false,
        pixKeyType: String = "cpf",
        pixKey: String = "",
        pixRecipientName: String = "",
        pixCity: String = ""
    ): List<PublicBookingLayerCandidate> {
        val cleanLogo = if (enabled) logoDataUrl.trim() else ""
        val cleanCompactLogo = if (enabled) compactLogoDataUrl.trim() else ""
        val cleanCover = if (enabled) coverPhotoDataUrl.trim() else ""
        val cleanGallery = if (enabled) galleryPhotos.map { it.trim() }.filter { it.isNotEmpty() }.take(4) else emptyList()

        val servicesWithoutImages = services.map { svc ->
            svc.filterKeys { it != "photoDataUrl" }
        }
        val productsWithoutImages = products.map { prod ->
            prod.filterKeys { it != "photoDataUrl" }
        }
        val professionalsWithoutImages = professionals.map { prof ->
            prof.filterKeys { it != "photoDataUrl" }
        }
        val minimalServices = services.map { svc ->
            buildMap<String, Any> {
                svc["id"]?.let { put("id", it) }
                svc["name"]?.let { put("name", it) }
                svc["price"]?.let { put("price", it) }
                svc["durationMinutes"]?.let { put("durationMinutes", it) }
            }
        }
        val minimalProfessionals = professionals.map { prof ->
            buildMap<String, Any> {
                prof["id"]?.let { put("id", it) }
                prof["name"]?.let { put("name", it) }
                prof["specialty"]?.let { put("specialty", it) }
                prof["colorHex"]?.let { put("colorHex", it) }
            }
        }

        fun baseMap(
            svcList: List<Map<String, Any>>,
            profList: List<Map<String, Any>>
        ): MutableMap<String, Any> = hashMapOf(
            "slug" to slug,
            "ownerUid" to ownerUid,
            "enabled" to enabled,
            "businessName" to businessName,
            "businessSubtitle" to businessSubtitle,
            "workingDays" to workingDays,
            "startHour" to startHour,
            "endHour" to endHour,
            "slotStepMinutes" to slotStepMinutes,
            "minAdvanceHours" to minAdvanceHours,
            "maxDaysAhead" to maxDaysAhead,
            "services" to svcList,
            "busySlots" to busySlots,
            "professionals" to profList,
            "updatedAt" to updatedAtValue
        )

        val safePixMode = if (pixMode.equals(AppSettings.PIX_MODE_MERCADOPAGO, ignoreCase = true)) {
            AppSettings.PIX_MODE_MERCADOPAGO
        } else {
            AppSettings.PIX_MODE_MANUAL
        }

        fun applyStorefrontThemeAndContacts(target: MutableMap<String, Any>) {
            target["primaryColorHex"] = primaryColorHex
            target["secondaryColorHex"] = secondaryColorHex
            target["backgroundColorHex"] = backgroundColorHex
            target["address"] = address
            target["whatsapp"] = whatsapp
            target["instagram"] = instagram
            target["autoConfirmOnlineBooking"] = (enabled && autoConfirmOnlineBooking)
            target["pixEnabled"] = (enabled && pixEnabled)
            target["pixMode"] = safePixMode
            target["pixAutoEnabled"] = (enabled && pixEnabled && safePixMode == AppSettings.PIX_MODE_MERCADOPAGO && pixAutoEnabled)
            target["pixKeyType"] = pixKeyType.trim().ifBlank { "cpf" }.take(20)
            target["pixKey"] = if (enabled) pixKey.trim().take(120) else ""
            target["pixRecipientName"] = if (enabled) pixRecipientName.trim().take(60) else ""
            target["pixCity"] = if (enabled) pixCity.trim().take(40) else ""
        }

        fun applyOptionalMedia(
            target: MutableMap<String, Any>,
            logo: String,
            cover: String,
            gallery: List<String>
        ) {
            if (logo.isNotEmpty()) target["logoDataUrl"] = logo
            if (cover.isNotEmpty()) target["coverPhotoDataUrl"] = cover
            if (gallery.isNotEmpty()) target["galleryPhotos"] = gallery
        }

        // Layer 1: Full (everything included)
        val fullPayload = baseMap(services, professionals).apply {
            if (dayHours.isNotEmpty()) put("dayHours", dayHours)
            if (products.isNotEmpty()) put("products", products)
            applyStorefrontThemeAndContacts(this)
            applyOptionalMedia(this, cleanLogo, cleanCover, cleanGallery)
        }
        fitPublicBookingPayloadToBudget(fullPayload)

        // Layer 2: Without dayHours (keeps colors, logo, cover, gallery and contacts)
        val withoutDayHoursPayload = baseMap(services, professionals).apply {
            if (products.isNotEmpty()) put("products", products)
            applyStorefrontThemeAndContacts(this)
            applyOptionalMedia(this, cleanLogo, cleanCover, cleanGallery)
        }
        fitPublicBookingPayloadToBudget(withoutDayHoursPayload)

        // Layer 3: Compact storefront (no dayHours, cover or gallery; keeps colors, contacts and <=12KB/150px logo)
        val compactPayload = baseMap(services, professionals).apply {
            if (products.isNotEmpty()) put("products", products)
            applyStorefrontThemeAndContacts(this)
            applyOptionalMedia(this, cleanCompactLogo, "", emptyList())
        }
        fitPublicBookingPayloadToBudget(compactPayload)

        // Layer 4: No images (keeps colors and contacts, strips all storefront & item images)
        val noImagesPayload = baseMap(servicesWithoutImages, professionalsWithoutImages).apply {
            if (productsWithoutImages.isNotEmpty()) put("products", productsWithoutImages)
            applyStorefrontThemeAndContacts(this)
        }
        fitPublicBookingPayloadToBudget(noImagesPayload)

        // Layer 5: Minimal legacy (only the 15 base fields so the booking link never stays offline)
        val minimalLegacyPayload = baseMap(minimalServices, minimalProfessionals)
        fitPublicBookingPayloadToBudget(minimalLegacyPayload)

        val ordered = listOf(
            PublicBookingLayerCandidate(PublicBookingPublishLayer.FULL, fullPayload),
            PublicBookingLayerCandidate(PublicBookingPublishLayer.WITHOUT_DAY_HOURS, withoutDayHoursPayload),
            PublicBookingLayerCandidate(PublicBookingPublishLayer.COMPACT_STOREFRONT, compactPayload),
            PublicBookingLayerCandidate(PublicBookingPublishLayer.NO_IMAGES, noImagesPayload),
            PublicBookingLayerCandidate(PublicBookingPublishLayer.MINIMAL_LEGACY, minimalLegacyPayload)
        )

        val seenSignatures = HashSet<Map<String, Any>>()
        return ordered.filter { candidate ->
            val signature = candidate.payload.filterKeys { it != "updatedAt" }
            seenSignatures.add(signature)
        }
    }

    fun buildFallbackWarningMessage(layer: PublicBookingPublishLayer): String? = when (layer) {
        PublicBookingPublishLayer.FULL -> null
        PublicBookingPublishLayer.WITHOUT_DAY_HOURS ->
            "Link publicado! Porém o servidor recusou os horários específicos por dia; os horários padrão, vitrine, logo e fotos foram publicados."
        PublicBookingPublishLayer.COMPACT_STOREFRONT ->
            "Link publicado em modo compacto! Capa, galeria e horários por dia foram recusados pelo servidor, mas logo reduzida, cores e contatos foram mantidos."
        PublicBookingPublishLayer.NO_IMAGES ->
            "Link publicado sem imagens! O servidor recusou as fotos e a logo da vitrine, mas sua agenda, cores e contatos estão no ar."
        PublicBookingPublishLayer.MINIMAL_LEGACY ->
            "Link publicado no modo básico! Personalizações visuais, contatos e imagens da vitrine foram recusados pelo servidor, mantendo sua agenda ativa."
    }

    internal fun estimateAnyUtf8Size(value: Any?): Int {
        return when (value) {
            null -> 4
            is String -> value.toByteArray(Charsets.UTF_8).size + 2
            is Number, is Boolean -> 8
            is Map<*, *> -> value.entries.sumOf { (k, v) ->
                (k?.toString()?.toByteArray(Charsets.UTF_8)?.size ?: 0) + estimateAnyUtf8Size(v) + 16
            }
            is Collection<*> -> value.sumOf { estimateAnyUtf8Size(it) + 8 }
            else -> 32
        }
    }

    private fun parseDateOrNull(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDate.parse(trimmed, DATE_FORMATTER)
        } catch (_: Throwable) {
            try {
                LocalDate.parse(trimmed, BR_DATE_FORMATTER)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun normalizeHourMinute(raw: String): String? {
        val parts = raw.trim().split(":")
        val h = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", h, m)
    }
}
