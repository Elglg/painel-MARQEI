package com.example

import com.example.data.model.UserSubscription
import com.example.util.PixPayloadGenerator
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun testPixPayloadGenerator_containsExpectedFields() {
    val payload = PixPayloadGenerator.generatePixPayload(
      key = "becca2julia@gmail.com",
      name = "Painel Clientes",
      city = "SAO PAULO",
      amount = 29.90,
      txId = "ASSINA"
    )
    assertTrue(payload.startsWith("000201"))
    assertTrue(payload.contains("br.gov.bcb.pix"))
    assertTrue(payload.contains("becca2julia@gmail.com"))
    assertTrue(payload.contains("29.90"))
    assertTrue(payload.contains("6304")) // CRC16 field
  }

  @Test
  fun testUserSubscription_trialWithin7Days_isAccessAllowed() {
    val now = System.currentTimeMillis()
    val sub = UserSubscription(
      userId = "u1",
      userEmail = "cliente@teste.com",
      status = "trial",
      trialStartDate = now,
      trialEndDate = now + (7L * 24 * 60 * 60 * 1000)
    )
    assertTrue(sub.isAccessAllowed(isAdmin = false))
    assertTrue(sub.isTrialActive())
    assertEquals(7, sub.remainingTrialDays())
  }

  @Test
  fun testUserSubscription_trialExpired_isAccessBlocked() {
    val past = System.currentTimeMillis() - 1000
    val sub = UserSubscription(
      userId = "u1",
      userEmail = "cliente@teste.com",
      status = "trial",
      trialStartDate = past - (8L * 24 * 60 * 60 * 1000),
      trialEndDate = past
    )
    assertFalse(sub.isAccessAllowed(isAdmin = false))
    assertTrue(sub.isExpired())
  }

  @Test
  fun testUserSubscription_suspended_isAccessBlocked_evenIfPaid() {
    val future = System.currentTimeMillis() + (30L * 24 * 60 * 60 * 1000)
    val sub = UserSubscription(
      userId = "u1",
      userEmail = "cliente@teste.com",
      status = "suspended",
      validUntil = future
    )
    assertFalse(sub.isAccessAllowed(isAdmin = false))
    assertTrue(sub.isSuspended())
    // Admin can always access
    assertTrue(sub.isAccessAllowed(isAdmin = true))
  }

  @Test
  fun testUserSubscription_admin_alwaysHasAccess() {
    val sub = UserSubscription(
      userId = "admin1",
      userEmail = "becca2julia@gmail.com",
      status = "suspended"
    )
    assertTrue(sub.isAccessAllowed(isAdmin = true))
  }
}

