"use strict";

const {
  AUTO_APPOINTMENT_PREFIX,
  AUTO_CLIENT_PREFIX,
  hasActiveBusinessPlan,
  resolveRequestServices,
  hasScheduleConflict,
  pickClientMatch,
  buildAutoClientDoc,
  buildAutoAppointmentDoc,
  appendBusySlot,
} = require("./autoConfirmCore");

async function processBookingRequestCreated({
  db,
  slug,
  requestId,
  nowMs = Date.now(),
  serverTimestamp,
  getOwnerEmail = null,
}) {
  if (!db || !slug || !requestId) {
    return { action: "invalid_args" };
  }

  const profileRef = db.collection("public_booking").doc(slug);
  const requestRef = profileRef.collection("requests").doc(requestId);

  return db.runTransaction(async (tx) => {
    const reqSnap = await tx.get(requestRef);
    if (!reqSnap.exists) {
      return { action: "skipped_missing_request" };
    }
    const req = reqSnap.data() || {};
    if (req.status !== "pendente") {
      return { action: "skipped_not_pending", status: req.status };
    }

    const ownerUid = String(req.ownerUid || "").trim();
    if (!ownerUid) {
      return { action: "skipped_missing_owner" };
    }

    const profileSnap = await tx.get(profileRef);
    if (!profileSnap.exists) {
      return { action: "skipped_missing_profile" };
    }
    const profile = profileSnap.data() || {};
    if (profile.enabled !== true || String(profile.ownerUid || "").trim() !== ownerUid) {
      return { action: "skipped_disabled_or_owner_mismatch" };
    }

    const userRef = db.collection("users").doc(ownerUid);
    const settingsRef = userRef.collection("settings").doc("1");
    const subRef = db.collection("subscriptions").doc(ownerUid);

    const [settingsSnap, subSnap] = await Promise.all([
      tx.get(settingsRef),
      tx.get(subRef),
    ]);

    const settings = settingsSnap.exists ? settingsSnap.data() || {} : null;
    const autoConfirmEnabled = settings
      ? settings.autoConfirmOnlineBooking === true
      : profile.autoConfirmOnlineBooking === true;

    if (!autoConfirmEnabled) {
      return { action: "skipped_manual_mode" };
    }

    const subData = subSnap.exists ? subSnap.data() || {} : null;
    let isBusinessAuthorized = hasActiveBusinessPlan(subData, "", nowMs);
    if (!isBusinessAuthorized && typeof getOwnerEmail === "function") {
      try {
        const ownerEmail = (await getOwnerEmail(ownerUid)) || "";
        isBusinessAuthorized = hasActiveBusinessPlan(subData, ownerEmail, nowMs);
      } catch (_) {
        isBusinessAuthorized = false;
      }
    }
    if (!isBusinessAuthorized) {
      return { action: "skipped_not_business_plan" };
    }

    const reqDate = String(req.date || "").trim();
    const reqTime = String(req.time || "").trim();
    if (!reqDate || !reqTime) {
      return { action: "skipped_invalid_datetime" };
    }

    const requestedProfId = String(req.professionalId || "").trim() || null;

    const apptsQuery = userRef.collection("appointments").where("date", "==", reqDate);
    const blocksQuery = userRef.collection("blocked_times").where("date", "==", reqDate);
    const servicesCol = userRef.collection("services");
    const clientsCol = userRef.collection("clients");
    const profDocRef = requestedProfId ? userRef.collection("professionals").doc(requestedProfId) : null;

    const [apptsSnap, blocksSnap, servicesSnap, clientsSnap, profSnap] = await Promise.all([
      tx.get(apptsQuery),
      tx.get(blocksQuery),
      tx.get(servicesCol),
      tx.get(clientsCol),
      profDocRef ? tx.get(profDocRef) : Promise.resolve(null),
    ]);

    const ownerServices = servicesSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
    const existingAppointments = apptsSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
    const existingBlocks = blocksSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
    const existingClients = clientsSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));

    const clientsById = new Map();
    for (const c of existingClients) {
      if (c && c.id) clientsById.set(c.id, c);
    }

    const resolvedServices = resolveRequestServices(req, ownerServices);

    const activeProf =
      profSnap && profSnap.exists && profSnap.data()?.active !== false
        ? { id: profSnap.id, ...(profSnap.data() || {}) }
        : null;
    const resolvedProfId = activeProf ? activeProf.id : requestedProfId;
    const resolvedProfName =
      String(activeProf?.name || req.professionalName || "").trim();
    const commissionPercent =
      typeof activeProf?.commissionPercent === "number" ? activeProf.commissionPercent : null;

    const conflict = hasScheduleConflict({
      date: reqDate,
      startTime: reqTime,
      durationMinutes: resolvedServices.resolvedDuration,
      professionalId: resolvedProfId,
      appointments: existingAppointments,
      blockedTimes: existingBlocks,
      clientsById,
    });

    if (conflict.hasConflict) {
      const rejectionReason = conflict.reason
        ? `Horário ocupado automaticamente: ${conflict.reason}`.slice(0, 240)
        : "Este horário acabou de ser ocupado na agenda.";
      tx.update(requestRef, {
        status: "recusado",
        rejectionReason,
        updatedAt: serverTimestamp,
      });
      return { action: "rejected_conflict", reason: rejectionReason };
    }

    const matchedClient = pickClientMatch(existingClients, req.clientName, req.clientPhone);
    let clientId;
    let clientNameSnapshot;
    let createdNewClient = false;

    if (matchedClient) {
      clientId = matchedClient.id;
      clientNameSnapshot = String(matchedClient.name || req.clientName || "").trim();
    } else {
      clientId = `${AUTO_CLIENT_PREFIX}${requestId}`;
      clientNameSnapshot = String(req.clientName || "").trim();
      const clientDoc = buildAutoClientDoc({
        clientId,
        clientName: req.clientName,
        clientPhone: req.clientPhone,
        ownerUid,
        nowMs,
      });
      tx.set(clientsCol.doc(clientId), clientDoc);
      createdNewClient = true;
    }

    const appointmentId = `${AUTO_APPOINTMENT_PREFIX}${requestId}`;
    const apptDoc = buildAutoAppointmentDoc({
      appointmentId,
      clientId,
      clientNameSnapshot,
      resolvedServiceName: resolvedServices.resolvedServiceName,
      servicesJson: resolvedServices.servicesJson,
      entries: resolvedServices.entries,
      date: reqDate,
      time: reqTime,
      duration: resolvedServices.resolvedDuration,
      value: resolvedServices.resolvedPrice,
      notes: req.notes || "",
      professionalId: resolvedProfId,
      professionalNameSnapshot: resolvedProfName,
      commissionPercent,
      ownerUid,
      nowMs,
    });

    tx.set(userRef.collection("appointments").doc(appointmentId), apptDoc);

    tx.update(requestRef, {
      status: "aprovado",
      autoConfirmed: true,
      appointmentId,
      clientId,
      updatedAt: serverTimestamp,
    });

    const updatedBusySlots = appendBusySlot(profile.busySlots, {
      date: reqDate,
      startTime: reqTime,
      durationMinutes: resolvedServices.resolvedDuration,
      professionalId: resolvedProfId || "",
    });
    tx.update(profileRef, {
      busySlots: updatedBusySlots,
      updatedAt: serverTimestamp,
      updatedAtMs: nowMs,
    });

    return {
      action: "confirmed",
      appointmentId,
      clientId,
      createdNewClient,
    };
  });
}

module.exports = {
  processBookingRequestCreated,
};
