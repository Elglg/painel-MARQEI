package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.PixConfig
import com.example.data.model.UserSubscription
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class SubscriptionRepository(private val context: Context) {

    private val TAG = "SubscriptionRepo"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val db: FirebaseFirestore? by lazy {
        val databaseId = try {
            context.getString(R.string.firestore_database_id)
        } catch (_: Throwable) {
            ""
        }
        try {
            if (databaseId.isNotBlank() && databaseId != "default") {
                FirebaseFirestore.getInstance(databaseId)
            } else {
                FirebaseFirestore.getInstance()
            }
        } catch (_: Throwable) {
            try {
                FirebaseFirestore.getInstance()
            } catch (t: Throwable) {
                Log.w(TAG, "FirebaseFirestore indisponível: ${t.message}")
                null
            }
        }
    }

    private val _currentSubscription = MutableStateFlow<UserSubscription?>(null)
    val currentSubscription: StateFlow<UserSubscription?> = _currentSubscription.asStateFlow()

    private val _pixConfig = MutableStateFlow(PixConfig())
    val pixConfig: StateFlow<PixConfig> = _pixConfig.asStateFlow()

    private val _allSubscriptions = MutableStateFlow<List<UserSubscription>>(emptyList())
    val allSubscriptions: StateFlow<List<UserSubscription>> = _allSubscriptions.asStateFlow()

    @Volatile
    private var activeUserId: String? = null
    private var userSubscriptionListener: ListenerRegistration? = null
    private var configListener: ListenerRegistration? = null
    private var allSubscriptionsListener: ListenerRegistration? = null

    private fun startListeningToPixConfig(userId: String) {
        val firestore = db ?: return
        try {
            configListener?.remove()
            configListener = firestore.collection("app_config")
                .document("payment")
                .addSnapshotListener { snapshot, error ->
                    if (activeUserId != userId) return@addSnapshotListener
                    if (error != null) {
                        Log.w(TAG, "Erro ao ouvir config de Pix: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        val key = snapshot.getString("pixKey") ?: "becca2julia@gmail.com"
                        val keyType = snapshot.getString("pixKeyType") ?: "E-mail"
                        val name = snapshot.getString("beneficiaryName") ?: "MARQEI"
                        val city = snapshot.getString("beneficiaryCity") ?: "SAO PAULO"
                        val monthly = snapshot.getDouble("monthlyPrice") ?: 29.90
                        val yearly = snapshot.getDouble("yearlyPrice") ?: 197.00
                        val businessMonthly = snapshot.getDouble("businessMonthlyPrice") ?: 49.90
                        val businessYearly = snapshot.getDouble("businessYearlyPrice") ?: 397.00
                        val whatsapp = snapshot.getString("supportWhatsApp") ?: "5511999999999"
                        val trialDays = (snapshot.getLong("trialDays") ?: 7L).toInt()
                        val instructions = snapshot.getString("instructions")
                            ?: "Após fazer a transferência Pix pelo app do seu banco, envie o comprovante no WhatsApp para ativação rápida do seu acesso."
                        val updated = snapshot.getLong("updatedAt") ?: System.currentTimeMillis()

                        _pixConfig.value = PixConfig(
                            pixKey = key,
                            pixKeyType = keyType,
                            beneficiaryName = name,
                            beneficiaryCity = city,
                            monthlyPrice = monthly,
                            yearlyPrice = yearly,
                            businessMonthlyPrice = businessMonthly,
                            businessYearlyPrice = businessYearly,
                            supportWhatsApp = whatsapp,
                            trialDays = trialDays,
                            instructions = instructions,
                            updatedAt = updated
                        )
                    } else {
                        // Seed default config in background
                        scope.launch {
                            try {
                                val defaults = hashMapOf(
                                    "pixKey" to "becca2julia@gmail.com",
                                    "pixKeyType" to "E-mail",
                                    "beneficiaryName" to "MARQEI",
                                    "beneficiaryCity" to "SAO PAULO",
                                    "monthlyPrice" to 29.90,
                                    "yearlyPrice" to 197.00,
                                    "businessMonthlyPrice" to 49.90,
                                    "businessYearlyPrice" to 397.00,
                                    "supportWhatsApp" to "5511999999999",
                                    "trialDays" to 7,
                                    "instructions" to "Após fazer a transferência Pix pelo app do seu banco, envie o comprovante no WhatsApp para ativação rápida do seu acesso.",
                                    "updatedAt" to System.currentTimeMillis()
                                )
                                firestore.collection("app_config").document("payment").set(defaults, SetOptions.merge())
                            } catch (e: Exception) {
                                Log.w(TAG, "Não foi possível criar config inicial: ${e.message}")
                            }
                        }
                    }
                }
        } catch (e: Throwable) {
            Log.e(TAG, "Falha ao iniciar listener de config: ${e.message}")
        }
    }

    /**
     * Inicia a escuta da assinatura do usuário ativo.
     * Se ainda não tiver documento de assinatura, cria a demonstração de 7 dias automaticamente.
     */
    fun startListeningToUserSubscription(userId: String, email: String?, displayName: String?) {
        activeUserId = userId
        _currentSubscription.value = null
        userSubscriptionListener?.remove()
        startListeningToPixConfig(userId)

        val firestore = db ?: return
        try {
            userSubscriptionListener = firestore.collection("subscriptions")
                .document(userId)
                .addSnapshotListener { snapshot, error ->
                if (activeUserId != userId) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Erro ao ouvir assinatura do usuário: ${error.message}")
                    return@addSnapshotListener
                }

                if (snapshot != null && snapshot.exists()) {
                    val sub = UserSubscription(
                        userId = userId,
                        userEmail = snapshot.getString("userEmail") ?: email.orEmpty(),
                        userName = snapshot.getString("userName") ?: displayName.orEmpty(),
                        status = snapshot.getString("status") ?: "trial",
                        trialStartDate = snapshot.getLong("trialStartDate") ?: System.currentTimeMillis(),
                        trialEndDate = snapshot.getLong("trialEndDate")
                            ?: (System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000),
                        validUntil = snapshot.getLong("validUntil") ?: 0L,
                        planType = snapshot.getString("planType") ?: "trial",
                        paymentReported = snapshot.getBoolean("paymentReported") ?: false,
                        paymentReportedAt = snapshot.getLong("paymentReportedAt") ?: 0L,
                        notes = snapshot.getString("notes") ?: "",
                        updatedAt = snapshot.getLong("updatedAt") ?: System.currentTimeMillis()
                    )
                    _currentSubscription.value = sub
                } else if (snapshot != null && !snapshot.metadata.isFromCache) {
                    // Usuário novo confirmado pelo servidor: criar registro de teste grátis Individual de 7 dias
                    val now = System.currentTimeMillis()
                    val sevenDaysMs = 7L * 24 * 60 * 60 * 1000
                    val initialSub = UserSubscription(
                        userId = userId,
                        userEmail = email.orEmpty(),
                        userName = displayName.orEmpty(),
                        status = "trial",
                        trialStartDate = now,
                        trialEndDate = now + sevenDaysMs,
                        validUntil = 0L,
                        planType = "trial",
                        paymentReported = false,
                        notes = "Período de teste inicial de 7 dias"
                    )
                    _currentSubscription.value = initialSub

                    scope.launch {
                        try {
                            val map = hashMapOf(
                                "userId" to userId,
                                "userEmail" to email.orEmpty(),
                                "userName" to displayName.orEmpty(),
                                "status" to "trial",
                                "trialStartDate" to now,
                                "trialEndDate" to now + sevenDaysMs,
                                "validUntil" to 0L,
                                "planType" to "trial",
                                "paymentReported" to false,
                                "notes" to "Período de teste inicial de 7 dias",
                                "updatedAt" to now
                            )
                            firestore.collection("subscriptions").document(userId).set(map, SetOptions.merge())
                        } catch (e: Exception) {
                            Log.e(TAG, "Erro ao criar documento de teste de 7 dias: ${e.message}")
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Falha ao ouvir assinatura do usuário: ${e.message}")
        }
    }

    fun stopListeningToUserSubscription() {
        activeUserId = null
        userSubscriptionListener?.remove()
        userSubscriptionListener = null
        configListener?.remove()
        configListener = null
        _currentSubscription.value = null
        _pixConfig.value = PixConfig()
    }

    /**
     * O usuário avisa no app que efetuou a transferência Pix.
     */
    suspend fun reportPixPayment(userId: String): Boolean {
        val firestore = db ?: return false
        return try {
            val now = System.currentTimeMillis()
            val updates = mapOf(
                "paymentReported" to true,
                "paymentReportedAt" to now,
                "updatedAt" to now
            )
            firestore.collection("subscriptions").document(userId).update(updates).await()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Erro ao informar pagamento: ${e.message}")
            false
        }
    }

    /**
     * Para o Administrador: Inicia a escuta de todos os usuários cadastrados e seus status de acesso.
     */
    fun startListeningToAllSubscriptions() {
        allSubscriptionsListener?.remove()
        val firestore = db ?: return
        try {
            allSubscriptionsListener = firestore.collection("subscriptions")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Erro ao ouvir todas as assinaturas: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                UserSubscription(
                                    userId = doc.id,
                                    userEmail = doc.getString("userEmail") ?: "",
                                    userName = doc.getString("userName") ?: "",
                                    status = doc.getString("status") ?: "trial",
                                    trialStartDate = doc.getLong("trialStartDate") ?: 0L,
                                    trialEndDate = doc.getLong("trialEndDate") ?: 0L,
                                    validUntil = doc.getLong("validUntil") ?: 0L,
                                    planType = doc.getString("planType") ?: "trial",
                                    paymentReported = doc.getBoolean("paymentReported") ?: false,
                                    paymentReportedAt = doc.getLong("paymentReportedAt") ?: 0L,
                                    notes = doc.getString("notes") ?: "",
                                    updatedAt = doc.getLong("updatedAt") ?: 0L
                                )
                            } catch (e: Exception) {
                                null
                            }
                        }.sortedWith(
                            compareByDescending<UserSubscription> { it.paymentReported }
                                .thenByDescending { it.updatedAt }
                        )
                        _allSubscriptions.value = list
                    }
                }
        } catch (e: Throwable) {
            Log.e(TAG, "Falha ao ouvir assinaturas: ${e.message}")
        }
    }

    fun stopListeningToAllSubscriptions() {
        allSubscriptionsListener?.remove()
        allSubscriptionsListener = null
        _allSubscriptions.value = emptyList()
    }

    /**
     * Modifica o status de acesso do usuário de forma determinística.
     * IMPORTANTE: NENHUM DADO DO USUÁRIO (clientes, agendamentos, etc) É APAGADO!
     */
    suspend fun updateSubscriptionStatus(
        userId: String,
        status: String,
        validUntil: Long,
        planType: String,
        notes: String
    ): Boolean {
        val firestore = db ?: return false
        return try {
            val now = System.currentTimeMillis()
            val updates = buildUpdateSubscriptionMap(
                status = status,
                validUntil = validUntil,
                planType = planType,
                notes = notes,
                now = now
            )
            firestore.collection("subscriptions").document(userId).set(updates, SetOptions.merge()).await()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Erro ao atualizar status do assinante: ${e.message}")
            false
        }
    }

    /**
     * Concede plano Individual ou Business (Ativo ou Teste) com exatos X dias a partir de agora,
     * sem somar prazos residuais anteriores.
     */
    suspend fun grantPlanAccess(
        userId: String,
        tier: String,
        isTrial: Boolean,
        days: Int,
        isLifetime: Boolean,
        notes: String
    ): Boolean {
        val firestore = db ?: return false
        return try {
            val now = System.currentTimeMillis()
            val updates = buildGrantPlanAccessMap(
                tier = tier,
                isTrial = isTrial,
                days = days,
                isLifetime = isLifetime,
                notes = notes,
                now = now
            )
            firestore.collection("subscriptions").document(userId).set(updates, SetOptions.merge()).await()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Erro ao conceder acesso do assinante: ${e.message}")
            false
        }
    }

    /**
     * Suspende o acesso do usuário limpando prazos residuais, sem apagar seus dados.
     */
    suspend fun suspendSubscription(userId: String, notes: String): Boolean {
        val firestore = db ?: return false
        return try {
            val now = System.currentTimeMillis()
            val updates = buildSuspendSubscriptionMap(notes = notes, now = now)
            firestore.collection("subscriptions").document(userId).set(updates, SetOptions.merge()).await()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Erro ao suspender assinante: ${e.message}")
            false
        }
    }

    suspend fun updateSubscriptionNotes(userId: String, notes: String): Boolean {
        val firestore = db ?: return false
        return try {
            val updates = mapOf(
                "notes" to notes.trim().take(240),
                "updatedAt" to System.currentTimeMillis()
            )
            firestore.collection("subscriptions").document(userId).set(updates, SetOptions.merge()).await()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Erro ao salvar observação do assinante: ${e.message}")
            false
        }
    }

    suspend fun deleteSubscriptionRecord(userId: String): Boolean {
        val firestore = db ?: return false
        return try {
            firestore.collection("subscriptions").document(userId).delete().await()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Erro ao remover registro de assinatura: ${e.message}")
            false
        }
    }

    /**
     * Define exatos X dias de teste a partir de hoje (sem acumular prazos antigos).
     */
    suspend fun extendTrial(userId: String, extraDays: Int, isBusiness: Boolean = false): Boolean {
        return grantPlanAccess(
            userId = userId,
            tier = if (isBusiness) "business" else "individual",
            isTrial = true,
            days = extraDays,
            isLifetime = false,
            notes = if (isBusiness) {
                "Teste Business de $extraDays dias liberado pelo Dono"
            } else {
                "Teste Individual de $extraDays dias liberado pelo Dono"
            }
        )
    }

    companion object {
        private const val DAY_MS = 24L * 60L * 60L * 1000L

        fun resolvePlanType(tier: String, isTrial: Boolean, days: Int, isLifetime: Boolean): String {
            val isBusiness = tier.equals("business", ignoreCase = true)
            val safeDays = days.coerceIn(1, 3650)
            return when {
                isBusiness && isTrial -> "business_trial"
                !isBusiness && isTrial -> "trial"
                isBusiness && isLifetime -> "business_vitalicio"
                isBusiness && safeDays >= 360 -> "business_anual"
                isBusiness -> "business_mensal"
                isLifetime -> "vitalicio"
                safeDays >= 360 -> "anual"
                else -> "mensal"
            }
        }

        fun buildGrantPlanAccessMap(
            tier: String,
            isTrial: Boolean,
            days: Int,
            isLifetime: Boolean,
            notes: String,
            now: Long = System.currentTimeMillis()
        ): MutableMap<String, Any> {
            val isBusiness = tier.equals("business", ignoreCase = true)
            val safeDays = days.coerceIn(1, 3650)
            val planType = resolvePlanType(tier, isTrial, safeDays, isLifetime)
            val cleanNotes = notes.trim().take(240).ifBlank {
                when {
                    isTrial && isBusiness -> "Teste Business de $safeDays dias liberado pelo Dono"
                    isTrial -> "Teste Individual de $safeDays dias liberado pelo Dono"
                    isBusiness && isLifetime -> "Plano Business Vitalício concedido pelo Dono"
                    isLifetime -> "Plano Individual Vitalício concedido pelo Dono"
                    isBusiness -> "Plano Business liberado por $safeDays dias"
                    else -> "Plano Individual liberado por $safeDays dias"
                }
            }
            return if (isTrial) {
                val trialEnd = now + (safeDays.toLong() * DAY_MS)
                mutableMapOf(
                    "status" to if (isBusiness) "trial_business" else "trial",
                    "planType" to planType,
                    "trialStartDate" to now,
                    "trialEndDate" to trialEnd,
                    "validUntil" to 0L,
                    "paymentReported" to false,
                    "notes" to cleanNotes,
                    "updatedAt" to now
                )
            } else {
                val validUntil = if (isLifetime) 0L else now + (safeDays.toLong() * DAY_MS)
                mutableMapOf(
                    "status" to "active",
                    "planType" to planType,
                    "validUntil" to validUntil,
                    "trialEndDate" to 0L,
                    "paymentReported" to false,
                    "notes" to cleanNotes,
                    "updatedAt" to now
                )
            }
        }

        fun buildUpdateSubscriptionMap(
            status: String,
            validUntil: Long,
            planType: String,
            notes: String,
            now: Long = System.currentTimeMillis()
        ): MutableMap<String, Any> {
            val normalizedStatus = status.trim().lowercase()
            val map = mutableMapOf<String, Any>(
                "status" to normalizedStatus,
                "validUntil" to if (normalizedStatus == "active") validUntil else 0L,
                "planType" to planType,
                "notes" to notes.trim().take(240),
                "paymentReported" to false,
                "updatedAt" to now
            )
            if (normalizedStatus == "suspended" || normalizedStatus == "blocked" || normalizedStatus == "expired" || normalizedStatus == "active") {
                map["trialEndDate"] = 0L
            }
            return map
        }

        fun buildSuspendSubscriptionMap(
            notes: String,
            now: Long = System.currentTimeMillis()
        ): MutableMap<String, Any> {
            return mutableMapOf(
                "status" to "suspended",
                "validUntil" to 0L,
                "trialEndDate" to 0L,
                "paymentReported" to false,
                "notes" to notes.trim().take(240).ifBlank { "Acesso bloqueado pelo Dono" },
                "updatedAt" to now
            )
        }
    }

    /**
     * Salva as configurações de Pix alteradas pelo administrador.
     */
    suspend fun savePixConfig(config: PixConfig): Boolean {
        val firestore = db ?: return false
        return try {
            val map = hashMapOf(
                "pixKey" to config.pixKey,
                "pixKeyType" to config.pixKeyType,
                "beneficiaryName" to config.beneficiaryName,
                "beneficiaryCity" to config.beneficiaryCity,
                "monthlyPrice" to config.monthlyPrice,
                "yearlyPrice" to config.yearlyPrice,
                "businessMonthlyPrice" to config.businessMonthlyPrice,
                "businessYearlyPrice" to config.businessYearlyPrice,
                "supportWhatsApp" to config.supportWhatsApp,
                "trialDays" to config.trialDays,
                "instructions" to config.instructions,
                "updatedAt" to System.currentTimeMillis()
            )
            firestore.collection("app_config").document("payment").set(map, SetOptions.merge()).await()
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Erro ao salvar configurações do Pix: ${e.message}")
            false
        }
    }
}
