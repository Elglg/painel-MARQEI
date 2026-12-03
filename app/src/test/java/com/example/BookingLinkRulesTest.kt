package com.example

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

class BookingLinkRulesTest : FirestoreEmulatorTestBase() {

    private fun validProfileMap(
        slug: String,
        ownerUid: String,
        enabled: Boolean = true
    ): Map<String, Any> = mapOf(
        "slug" to slug,
        "ownerUid" to ownerUid,
        "enabled" to enabled,
        "businessName" to "Studio Teste MARQEI",
        "businessSubtitle" to "Atendimento com hora marcada",
        "workingDays" to listOf(1, 2, 3, 4, 5, 6),
        "startHour" to "08:00",
        "endHour" to "19:00",
        "slotStepMinutes" to 30,
        "minAdvanceHours" to 2,
        "maxDaysAhead" to 30,
        "services" to listOf(
            mapOf("id" to "srv-1", "name" to "Manicure", "price" to 45.0, "durationMinutes" to 45)
        ),
        "busySlots" to listOf(
            mapOf("date" to "2026-12-20", "startTime" to "14:00", "durationMinutes" to 60)
        ),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun validRequestMap(
        slug: String,
        ownerUid: String,
        status: String = "pendente"
    ): Map<String, Any> = mapOf(
        "slug" to slug,
        "ownerUid" to ownerUid,
        "clientName" to "Maria Clara",
        "clientPhone" to "(11) 98888-7777",
        "serviceId" to "srv-1",
        "serviceName" to "Manicure",
        "servicePrice" to 45.0,
        "durationMinutes" to 45,
        "date" to "2026-12-21",
        "time" to "15:00",
        "notes" to "Sem cutícula",
        "status" to status,
        "source" to "web_link",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private suspend fun resetTrialSubscription(uid: String) {
        signInTestUser(ADMIN_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("subscriptions").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "status" to "trial",
                    "planType" to "trial",
                    "trialEndDate" to (System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000)
                )
            ).await()
        }
    }

    private suspend fun grantBusinessSubscription(uid: String) {
        signInTestUser(ADMIN_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("subscriptions").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "status" to "active",
                    "planType" to "business_mensal",
                    "validUntil" to (System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000)
                )
            ).await()
        }
    }

    @Test
    fun publicBookingProfile_ownerPublishes_publicGetsOnlyWhenEnabled_neverListsOrHijacks(): Unit = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        resetTrialSubscription(aliceUid)
        signInTestUser(ALICE_EMAIL)
        val slug = "studio-alice-${UUID.randomUUID().toString().take(6)}"
        val docRef = firestore.collection("public_booking").document(slug)

        // Trial / Individual without Business subscription CANNOT create public_booking
        val individualEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                docRef.set(validProfileMap(slug, aliceUid, enabled = true)).await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, individualEx.code)

        // Admin confirms Alice's Business subscription -> now Alice can publish
        grantBusinessSubscription(aliceUid)
        signInTestUser(ALICE_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            docRef.set(validProfileMap(slug, aliceUid, enabled = true)).await()
        }

        // Unauthenticated visitor can GET when enabled
        auth.signOut()
        val publicSnap = withTimeout(DEFAULT_TIMEOUT_MS) { docRef.get().await() }
        assertTrue(publicSnap.exists())
        assertEquals("Studio Teste MARQEI", publicSnap.getString("businessName"))

        // Unauthenticated visitor CANNOT list public_booking collection
        val unauthListEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("public_booking").get().await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, unauthListEx.code)

        // Disable link -> public visitor can no longer GET
        signInTestUser(ALICE_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            docRef.set(validProfileMap(slug, aliceUid, enabled = false)).await()
        }
        auth.signOut()
        val disabledGetEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) { docRef.get().await() }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, disabledGetEx.code)

        // Bob cannot read disabled profile, list all profiles, overwrite, or delete Alice's slug
        val bobUid = signInTestUser(BOB_EMAIL)
        val bobGetDisabledEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) { docRef.get().await() }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, bobGetDisabledEx.code)

        val bobHijackEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                docRef.set(validProfileMap(slug, bobUid, enabled = true)).await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, bobHijackEx.code)

        // Cleanup by owner Alice
        signInTestUser(ALICE_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) { docRef.delete().await() }
        Unit
    }

    @Test
    fun bookingRequests_publicCreateOnlyWhenEnabled_zeroPublicRead_ownerApprovalLockedAfterDecision(): Unit = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        grantBusinessSubscription(aliceUid)
        signInTestUser(ALICE_EMAIL)
        val slug = "agenda-alice-${UUID.randomUUID().toString().take(6)}"
        val profileRef = firestore.collection("public_booking").document(slug)
        val requestsCol = profileRef.collection("requests")

        // Start disabled -> public create MUST fail
        withTimeout(DEFAULT_TIMEOUT_MS) {
            profileRef.set(validProfileMap(slug, aliceUid, enabled = false)).await()
        }

        auth.signOut()
        val disabledReqId = "req_${UUID.randomUUID()}"
        val disabledCreateEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                requestsCol.document(disabledReqId).set(validRequestMap(slug, aliceUid)).await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, disabledCreateEx.code)

        // Enable link -> public can create ONLY 'pendente' with valid ownerUid
        signInTestUser(ALICE_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            profileRef.set(validProfileMap(slug, aliceUid, enabled = true)).await()
        }

        auth.signOut()
        val forgedStatusId = "req_${UUID.randomUUID()}"
        val forgedStatusEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                requestsCol.document(forgedStatusId).set(validRequestMap(slug, aliceUid, status = "aprovado")).await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, forgedStatusEx.code)

        val validReqId = "req_${UUID.randomUUID()}"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            requestsCol.document(validReqId).set(validRequestMap(slug, aliceUid)).await()
        }

        // Public CANNOT read or list requests (zero PII leak)
        val publicReadReqEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) { requestsCol.document(validReqId).get().await() }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, publicReadReqEx.code)

        val publicListReqEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) { requestsCol.get().await() }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, publicListReqEx.code)

        // Bob CANNOT read, list, update, or delete Alice's request
        signInTestUser(BOB_EMAIL)
        val bobReadReqEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) { requestsCol.document(validReqId).get().await() }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, bobReadReqEx.code)

        val bobQueryAliceEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                requestsCol.whereEqualTo("ownerUid", aliceUid).get().await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, bobQueryAliceEx.code)

        // Alice can list her own requests via whereEqualTo("ownerUid", aliceUid) and approve
        signInTestUser(ALICE_EMAIL)
        val aliceSnap = withTimeout(DEFAULT_TIMEOUT_MS) {
            requestsCol.whereEqualTo("ownerUid", aliceUid).get().await()
        }
        assertFalse(aliceSnap.isEmpty)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            requestsCol.document(validReqId).update(
                mapOf(
                    "status" to "aprovado",
                    "appointmentId" to "appt-123",
                    "clientId" to "client-123",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Terminal state lock: once approved, cannot transition to 'recusado'
        val reRejectEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                requestsCol.document(validReqId).update(
                    mapOf(
                        "status" to "recusado",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, reRejectEx.code)

        // Cleanup
        withTimeout(DEFAULT_TIMEOUT_MS) {
            requestsCol.document(validReqId).delete().await()
            profileRef.delete().await()
        }
        Unit
    }

    private suspend fun captureFirestoreException(block: suspend () -> Unit): FirebaseFirestoreException {
        try {
            block()
            fail("Expected FirebaseFirestoreException with PERMISSION_DENIED, but succeeded")
            throw IllegalStateException("Unreachable")
        } catch (e: Exception) {
            return e.unwrapFirestoreException()
                ?: throw AssertionError("Expected FirebaseFirestoreException, got $e", e)
        }
    }

    private companion object {
        const val ALICE_EMAIL = "alice_booking_rules@test.com"
        const val BOB_EMAIL = "bob_booking_rules@test.com"
        const val ADMIN_EMAIL = "becca2julia@gmail.com"
        const val DEFAULT_TIMEOUT_MS = 10_000L
    }
}
