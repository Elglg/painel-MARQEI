package com.example

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

class FirestoreRulesTest : FirestoreEmulatorTestBase() {

    @Test
    fun unauthenticatedUser_cannotReadOrWriteProtectedCollections() = runBlocking {
        auth.signOut()

        val clientReadEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document("some_uid").collection("clients").get().await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, clientReadEx.code)

        val subReadEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("subscriptions").document("some_uid").get().await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, subReadEx.code)
    }

    @Test
    fun authenticatedUsers_areStrictlyIsolatedInUserSubcollections() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val docId = "client_${UUID.randomUUID()}"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("users").document(aliceUid)
                .collection("clients").document(docId)
                .set(mapOf("id" to docId, "name" to "Cliente da Conta A", "ownerUid" to aliceUid))
                .await()
        }

        val aliceRead = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("users").document(aliceUid)
                .collection("clients").document(docId)
                .get().await()
        }
        assertTrue(aliceRead.exists())
        assertEquals("Cliente da Conta A", aliceRead.getString("name"))

        // Account B signs in -> CANNOT read or write Account A's subcollections
        val bobUid = signInTestUser(BOB_EMAIL)

        val bobReadAliceEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document(aliceUid)
                    .collection("clients").get().await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, bobReadAliceEx.code)

        val bobWriteAliceEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document(aliceUid)
                    .collection("clients").document(docId)
                    .set(mapOf("name" to "Contaminado por B"))
                    .await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, bobWriteAliceEx.code)

        // Account B can write to its own isolated path
        val bobDocId = "client_${UUID.randomUUID()}"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("users").document(bobUid)
                .collection("clients").document(bobDocId)
                .set(mapOf("id" to bobDocId, "name" to "Cliente da Conta B", "ownerUid" to bobUid))
                .await()
        }
        val bobOwn = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("users").document(bobUid)
                .collection("clients").document(bobDocId)
                .get().await()
        }
        assertEquals("Cliente da Conta B", bobOwn.getString("name"))
    }

    @Test
    fun subscriptions_ownerCanCreateTrialAndReportPix_cannotSelfActivateOrAccessOthers(): Unit = runBlocking {
        val uniqueAliceEmail = "alice_sub_${UUID.randomUUID().toString().take(8)}@test.com"
        val aliceUid = signInTestUser(uniqueAliceEmail)
        val subRef = firestore.collection("subscriptions").document(aliceUid)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            subRef.set(
                mapOf(
                    "userId" to aliceUid,
                    "userEmail" to uniqueAliceEmail,
                    "status" to "trial",
                    "planType" to "trial"
                )
            ).await()
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            subRef.update(
                mapOf(
                    "paymentReported" to true,
                    "paymentReportedAt" to System.currentTimeMillis(),
                    "updatedAt" to System.currentTimeMillis()
                )
            ).await()
        }

        val selfActivateEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                subRef.update(mapOf("status" to "active", "planType" to "vitalicio")).await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, selfActivateEx.code)

        // Bob cannot read Alice's subscription
        signInTestUser(BOB_EMAIL)
        val bobSubReadEx = captureFirestoreException {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                subRef.get().await()
            }
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, bobSubReadEx.code)

        // Admin can activate Alice's subscription and clean up
        signInTestUser(ADMIN_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            subRef.set(
                mapOf(
                    "status" to "active",
                    "planType" to "vitalicio",
                    "paymentReported" to false
                ),
                SetOptions.merge()
            ).await()
        }
        val updatedSub = withTimeout(DEFAULT_TIMEOUT_MS) { subRef.get().await() }
        assertEquals("active", updatedSub.getString("status"))
        withTimeout(DEFAULT_TIMEOUT_MS) { subRef.delete().await() }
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
        const val ALICE_EMAIL = "alice_rules@test.com"
        const val BOB_EMAIL = "bob_rules@test.com"
        const val ADMIN_EMAIL = "becca2julia@gmail.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
    }
}
