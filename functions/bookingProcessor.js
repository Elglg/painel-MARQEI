"use strict";

const {
  AUTO_APPOINTMENT_PREFIX,
  AUTO_CLIENT_PREFIX,
  AUTO_ORDER_TX_PREFIX,
  AUTO_ADVANCE_PIX_TX_PREFIX,
  nonNegativeNumber,
  hasActiveBusinessPlan,
  resolveRequestServices,
  resolveRequestProducts,
  resolveExpectedRequestAdvance,
  hasScheduleConflict,
  pickClientMatch,
  buildAutoClientDoc,
  buildAutoAppointmentDoc,
  buildAutoProductOrderTransactionDoc,
  buildAutoAdvancePixTransactionDoc,
  appendBusySlot,
} = require("./autoConfirmCore");

async function processBookingRequestCreated({
  db,
  slug,
  requestId,
  nowMs = Date.now(),
  serverTimestamp,
  getOwnerEmail = null,
  verifiedPixPaid = false,
  paidAmount = 0,
  mpPaymentId = null,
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

    const requestType = String(req.requestType || "service_booking").trim();
    const isProductOrder = requestType === "product_order";
    const hasProducts = Array.isArray(req.products) && req.products.length > 0;
    const reqDate = String(req.date || "").trim();
    const reqTime = String(req.time || "").trim();

    if (isProductOrder) {
      if (!hasProducts) {
        return { action: "skipped_invalid_products" };
      }
    } else if (!reqDate || !reqTime) {
      return { action: "skipped_invalid_datetime" };
    }

    const requestedProfId = isProductOrder ? null : (String(req.professionalId || "").trim() || null);

    const clientsCol = userRef.collection("clients");
    const productsCol = userRef.collection("products");

    const clientsPromise = tx.get(clientsCol);
    const productsPromise = (isProductOrder || hasProducts) ? tx.get(productsCol) : Promise.resolve(null);
    const apptsPromise = isProductOrder
      ? Promise.resolve(null)
      : tx.get(userRef.collection("appointments").where("date", "==", reqDate));
    const blocksPromise = isProductOrder
      ? Promise.resolve(null)
      : tx.get(userRef.collection("blocked_times").where("date", "==", reqDate));
    const servicesPromise = isProductOrder ? Promise.resolve(null) : tx.get(userRef.collection("services"));
    const profPromise = requestedProfId
      ? tx.get(userRef.collection("professionals").doc(requestedProfId))
      : Promise.resolve(null);

    const [clientsSnap, productsSnap, apptsSnap, blocksSnap, servicesSnap, profSnap] = await Promise.all([
      clientsPromise,
      productsPromise,
      apptsPromise,
      blocksPromise,
      servicesPromise,
      profPromise,
    ]);

    const existingClients = clientsSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
    const ownerProducts = productsSnap ? productsSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) })) : [];
    const productsById = new Map();
    for (const p of ownerProducts) {
      if (p && p.id) productsById.set(p.id, p);
    }

    const resolvedProducts = (isProductOrder || hasProducts)
      ? resolveRequestProducts(req, ownerProducts, { strictCatalog: true })
      : { entries: [], productsTotal: 0, productsJson: "", productsLabel: "", qtyByProductId: {}, stockIssues: [] };

    if ((isProductOrder || hasProducts) && resolvedProducts.stockIssues.length > 0) {
      const rejectionReason = String(resolvedProducts.stockIssues[0] || "Estoque insuficiente.").slice(0, 240);
      tx.update(requestRef, {
        status: "recusado",
        rejectionReason,
        updatedAt: serverTimestamp,
      });
      return { action: "rejected_stock", reason: rejectionReason };
    }

    let resolvedServices = null;
    let resolvedProfId = null;
    let resolvedProfName = "";
    let commissionPercent = null;
    let conflictResult = { hasConflict: false, reason: null };

    if (!isProductOrder) {
      const ownerServices = servicesSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
      const existingAppointments = apptsSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
      const existingBlocks = blocksSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));

      const clientsById = new Map();
      for (const c of existingClients) {
        if (c && c.id) clientsById.set(c.id, c);
      }

      resolvedServices = resolveRequestServices(req, ownerServices);

      const activeProf =
        profSnap && profSnap.exists && profSnap.data()?.active !== false
          ? { id: profSnap.id, ...(profSnap.data() || {}) }
          : null;
      resolvedProfId = activeProf ? activeProf.id : requestedProfId;
      resolvedProfName = String(activeProf?.name || req.professionalName || "").trim();
      commissionPercent =
        typeof activeProf?.commissionPercent === "number" ? activeProf.commissionPercent : null;

      conflictResult = hasScheduleConflict({
        date: reqDate,
        startTime: reqTime,
        durationMinutes: resolvedServices.resolvedDuration,
        professionalId: resolvedProfId,
        appointments: existingAppointments,
        blockedTimes: existingBlocks,
        clientsById,
      });

      if (conflictResult.hasConflict) {
        const rejectionReason = conflictResult.reason
          ? `Horário ocupado automaticamente: ${conflictResult.reason}`.slice(0, 240)
          : "Este horário acabou de ser ocupado na agenda.";
        tx.update(requestRef, {
          status: "recusado",
          rejectionReason,
          updatedAt: serverTimestamp,
        });
        return { action: "rejected_conflict", reason: rejectionReason };
      }
    }

    const expectedAdvanceAmount = resolveExpectedRequestAdvance({
      settings,
      profile,
      req,
      resolvedServices,
      resolvedProducts,
    });
    const isPixPaid = Boolean(verifiedPixPaid) || req.pixStatus === "paid";

    if (expectedAdvanceAmount > 0 && !isPixPaid) {
      return {
        action: "skipped_awaiting_pix",
        expectedAdvanceAmount,
      };
    }

    const grandTotal = Number(
      (
        nonNegativeNumber(resolvedServices?.resolvedPrice, 0) +
        nonNegativeNumber(resolvedProducts?.productsTotal, 0)
      ).toFixed(2)
    );
    const rawSettledDeposit = isPixPaid
      ? Math.max(
          nonNegativeNumber(paidAmount, 0),
          nonNegativeNumber(req.pixPaidAmount, 0),
          expectedAdvanceAmount
        )
      : 0;
    const settledDeposit = Number(
      (grandTotal > 0 ? Math.min(grandTotal, rawSettledDeposit) : rawSettledDeposit).toFixed(2)
    );
    const effectiveMpPaymentId = mpPaymentId || req.mpPaymentId || null;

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
        notes: isProductOrder
          ? "Cadastrado via pedido online de produto"
          : "Cadastrado via agendamento automático por link",
        ownerUid,
        nowMs,
      });
      tx.set(clientsCol.doc(clientId), clientDoc);
      createdNewClient = true;
    }

    const deductedProductEntries = Object.entries(resolvedProducts.qtyByProductId || {});
    let updatedProfileProducts = null;
    if (!req.stockDeducted && deductedProductEntries.length > 0) {
      for (const [pid, qtyNeeded] of deductedProductEntries) {
        const prod = productsById.get(pid);
        if (!prod) continue;
        const currentQty = Math.max(0, Math.round(Number(prod.qty || 0)));
        const nextQty = Math.max(0, currentQty - qtyNeeded);
        tx.update(productsCol.doc(pid), {
          qty: nextQty,
          updatedAt: nowMs,
        });
      }
      if (Array.isArray(profile.products)) {
        updatedProfileProducts = profile.products
          .map((item) => {
            if (!item || typeof item !== "object") return null;
            const pid = String(item.id || "").trim();
            const usedQty = resolvedProducts.qtyByProductId[pid] || 0;
            if (!usedQty) return item;
            const prevQty = Math.max(0, Math.round(Number(item.qty || 0)));
            const nextQty = Math.max(0, prevQty - usedQty);
            return nextQty > 0 ? { ...item, qty: nextQty } : null;
          })
          .filter(Boolean);
      }
    }

    if (isProductOrder) {
      const transactionId = `${AUTO_ORDER_TX_PREFIX}${requestId}`;
      const advPixTxId = `${AUTO_ADVANCE_PIX_TX_PREFIX}${requestId}`;
      const orderTotal = resolvedProducts.productsTotal;

      if (settledDeposit > 0) {
        const advTxDoc = buildAutoAdvancePixTransactionDoc({
          transactionId: advPixTxId,
          clientId,
          clientName: clientNameSnapshot,
          descLabel: resolvedProducts.productsLabel || "Pedido de produtos",
          amount: settledDeposit,
          appointmentId: transactionId,
          ownerUid,
          nowMs,
        });
        tx.set(userRef.collection("transactions").doc(advPixTxId), advTxDoc);
      }

      const remainingOrder = Number(Math.max(0, orderTotal - settledDeposit).toFixed(2));
      if (remainingOrder > 0.01) {
        const txDoc = buildAutoProductOrderTransactionDoc({
          transactionId,
          clientId,
          clientName: clientNameSnapshot,
          productsLabel: resolvedProducts.productsLabel,
          productsTotal: remainingOrder,
          paymentMethod: settledDeposit > 0 ? "Online / Retirada" : "Online / Retirada",
          descOverride: settledDeposit > 0
            ? `Saldo pedido online (${clientNameSnapshot}) — ${resolvedProducts.productsLabel}`
            : "",
          ownerUid,
          nowMs,
        });
        tx.set(userRef.collection("transactions").doc(transactionId), txDoc);
      }

      const orderReqPatch = {
        status: "aprovado",
        autoConfirmed: true,
        clientId,
        products: resolvedProducts.entries,
        productsTotal: resolvedProducts.productsTotal,
        stockDeducted: true,
        updatedAt: serverTimestamp,
      };
      if (settledDeposit > 0) {
        orderReqPatch.pixStatus = "paid";
        orderReqPatch.pixPaidAmount = settledDeposit;
        orderReqPatch.pixPaidAt = req.pixPaidAt || nowMs;
      }
      if (effectiveMpPaymentId) {
        orderReqPatch.mpPaymentId = String(effectiveMpPaymentId);
      }
      tx.update(requestRef, orderReqPatch);

      const profilePatch = {
        updatedAt: serverTimestamp,
        updatedAtMs: nowMs,
      };
      if (updatedProfileProducts !== null) {
        profilePatch.products = updatedProfileProducts;
      }
      tx.update(profileRef, profilePatch);

      return {
        action: "confirmed",
        requestType: "product_order",
        clientId,
        transactionId: remainingOrder > 0.01 ? transactionId : advPixTxId,
        createdNewClient,
        pixPaidAmount: settledDeposit,
      };
    }

    const appointmentId = `${AUTO_APPOINTMENT_PREFIX}${requestId}`;
    const hasAnyProducts = resolvedProducts.entries.length > 0;
    const totalAppointmentValue = Number(
      (resolvedServices.resolvedPrice + resolvedProducts.productsTotal).toFixed(2)
    );
    const apptPaymentStatus =
      settledDeposit <= 0
        ? "pendente"
        : settledDeposit >= totalAppointmentValue - 0.01
          ? "pago"
          : "parcial";
    const apptPaidAt = settledDeposit > 0 ? (req.pixPaidAt || nowMs) : null;

    const apptDoc = buildAutoAppointmentDoc({
      appointmentId,
      clientId,
      clientNameSnapshot,
      resolvedServiceName: resolvedServices.resolvedServiceName,
      servicesJson: resolvedServices.servicesJson,
      entries: resolvedServices.entries,
      products: resolvedProducts.entries,
      productsJson: resolvedProducts.productsJson,
      productsTotal: resolvedProducts.productsTotal,
      stockDeducted: hasAnyProducts,
      date: reqDate,
      time: reqTime,
      duration: resolvedServices.resolvedDuration,
      value: totalAppointmentValue,
      paidValue: settledDeposit,
      paymentStatus: apptPaymentStatus,
      paidAt: apptPaidAt,
      notes: req.notes || "",
      professionalId: resolvedProfId,
      professionalNameSnapshot: resolvedProfName,
      commissionPercent,
      ownerUid,
      nowMs,
    });

    tx.set(userRef.collection("appointments").doc(appointmentId), apptDoc);

    if (settledDeposit > 0) {
      const advPixTxId = `${AUTO_ADVANCE_PIX_TX_PREFIX}${requestId}`;
      const advTxDoc = buildAutoAdvancePixTransactionDoc({
        transactionId: advPixTxId,
        clientId,
        clientName: clientNameSnapshot,
        descLabel: resolvedServices.resolvedServiceName,
        amount: settledDeposit,
        appointmentId,
        ownerUid,
        nowMs,
      });
      tx.set(userRef.collection("transactions").doc(advPixTxId), advTxDoc);
    }

    const requestPatch = {
      status: "aprovado",
      autoConfirmed: true,
      appointmentId,
      clientId,
      updatedAt: serverTimestamp,
    };
    if (hasAnyProducts) {
      requestPatch.products = resolvedProducts.entries;
      requestPatch.productsTotal = resolvedProducts.productsTotal;
      requestPatch.stockDeducted = true;
    }
    if (settledDeposit > 0) {
      requestPatch.pixStatus = "paid";
      requestPatch.pixPaidAmount = settledDeposit;
      requestPatch.pixPaidAt = req.pixPaidAt || nowMs;
    }
    if (effectiveMpPaymentId) {
      requestPatch.mpPaymentId = String(effectiveMpPaymentId);
    }
    tx.update(requestRef, requestPatch);

    const updatedBusySlots = appendBusySlot(profile.busySlots, {
      date: reqDate,
      startTime: reqTime,
      durationMinutes: resolvedServices.resolvedDuration,
      professionalId: resolvedProfId || "",
    });
    const profilePatch = {
      busySlots: updatedBusySlots,
      updatedAt: serverTimestamp,
      updatedAtMs: nowMs,
    };
    if (updatedProfileProducts !== null) {
      profilePatch.products = updatedProfileProducts;
    }
    tx.update(profileRef, profilePatch);

    return {
      action: "confirmed",
      requestType: "service_booking",
      appointmentId,
      clientId,
      createdNewClient,
      pixPaidAmount: settledDeposit,
    };
  });
}

module.exports = {
  processBookingRequestCreated,
};
