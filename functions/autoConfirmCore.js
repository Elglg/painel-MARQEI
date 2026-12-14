"use strict";

const DATABASE_ID = "ai-studio-android-painelde-34187ec9-e7b2-4f29-94d8-800cab9266f7";
const ADMIN_EMAILS = new Set(["becca2julia@gmail.com"]);
const AUTO_APPOINTMENT_PREFIX = "auto_";
const AUTO_CLIENT_PREFIX = "cli_auto_";

function normalizeBrazilDigits(phone) {
  const digits = String(phone || "").replace(/\D+/g, "");
  if (digits.startsWith("55") && digits.length >= 12) {
    return digits.slice(2);
  }
  return digits;
}

function clampInt(val, min, max, fallback) {
  const num = Number(val);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(min, Math.min(max, Math.round(num)));
}

function nonNegativeNumber(val, fallback = 0) {
  const num = Number(val);
  if (!Number.isFinite(num) || num < 0) return fallback;
  return num;
}

function timeToMinutes(timeStr) {
  const parts = String(timeStr || "").trim().split(":");
  const h = Number.parseInt(parts[0], 10);
  const m = Number.parseInt(parts[1], 10);
  const safeH = Number.isFinite(h) ? Math.max(0, Math.min(23, h)) : 0;
  const safeM = Number.isFinite(m) ? Math.max(0, Math.min(59, m)) : 0;
  return safeH * 60 + safeM;
}

function isIntervalOverlap(start1, end1, start2, end2) {
  return start1 < end2 && end1 > start2;
}

function isBusinessPlanType(planType) {
  return typeof planType === "string" && /^business.*/i.test(planType.trim());
}

function hasActiveBusinessPlan(subData, ownerEmail = "", nowMs = Date.now()) {
  if (typeof ownerEmail === "string" && ADMIN_EMAILS.has(ownerEmail.trim().toLowerCase())) {
    return true;
  }
  if (!subData || typeof subData !== "object") return false;
  const status = subData.status;
  if (status === "active") {
    if (!isBusinessPlanType(subData.planType)) return false;
    const validUntil = subData.validUntil;
    if (validUntil == null) return true;
    return typeof validUntil === "number" && (validUntil <= 0 || nowMs <= validUntil);
  }
  if (status === "trial_business") {
    const pt = subData.planType;
    const validPlanField =
      pt == null || pt === "" || pt === "trial" || isBusinessPlanType(pt);
    if (!validPlanField) return false;
    return typeof subData.trialEndDate === "number" && nowMs <= subData.trialEndDate;
  }
  return false;
}

function resolveRequestServices(requestData, ownerServices = []) {
  const req = requestData || {};
  const serviceList = Array.isArray(ownerServices) ? ownerServices : [];
  const rawEntries = Array.isArray(req.services) ? req.services : [];

  let entries = [];
  if (rawEntries.length > 0) {
    entries = rawEntries
      .map((item) => {
        if (!item || typeof item !== "object") return null;
        const rawId = String(item.serviceId || item.id || "").trim();
        const rawName = String(item.name || "").trim();
        const matched = serviceList.find(
          (s) =>
            (rawId && String(s.id || "").trim() === rawId) ||
            (rawName && String(s.name || "").trim().toLowerCase() === rawName.toLowerCase())
        );
        const name = String(matched?.name || rawName).trim();
        if (!name) return null;
        return {
          serviceId: String(matched?.id || rawId).trim(),
          name,
          price: nonNegativeNumber(matched?.price ?? item.price, 0),
          durationMinutes: clampInt(matched?.durationMinutes ?? item.durationMinutes, 5, 720, 30),
        };
      })
      .filter(Boolean);
  } else {
    const reqServiceId = String(req.serviceId || "").trim();
    const reqServiceName = String(req.serviceName || "").trim();
    const matched = serviceList.find(
      (s) =>
        (reqServiceId && String(s.id || "").trim() === reqServiceId) ||
        (reqServiceName && String(s.name || "").trim().toLowerCase() === reqServiceName.toLowerCase())
    );
    const name = String(matched?.name || reqServiceName).trim();
    if (name) {
      entries = [
        {
          serviceId: String(matched?.id || reqServiceId).trim(),
          name,
          price: nonNegativeNumber(matched?.price ?? req.servicePrice, 0),
          durationMinutes: clampInt(matched?.durationMinutes ?? req.durationMinutes, 5, 720, 30),
        },
      ];
    }
  }

  const resolvedDuration =
    entries.length > 0
      ? clampInt(
          entries.reduce((acc, e) => acc + clampInt(e.durationMinutes, 5, 720, 30), 0),
          5,
          720,
          30
        )
      : clampInt(req.durationMinutes, 5, 720, 30);

  const resolvedPrice =
    entries.length > 0
      ? entries.reduce((acc, e) => acc + nonNegativeNumber(e.price, 0), 0)
      : nonNegativeNumber(req.servicePrice, 0);

  const resolvedServiceName =
    entries.map((e) => e.name).join(" + ") || String(req.serviceName || "").trim() || "Serviço";

  return {
    entries,
    resolvedDuration,
    resolvedPrice,
    resolvedServiceName,
    servicesJson: entries.length > 0 ? JSON.stringify(entries) : "",
  };
}

function hasScheduleConflict({
  date,
  startTime,
  durationMinutes,
  professionalId = null,
  appointments = [],
  blockedTimes = [],
  clientsById = new Map(),
}) {
  const startMins = timeToMinutes(startTime);
  const endMins = startMins + clampInt(durationMinutes, 5, 720, 30);
  const targetProfId = String(professionalId || "").trim() || null;

  for (const appt of appointments) {
    if (!appt || typeof appt !== "object") continue;
    if (String(appt.date || "").trim() !== String(date || "").trim()) continue;
    if (String(appt.status || "").trim().toLowerCase() === "cancelado") continue;

    const existingProfId = String(appt.professionalId || "").trim() || null;
    const sameLane = !targetProfId || !existingProfId || existingProfId === targetProfId;
    if (!sameLane) continue;

    const aStart = timeToMinutes(appt.time);
    const aDuration = clampInt(appt.duration ?? appt.durationMinutes, 5, 720, 60);
    const aEnd = aStart + aDuration;

    if (isIntervalOverlap(startMins, endMins, aStart, aEnd)) {
      const client = clientsById instanceof Map ? clientsById.get(appt.clientId) : null;
      const clientName =
        String(client?.name || appt.clientNameSnapshot || "Cliente").trim() || "Cliente";
      const profName = String(appt.professionalNameSnapshot || "").trim();
      const profSuffix = profName ? ` com ${profName}` : "";
      const svc = String(appt.service || appt.serviceName || "Serviço").trim();
      return {
        hasConflict: true,
        reason: `Agendamento de ${clientName}${profSuffix} às ${appt.time} (${svc})`,
      };
    }
  }

  for (const block of blockedTimes) {
    if (!block || typeof block !== "object") continue;
    if (String(block.date || "").trim() !== String(date || "").trim()) continue;
    const bStart = timeToMinutes(block.startTime);
    const bEnd = timeToMinutes(block.endTime);
    if (bEnd <= bStart) continue;

    if (isIntervalOverlap(startMins, endMins, bStart, bEnd)) {
      const reasonText = String(block.reason || "").trim();
      return {
        hasConflict: true,
        reason: `Horário bloqueado (${block.startTime} - ${block.endTime})${reasonText ? `: ${reasonText}` : ""}`,
      };
    }
  }

  return { hasConflict: false, reason: null };
}

function pickClientMatch(existingClients, clientName, clientPhone) {
  const list = Array.isArray(existingClients) ? existingClients.filter((c) => c && !c.archived) : [];
  const targetDigits = normalizeBrazilDigits(clientPhone);
  const trimmedName = String(clientName || "").trim().toLowerCase();
  const trimmedPhone = String(clientPhone || "").trim();

  return (
    list.find((existing) => {
      const existingDigits = normalizeBrazilDigits(existing.phone);
      if (targetDigits.length >= 8 && existingDigits.length >= 8) {
        return existingDigits === targetDigits;
      }
      return (
        String(existing.name || "").trim().toLowerCase() === trimmedName &&
        String(existing.phone || "").trim() === trimmedPhone
      );
    }) || null
  );
}

function buildAutoClientDoc({ clientId, clientName, clientPhone, ownerUid, nowMs }) {
  return {
    id: clientId,
    name: String(clientName || "").trim().slice(0, 80),
    phone: String(clientPhone || "").trim().slice(0, 20),
    type: "novo",
    notes: "Cadastrado via agendamento automático por link",
    createdAt: nowMs,
    updatedAt: nowMs,
    archived: false,
    ownerUid,
  };
}

function buildAutoAppointmentDoc({
  appointmentId,
  clientId,
  clientNameSnapshot,
  resolvedServiceName,
  servicesJson,
  entries,
  date,
  time,
  duration,
  value,
  notes,
  professionalId,
  professionalNameSnapshot,
  commissionPercent,
  ownerUid,
  nowMs,
}) {
  const doc = {
    id: appointmentId,
    clientId,
    service: resolvedServiceName,
    serviceName: resolvedServiceName,
    date,
    time,
    duration,
    value,
    paidValue: 0,
    status: "agendado",
    paymentStatus: "pendente",
    notes: String(notes || "").trim().slice(0, 300),
    createdAt: nowMs,
    updatedAt: nowMs,
    ownerUid,
    servicesJson,
    services: entries,
    clientNameSnapshot: String(clientNameSnapshot || "").trim(),
    professionalId: professionalId || null,
    professionalNameSnapshot: String(professionalNameSnapshot || "").trim(),
  };
  if (typeof commissionPercent === "number" && Number.isFinite(commissionPercent)) {
    doc.commissionPercent = commissionPercent;
  }
  return doc;
}

function appendBusySlot(existingBusySlots, newSlot) {
  const list = Array.isArray(existingBusySlots) ? existingBusySlots : [];
  const normalizedNew = {
    date: String(newSlot.date || "").trim(),
    startTime: String(newSlot.startTime || "").trim(),
    durationMinutes: clampInt(newSlot.durationMinutes, 5, 720, 30),
    professionalId: String(newSlot.professionalId || "").trim(),
  };

  const combined = [...list, normalizedNew].filter(
    (s) => s && typeof s === "object" && s.date && s.startTime
  );

  const deduped = [];
  const seen = new Set();
  for (const s of combined) {
    const clean = {
      date: String(s.date).trim(),
      startTime: String(s.startTime).trim(),
      durationMinutes: clampInt(s.durationMinutes, 5, 720, 30),
      professionalId: String(s.professionalId || "").trim(),
    };
    const key = `${clean.date}|${clean.startTime}|${clean.durationMinutes}|${clean.professionalId}`;
    if (!seen.has(key)) {
      seen.add(key);
      deduped.push(clean);
    }
  }

  deduped.sort((a, b) => {
    if (a.date !== b.date) return a.date.localeCompare(b.date);
    return a.startTime.localeCompare(b.startTime);
  });

  return deduped.slice(0, 400);
}

module.exports = {
  DATABASE_ID,
  ADMIN_EMAILS,
  AUTO_APPOINTMENT_PREFIX,
  AUTO_CLIENT_PREFIX,
  normalizeBrazilDigits,
  clampInt,
  nonNegativeNumber,
  timeToMinutes,
  isIntervalOverlap,
  isBusinessPlanType,
  hasActiveBusinessPlan,
  resolveRequestServices,
  hasScheduleConflict,
  pickClientMatch,
  buildAutoClientDoc,
  buildAutoAppointmentDoc,
  appendBusySlot,
};
