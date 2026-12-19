import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";

const htmlPath = path.resolve("./public/booking/index.html");
const htmlContent = fs.readFileSync(htmlPath, "utf8");

const startMarker = "// === PURE_BOOKING_CORE_START ===";
const endMarker = "// === PURE_BOOKING_CORE_END ===";
const startIdx = htmlContent.indexOf(startMarker);
const endIdx = htmlContent.indexOf(endMarker);
assert.ok(startIdx !== -1 && endIdx > startIdx, "PURE_BOOKING_CORE markers must exist in index.html");

const coreSource = htmlContent.slice(startIdx, endIdx + endMarker.length);
const context = { setTimeout, clearTimeout, TextEncoder };
vm.createContext(context);
vm.runInContext(
  `${coreSource}
  this.__CORE__ = {
    sanitizeHexColor,
    parseHexToRgb,
    contrastRatio,
    computeThemeTokens,
    sanitizeImageSrc,
    buildMapsHref,
    buildWhatsappHref,
    buildInstagramInfo,
    getScheduleWindowForDate,
    getWeeklyHoursRows,
    formatWorkingSchedule,
    resolveSlugFromLocation,
    isValidSlug,
    formatBRL,
    getOnlineProfessionals,
    shouldAutoSkipProfessionalStep,
    getBookingStepSequence,
    getOnlineProducts,
    getProductCategories,
    groupProductsByCategory,
    getProductCartTotals,
    getServiceCategories,
    groupServicesByCategory,
    getServiceTotals,
    getDateBounds,
    isDaySelectable,
    computeSlotStatesForDate,
    isSpecificSlotFree,
    matchesBusySlotEntry,
    reconcileLocalOptimisticBusy,
    findFirstAvailableDate,
    formatPhoneBr,
    isValidPhoneBr,
    buildBookingRequestPayload,
    getConfirmationCopy,
    resolveAutoConfirmApiOutcome,
    withTimeout,
    hasItemActivePromo,
    getItemRegularPrice,
    getItemEffectivePrice,
    computeItemDeposit,
    formatItemAdvanceTag,
    isProfilePixEnabled,
    resolveProfilePixMode,
    computeOrderAdvanceSummary,
    normalizePixKey,
    generatePixBrCode,
    qrFormatBits,
    encodeQrMatrix
  };`,
  context
);

const core = context.__CORE__;

test("Static security & UX audit: zero innerHTML, zero fake media, fresh server revalidation present", () => {
  const scriptBlock = htmlContent.slice(htmlContent.indexOf("<script type=\"module\">"));
  assert.equal(scriptBlock.includes(".innerHTML"), false, "Script must NOT use innerHTML (XSS guard)");
  assert.equal(scriptBlock.includes("insertAdjacentHTML"), false, "Script must NOT use insertAdjacentHTML");
  assert.ok(scriptBlock.includes("getDocFromServer"), "Must re-validate availability directly from server before submit");
  assert.equal(/unsplash|picsum|placeholder\.com|lorem/i.test(htmlContent), false, "Must NOT include stock/placeholder images");
});

test("Theme contrast & color engine guarantees accessible foreground, surface, and background ink in light and dark modes", () => {
  const cases = [
    ["#FFFFFF", "#000000", "#F6F6F9"],
    ["#000000", "#FFFFFF", "#FAF6F0"],
    ["#FFEE00", "#121212", "#FFFFFF"],
    ["#FF7A1A", "#18181D", "#121218"],
    ["#18181D", "#0F172A", "#0F172A"],
    ["#0F766E", "#1F1218", "#1F1218"],
    ["#000000", "#18181D", "#000000"],
    ["invalid", "bad-color", "also-bad"]
  ];

  for (const [primary, secondary, bg] of cases) {
    const tokens = core.computeThemeTokens(primary, secondary, bg);
    const brandRgb = core.parseHexToRgb(tokens.brand);
    const fgRgb = core.parseHexToRgb(tokens.brandFg);
    const bgRgb = core.parseHexToRgb(tokens.bg);
    const surfaceRgb = core.parseHexToRgb(tokens.surface);
    const textRgb = core.parseHexToRgb(tokens.text);
    const bgTextRgb = core.parseHexToRgb(tokens.bgText);
    const inkRgb = core.parseHexToRgb(tokens.brandInk);
    const inkBgRgb = core.parseHexToRgb(tokens.brandInkBg);

    assert.ok(core.contrastRatio(brandRgb, fgRgb) >= 4.5, `Button fg contrast failed for ${primary} on ${bg}`);
    assert.ok(core.contrastRatio(textRgb, surfaceRgb) >= 4.5, `Card text contrast failed on surface for bg=${bg}`);
    assert.ok(core.contrastRatio(bgTextRgb, bgRgb) >= 4.5, `Page bg text contrast failed for bg=${bg}`);
    assert.ok(core.contrastRatio(inkRgb, surfaceRgb) >= 4.5, `Surface brand ink contrast failed for ${primary} on ${bg}`);
    assert.ok(core.contrastRatio(inkBgRgb, bgRgb) >= 4.5, `Page bg brand ink contrast failed for ${primary} on ${bg}`);
  }
});

test("Sanitizers and Maps builder block XSS schemes & preserve safe image/contact/maps URLs", () => {
  assert.equal(core.sanitizeImageSrc("javascript:alert(1)"), "");
  assert.equal(core.sanitizeImageSrc("data:text/html,<script>alert(1)</script>"), "");
  assert.equal(core.sanitizeImageSrc("http://insecure.example.com/a.jpg"), "");
  assert.equal(core.sanitizeImageSrc("data:image/jpeg;base64,/9j/4AAQSkZJRg=="), "data:image/jpeg;base64,/9j/4AAQSkZJRg==");
  assert.equal(core.sanitizeImageSrc("https://cdn.example.com/logo.webp"), "https://cdn.example.com/logo.webp");

  assert.equal(
    core.buildMapsHref("  Av. Paulista,\n1000 - São Paulo/SP  "),
    "https://www.google.com/maps/search/?api=1&query=Av.%20Paulista%2C%201000%20-%20S%C3%A3o%20Paulo%2FSP"
  );
  assert.equal(core.buildMapsHref("ab"), "");
  assert.equal(core.buildMapsHref("   "), "");
  assert.equal(core.buildMapsHref("javascript:alert(1)"), "");

  assert.equal(core.buildWhatsappHref("(11) 99988-7766"), "https://wa.me/5511999887766");
  assert.equal(core.buildWhatsappHref("123"), "");

  const plain = (v) => JSON.parse(JSON.stringify(v));
  assert.deepEqual(plain(core.buildInstagramInfo("@studio_marqei")), {
    label: "@studio_marqei",
    href: "https://instagram.com/studio_marqei"
  });
  assert.deepEqual(plain(core.buildInstagramInfo("javascript:alert(1)")), {
    label: "@javascriptalert1",
    href: "https://instagram.com/javascriptalert1"
  });
});

test("Service catalog categories, filtering, and multi-select totals", () => {
  const services = [
    { id: "s1", name: "Corte", price: 60, durationMinutes: 45, category: "Cabelo" },
    { id: "s2", name: "Barba", price: 40, durationMinutes: 30, category: "Barba" },
    { id: "s3", name: "Hidratação", price: 80, durationMinutes: 45, category: "Cabelo" }
  ];

  const plain = (v) => JSON.parse(JSON.stringify(v));
  assert.deepEqual(plain(core.getServiceCategories(services)), ["Cabelo", "Barba"]);
  const filtered = core.groupServicesByCategory(services, "Cabelo");
  assert.equal(filtered.length, 1);
  assert.equal(filtered[0].items.length, 2);

  const totals = core.getServiceTotals(services);
  assert.equal(totals.count, 3);
  assert.equal(totals.totalDuration, 120);
  assert.equal(totals.totalPrice, 180);
});

test("Professionals step skips cleanly for 0 or 1 online prof, shows 5 steps for 2+", () => {
  const plain = (v) => JSON.parse(JSON.stringify(v));
  const zeroProf = { professionals: [] };
  assert.equal(core.shouldAutoSkipProfessionalStep(zeroProf), true);
  assert.deepEqual(plain(Array.from(core.getBookingStepSequence(zeroProf), (s) => s.key)), ["services", "datetime", "details", "review"]);

  const oneProf = { professionals: [{ id: "p1", name: "Ana" }] };
  assert.equal(core.shouldAutoSkipProfessionalStep(oneProf), true);
  assert.deepEqual(plain(Array.from(core.getBookingStepSequence(oneProf), (s) => s.key)), ["services", "datetime", "details", "review"]);

  const twoProfs = { professionals: [{ id: "p1", name: "Ana" }, { id: "p2", name: "Bia" }] };
  assert.equal(core.shouldAutoSkipProfessionalStep(twoProfs), false);
  assert.deepEqual(plain(Array.from(core.getBookingStepSequence(twoProfs), (s) => s.key)), ["services", "professional", "datetime", "details", "review"]);
});

test("Slot availability blocks busy intervals, respects 'Sem preferência', and catches race condition before submit", () => {
  const profile = {
    ownerUid: "owner_1",
    workingDays: [1, 2, 3, 4, 5, 6],
    startHour: "09:00",
    endHour: "12:00",
    slotStepMinutes: 30,
    minAdvanceHours: 0,
    maxDaysAhead: 30,
    professionals: [
      { id: "p1", name: "Ana" },
      { id: "p2", name: "Bia" }
    ],
    busySlots: [
      { date: "2026-12-21", startTime: "09:30", durationMinutes: 60, professionalId: "p1" },
      { date: "2026-12-21", startTime: "10:00", durationMinutes: 30, professionalId: "p2" },
      { date: "2026-12-21", startTime: "11:00", durationMinutes: 60, professionalId: "" }
    ]
  };
  const nowMorning = new Date(2026, 11, 21, 7, 0, 0).getTime();

  // Specific prof p1 blocked from 09:00..10:30 for a 60m service overlapping 09:30
  assert.equal(core.isSpecificSlotFree(profile, "2026-12-21", "09:00", 60, profile.professionals[0], [], nowMorning), false);
  // Same 09:00 for p2 (who is only busy at 10:00..10:30) works for 60m!
  assert.equal(core.isSpecificSlotFree(profile, "2026-12-21", "09:00", 60, profile.professionals[1], [], nowMorning), true);
  // Studio-wide block at 11:00 blocks everyone including "Sem preferência"
  assert.equal(core.isSpecificSlotFree(profile, "2026-12-21", "11:00", 30, null, [], nowMorning), false);
  // 10:00 with "Sem preferência" is busy because BOTH p1 (09:30-10:30) and p2 (10:00-10:30) are busy
  assert.equal(core.isSpecificSlotFree(profile, "2026-12-21", "10:00", 30, null, [], nowMorning), false);

  // Fresh server snapshot adds a new busySlot at 09:00 for p2 -> pre-submit check must catch conflict!
  const updatedServerProfile = {
    ...profile,
    busySlots: [
      ...profile.busySlots,
      { date: "2026-12-21", startTime: "09:00", durationMinutes: 30, professionalId: "p2" }
    ]
  };
  assert.equal(core.isSpecificSlotFree(updatedServerProfile, "2026-12-21", "09:00", 60, profile.professionals[1], [], nowMorning), false);
});

test("Payload builder produces exact schema compatible with firestore.rules and Android", () => {
  const payload = core.buildBookingRequestPayload({
    slug: "studio-marqei",
    profile: { ownerUid: "uid_123" },
    selectedServices: [
      { id: "s1", name: "Manicure", price: 50, durationMinutes: 45 },
      { id: "s2", name: "Pedicure", price: 60, durationMinutes: 45 }
    ],
    selectedProfessional: { id: "p1", name: "Camila" },
    selectedDate: "2026-12-21",
    selectedTime: "14:00",
    clientName: "  Julia Lima  ",
    clientPhone: "(11) 98888-7777",
    notes: "Alergia a acetona",
    createdAtValue: "SERVER_TS",
    updatedAtValue: "SERVER_TS"
  });

  assert.equal(payload.slug, "studio-marqei");
  assert.equal(payload.ownerUid, "uid_123");
  assert.equal(payload.clientName, "Julia Lima");
  assert.equal(payload.serviceId, "s1,s2");
  assert.equal(payload.serviceName, "Manicure + Pedicure");
  assert.equal(payload.servicePrice, 110);
  assert.equal(payload.durationMinutes, 90);
  assert.equal(payload.services.length, 2);
  assert.equal(payload.professionalId, "p1");
  assert.equal(payload.professionalName, "Camila");
  assert.equal(payload.status, "pendente");
  assert.equal(payload.source, "web_link");
});

test("Service catalog cards use 4:3 photo framing and start-aligned grid rows", () => {
  assert.ok(/\.services-grid\s*\{[^}]*align-items:\s*start\s*;/s.test(htmlContent), "services-grid must align-items: start so photo-less cards don't stretch with blank space");
  assert.ok(/\.catalog-media\s*\{[^}]*aspect-ratio:\s*4\s*\/\s*3\s*;/s.test(htmlContent), "catalog-media must use 4/3 aspect-ratio instead of fixed 148px cropping");
  assert.equal(/\.catalog-media\s*\{[^}]*height:\s*148px/s.test(htmlContent), false, "catalog-media must not hardcode 148px height");
});

test("reconcileLocalOptimisticBusy keeps new holds temporarily, marks seenOnServer, and frees cancelled slots", () => {
  const t0 = 1_700_000_000_000;
  let optimistic = [
    { date: "2026-12-21", startTime: "9:00", durationMinutes: 60, professionalId: "p1", seenOnServer: false, createdAtMs: t0 }
  ];

  // 1. Immediately after submit (not in server busySlots yet), hold remains active
  optimistic = core.reconcileLocalOptimisticBusy(optimistic, [], t0 + 10_000);
  assert.equal(optimistic.length, 1);
  assert.equal(optimistic[0].seenOnServer, false);

  // 2. Server mirror picks up pending/approved booking ("09:00") -> seenOnServer becomes true
  optimistic = core.reconcileLocalOptimisticBusy(
    optimistic,
    [{ date: "2026-12-21", startTime: "09:00", durationMinutes: 60, professionalId: "p1" }],
    t0 + 20_000
  );
  assert.equal(optimistic.length, 1);
  assert.equal(optimistic[0].seenOnServer, true);

  // 3. Owner cancels the approved appointment -> server removes 09:00 from busySlots -> optimistic entry MUST clear!
  optimistic = core.reconcileLocalOptimisticBusy(optimistic, [], t0 + 30_000);
  assert.equal(optimistic.length, 0);

  // 4. Unseen stale local entries older than 5 min expire cleanly
  const stale = [{ date: "2026-12-21", startTime: "15:00", durationMinutes: 30, professionalId: "", seenOnServer: false, createdAtMs: t0 }];
  assert.equal(core.reconcileLocalOptimisticBusy(stale, [], t0 + 6 * 60 * 1000).length, 0);
});

test("withTimeout resolves fast promises and rejects stalled promises cleanly", async () => {
  const fastResult = await core.withTimeout(Promise.resolve("ok"), 100, "Tempo limite excedido");
  assert.equal(fastResult, "ok");

  await assert.rejects(
    () => core.withTimeout(new Promise(() => {}), 25, "Tempo limite excedido ao enviar solicitação."),
    (err) => Boolean(err && err.name === "Error" && err.message === "Tempo limite excedido ao enviar solicitação.")
  );
});

test("Payload builder normalizes extra whitespace in clientName and clientPhone", () => {
  const payload = core.buildBookingRequestPayload({
    slug: "studio-marqei",
    profile: { ownerUid: "uid_123" },
    selectedServices: [{ id: "s1", name: "Corte", price: 50, durationMinutes: 30 }],
    selectedProfessional: null,
    selectedDate: "2026-12-21",
    selectedTime: "14:00",
    clientName: "  João   Pedro\nSilva  ",
    clientPhone: " (31)  99988 - 7766 ",
    notes: "",
    createdAtValue: "SERVER_TS",
    updatedAtValue: "SERVER_TS"
  });
  assert.equal(payload.clientName, "João Pedro Silva");
  assert.equal(payload.clientPhone, "(31) 99988 - 7766");
});

test("Firestore resiliency audit: auto-detect long polling, fetch streams disabled, submission & load timeout guards", () => {
  const scriptBlock = htmlContent.slice(htmlContent.indexOf("<script type=\"module\">"));
  assert.ok(scriptBlock.includes("initializeFirestore("), "Must initialize Firestore with explicit transport options");
  assert.ok(scriptBlock.includes("experimentalAutoDetectLongPolling: true"), "Must enable experimentalAutoDetectLongPolling for mobile browsers");
  assert.ok(scriptBlock.includes("useFetchStreams: false"), "Must set useFetchStreams: false to avoid hanging streams");
  assert.ok(scriptBlock.includes("isSubmittingBooking"), "Must lock double submissions and snapshot re-renders during submit");
  assert.ok(scriptBlock.includes("withTimeout("), "Must bound server validation and booking write promises with timeouts");
  assert.ok(scriptBlock.includes("initialLoadTimer"), "Must bound initial profile load with retryable timeout fallback");
});

test("Per-weekday operating hours (dayHours): Sunday 08:00-14:00, Mon-Fri 08:00-20:00, Saturday closed", () => {
  const profile = {
    ownerUid: "owner_1",
    workingDays: [1, 2, 3, 4, 5, 7],
    startHour: "08:00",
    endHour: "20:00",
    dayHours: {
      "1": { startHour: "08:00", endHour: "20:00" },
      "2": { startHour: "08:00", endHour: "20:00" },
      "3": { startHour: "08:00", endHour: "20:00" },
      "4": { startHour: "08:00", endHour: "20:00" },
      "5": { startHour: "08:00", endHour: "20:00" },
      "7": { startHour: "08:00", endHour: "14:00" }
    },
    slotStepMinutes: 60,
    minAdvanceHours: 0,
    maxDaysAhead: 30,
    professionals: [],
    busySlots: []
  };

  // 2026-12-20 is Sunday (ISO weekday 7) -> stops at 14:00 (last 60-min slot at 13:00)
  const sundayMorning = new Date(2026, 11, 20, 6, 0, 0).getTime();
  const sundaySlots = core.computeSlotStatesForDate(profile, 60, null, "2026-12-20", [], sundayMorning);
  assert.equal(sundaySlots[0].time, "08:00");
  assert.equal(sundaySlots[sundaySlots.length - 1].time, "13:00");
  assert.equal(sundaySlots.some((s) => s.time === "14:00"), false);

  // 2026-12-21 is Monday (ISO weekday 1) -> goes up to 20:00 (last 60-min slot at 19:00)
  const mondayMorning = new Date(2026, 11, 21, 6, 0, 0).getTime();
  const mondaySlots = core.computeSlotStatesForDate(profile, 60, null, "2026-12-21", [], mondayMorning);
  assert.equal(mondaySlots[0].time, "08:00");
  assert.equal(mondaySlots[mondaySlots.length - 1].time, "19:00");

  // 2026-12-19 is Saturday (ISO weekday 6) -> closed
  assert.equal(core.computeSlotStatesForDate(profile, 60, null, "2026-12-19", [], sundayMorning).length, 0);

  const summary = core.formatWorkingSchedule(profile.workingDays, profile.startHour, profile.endHour, profile.dayHours);
  assert.equal(summary, "Seg–Sex 08:00–20:00 · Dom 08:00–14:00");

  const plain = (v) => JSON.parse(JSON.stringify(v));
  const rows = plain(core.getWeeklyHoursRows(profile.workingDays, profile.startHour, profile.endHour, profile.dayHours, 2));
  assert.equal(rows.length, 7);
  assert.equal(rows[0].label, "Domingo");
  assert.equal(rows[0].rangeText, "08:00 – 14:00");
  assert.equal(rows[2].label, "Terça");
  assert.equal(rows[2].isToday, true);
  assert.equal(rows[6].label, "Sábado");
  assert.equal(rows[6].isClosed, true);
  assert.equal(rows[6].rangeText, "Fechado");
});

test("Unavailable & permission-denied states allow user retry when link is still propagating", () => {
  const scriptBlock = htmlContent.slice(htmlContent.indexOf("<script type=\"module\">"));
  assert.ok(scriptBlock.includes('err.code === "permission-denied"'), "Must handle permission-denied separately from offline errors");
  assert.ok(/if\s*\(!snap\.exists\(\)\)\s*\{\s*showUnavailable\([^)]*true\s*\)/s.test(scriptBlock), "Missing snapshot must render retry action");
});

test("getConfirmationCopy adapts review & confirmation messages based on autoConfirmOnlineBooking", () => {
  const manual = core.getConfirmationCopy({ ownerUid: "u1", autoConfirmOnlineBooking: false });
  assert.equal(manual.isAutoConfirm, false);
  assert.equal(manual.submitLabel, "Confirmar agendamento →");
  assert.equal(manual.successTitle, "Agendamento enviado!");
  assert.ok(manual.successSubtitle.includes("aguarda confirmação"));

  const auto = core.getConfirmationCopy({ ownerUid: "u1", autoConfirmOnlineBooking: true });
  assert.equal(auto.isAutoConfirm, true);
  assert.equal(auto.submitLabel, "Agendar e confirmar →");
  assert.equal(auto.successTitle, "Horário confirmado!");
  assert.ok(auto.successSubtitle.includes("confirmado automaticamente na agenda"));
});

test("resolveAutoConfirmApiOutcome handles confirmed, 409 conflict, and graceful pending fallback", () => {
  const confirmed = core.resolveAutoConfirmApiOutcome(200, { ok: true, status: "confirmed" });
  assert.equal(confirmed.outcome, "confirmed");
  assert.equal(confirmed.copy.successTitle, "Horário confirmado!");

  const conflict = core.resolveAutoConfirmApiOutcome(409, {
    ok: false,
    status: "rejected_conflict",
    message: "Horário ocupado às 14:00"
  });
  assert.equal(conflict.outcome, "conflict");
  assert.equal(conflict.message, "Horário ocupado às 14:00");

  const fallback503 = core.resolveAutoConfirmApiOutcome(503, { ok: false, status: "server_not_configured" });
  assert.equal(fallback503.outcome, "pending_fallback");
  assert.equal(fallback503.copy.successTitle, "Agendamento enviado!");

  const scriptBlock = htmlContent.slice(htmlContent.indexOf("<script type=\"module\">"));
  assert.ok(scriptBlock.includes('fetch("/api/auto-confirm"'), "Booking page must call /api/auto-confirm when autoConfirm is active");
});

test("Product catalog helpers filter active retail stock, group categories, and sum cart totals", () => {
  const profile = {
    products: [
      { id: "p1", name: "Óleo de Cutícula", price: 32.5, qty: 4, category: "Cuidados" },
      { id: "p2", name: "Sérum Finalizador", price: 65, qty: 2, category: "Cabelo" },
      { id: "p3", name: "Item Sem Estoque", price: 40, qty: 0, category: "Cuidados" },
      { id: "p4", name: "Brinde Sem Preço", price: 0, qty: 10, category: "Cuidados" },
      { id: "", name: "Sem ID", price: 20, qty: 3 }
    ]
  };

  const online = core.getOnlineProducts(profile);
  assert.equal(online.length, 2);
  assert.deepEqual(Array.from(online, (p) => p.id), ["p1", "p2"]);

  const plain = (v) => JSON.parse(JSON.stringify(v));
  assert.deepEqual(plain(core.getProductCategories(online)), ["Cuidados", "Cabelo"]);
  const grouped = core.groupProductsByCategory(online, "Cuidados");
  assert.equal(grouped.length, 1);
  assert.equal(grouped[0].items.length, 1);
  assert.equal(grouped[0].items[0].id, "p1");

  const totals = core.getProductCartTotals([
    { productId: "p1", name: "Óleo de Cutícula", unitPrice: 32.5, qty: 2 },
    { productId: "p2", name: "Sérum Finalizador", unitPrice: 65, qty: 1 }
  ]);
  assert.equal(totals.itemCount, 2);
  assert.equal(totals.totalUnits, 3);
  assert.equal(totals.totalPrice, 130);
});

test("Standalone product_order skips professional and datetime steps, builds valid payload, and handles stock conflicts", () => {
  const plain = (v) => JSON.parse(JSON.stringify(v));
  const twoProfs = { professionals: [{ id: "p1", name: "Ana" }, { id: "p2", name: "Bia" }] };

  // Product-only order: skips both professional AND datetime steps
  const productOnlySteps = core.getBookingStepSequence(
    twoProfs,
    [],
    [{ productId: "prod_1", name: "Óleo de Cutícula", unitPrice: 32.5, qty: 2 }]
  );
  assert.deepEqual(plain(Array.from(productOnlySteps, (s) => s.key)), ["services", "details", "review"]);

  // Hybrid service + product still collects professional + datetime
  const hybridSteps = core.getBookingStepSequence(
    twoProfs,
    [{ id: "s1", name: "Manicure", price: 50, durationMinutes: 45 }],
    [{ productId: "prod_1", name: "Óleo de Cutícula", unitPrice: 32.5, qty: 1 }]
  );
  assert.deepEqual(
    plain(Array.from(hybridSteps, (s) => s.key)),
    ["services", "professional", "datetime", "details", "review"]
  );

  // Standalone product_order payload matches firestore.rules (omits services array, empty date/time)
  const standalonePayload = core.buildBookingRequestPayload({
    slug: "studio-marqei",
    profile: { ownerUid: "uid_123" },
    selectedServices: [],
    selectedProducts: [{ productId: "prod_1", name: "Óleo de Cutícula", unitPrice: 32.5, qty: 2 }],
    selectedProfessional: { id: "p1", name: "Ana" },
    selectedDate: "2026-12-21",
    selectedTime: "14:00",
    clientName: "Carla Mendes",
    clientPhone: "(11) 98888-7777",
    notes: "Retiro amanhã",
    createdAtValue: "SERVER_TS",
    updatedAtValue: "SERVER_TS"
  });
  assert.equal(standalonePayload.requestType, "product_order");
  assert.equal("services" in standalonePayload, false);
  assert.equal("professionalId" in standalonePayload, false);
  assert.equal(standalonePayload.date, "");
  assert.equal(standalonePayload.time, "");
  assert.equal(standalonePayload.durationMinutes, 0);
  assert.equal(standalonePayload.products.length, 1);
  assert.equal(standalonePayload.productsTotal, 65);

  // Hybrid payload includes both services and products
  const hybridPayload = core.buildBookingRequestPayload({
    slug: "studio-marqei",
    profile: { ownerUid: "uid_123" },
    selectedServices: [{ id: "s1", name: "Manicure", price: 50, durationMinutes: 45 }],
    selectedProducts: [{ productId: "prod_1", name: "Óleo de Cutícula", unitPrice: 32.5, qty: 1 }],
    selectedProfessional: { id: "p1", name: "Ana" },
    selectedDate: "2026-12-21",
    selectedTime: "14:00",
    clientName: "Carla Mendes",
    clientPhone: "(11) 98888-7777",
    notes: "",
    createdAtValue: "SERVER_TS",
    updatedAtValue: "SERVER_TS"
  });
  assert.equal(hybridPayload.requestType, "service_booking");
  assert.equal(hybridPayload.services.length, 1);
  assert.equal(hybridPayload.products.length, 1);
  assert.equal(hybridPayload.productsTotal, 32.5);

  // Product-order confirmation copy and stock_conflict API outcome
  const manualCopy = core.getConfirmationCopy({ autoConfirmOnlineBooking: false }, true);
  assert.equal(manualCopy.isProductOrder, true);
  assert.equal(manualCopy.successTitle, "Pedido enviado!");
  const autoCopy = core.getConfirmationCopy({ autoConfirmOnlineBooking: true }, true);
  assert.equal(autoCopy.successTitle, "Pedido confirmado!");

  const stockConflict = core.resolveAutoConfirmApiOutcome(409, {
    ok: false,
    status: "rejected_stock",
    message: "Estoque insuficiente para Óleo de Cutícula"
  }, true);
  assert.equal(stockConflict.outcome, "stock_conflict");
  assert.equal(stockConflict.message, "Estoque insuficiente para Óleo de Cutícula");
});

test("Promo pricing supports Firestore published fields and raw fields, ignores invalid promo, and updates totals", () => {
  const publishedPromoSvc = {
    id: "s1",
    name: "Progressiva",
    price: 120,
    promoEnabled: true,
    promoPrice: 120,
    originalPrice: 180,
    durationMinutes: 90
  };
  assert.equal(core.hasItemActivePromo(publishedPromoSvc), true);
  assert.equal(core.getItemRegularPrice(publishedPromoSvc), 180);
  assert.equal(core.getItemEffectivePrice(publishedPromoSvc), 120);

  const rawPromoProd = {
    id: "p1",
    name: "Sérum Capilar",
    price: 90,
    promoEnabled: true,
    promoPrice: 65,
    qty: 5
  };
  assert.equal(core.hasItemActivePromo(rawPromoProd), true);
  assert.equal(core.getItemRegularPrice(rawPromoProd), 90);
  assert.equal(core.getItemEffectivePrice(rawPromoProd), 65);

  const invalidPromo = { id: "s2", name: "Corte", price: 60, promoEnabled: true, promoPrice: 75, durationMinutes: 30 };
  assert.equal(core.hasItemActivePromo(invalidPromo), false);
  assert.equal(core.getItemEffectivePrice(invalidPromo), 60);

  const disabledPromo = { id: "s3", name: "Escova", price: 50, promoEnabled: false, promoPrice: 30, durationMinutes: 30 };
  assert.equal(core.hasItemActivePromo(disabledPromo), false);
  assert.equal(core.getItemEffectivePrice(disabledPromo), 50);

  const svcTotals = core.getServiceTotals([publishedPromoSvc, invalidPromo]);
  assert.equal(svcTotals.totalPrice, 180);

  const onlineProducts = core.getOnlineProducts({ products: [rawPromoProd] });
  assert.equal(onlineProducts.length, 1);
  const cartTotals = core.getProductCartTotals([
    { productId: "p1", name: rawPromoProd.name, unitPrice: core.getItemEffectivePrice(rawPromoProd), qty: 2 }
  ]);
  assert.equal(cartTotals.totalPrice, 130);
});

test("Advance PIX deposit calculates fixed and percent across services and products, caps at grandTotal, and respects pixEnabled", () => {
  const svcPercent = {
    id: "s1",
    name: "Combo Unhas",
    price: 80,
    promoEnabled: true,
    promoPrice: 80,
    originalPrice: 100,
    durationMinutes: 60,
    advanceEnabled: true,
    advanceType: "percent",
    advanceValue: 30
  };
  const prodFixed = {
    id: "p1",
    name: "Kit Cutícula",
    price: 40,
    qty: 3,
    advanceEnabled: true,
    advanceType: "fixed",
    advanceValue: 15
  };

  assert.equal(core.computeItemDeposit(svcPercent), 24);
  assert.equal(core.computeItemDeposit(prodFixed), 15);
  assert.ok(core.formatItemAdvanceTag(svcPercent).includes("30%"));

  const manualProfile = {
    ownerUid: "u1",
    pixEnabled: true,
    pixMode: "manual",
    pixKey: "contato@studio.com.br",
    products: [prodFixed]
  };
  const summary = core.computeOrderAdvanceSummary(
    manualProfile,
    [svcPercent],
    [{ productId: "p1", name: "Kit Cutícula", unitPrice: 40, qty: 2 }]
  );
  // 24 (service) + 15*2 (2 products) = 54 out of 160 total
  assert.equal(summary.pixEnabled, true);
  assert.equal(summary.pixMode, "manual");
  assert.equal(summary.grandTotal, 160);
  assert.equal(summary.advanceAmount, 54);
  assert.equal(summary.remainingAmount, 106);

  // Capped at grandTotal when fixed deposit exceeds price
  const overCapSvc = { id: "s2", name: "Sobrancelha", price: 35, durationMinutes: 20, advanceEnabled: true, advanceType: "fixed", advanceValue: 80 };
  const capSummary = core.computeOrderAdvanceSummary(manualProfile, [overCapSvc], []);
  assert.equal(capSummary.advanceAmount, 35);
  assert.equal(capSummary.remainingAmount, 0);

  // Disabled when pixEnabled is false or pixKey empty in manual mode
  assert.equal(core.computeOrderAdvanceSummary({ ...manualProfile, pixEnabled: false }, [svcPercent], []).advanceAmount, 0);
  assert.equal(core.computeOrderAdvanceSummary({ ...manualProfile, pixKey: "   " }, [svcPercent], []).advanceAmount, 0);

  // Mercado Pago mode active only when pixAutoEnabled is true
  const mpProfile = { ownerUid: "u1", pixEnabled: true, pixMode: "mercadopago", pixAutoEnabled: true, products: [prodFixed] };
  assert.equal(core.resolveProfilePixMode(mpProfile), "mercadopago");
  assert.equal(core.computeOrderAdvanceSummary(mpProfile, [svcPercent], []).pixMode, "mercadopago");
  assert.equal(core.isProfilePixEnabled({ pixEnabled: true, pixMode: "mercadopago", pixAutoEnabled: false, pixKey: "" }), false);
});

test("buildBookingRequestPayload attaches advanceAmount, pixMode, and pixStatus only when deposit > 0", () => {
  const manualProfile = {
    ownerUid: "uid_pix",
    pixEnabled: true,
    pixMode: "manual",
    pixKey: "11999887766",
    autoConfirmOnlineBooking: true,
    products: [{ id: "p1", name: "Creme", price: 50, qty: 4, advanceEnabled: true, advanceType: "percent", advanceValue: 50 }]
  };

  const svcWithDeposit = {
    id: "s1",
    name: "Design",
    price: 70,
    promoEnabled: true,
    promoPrice: 50,
    originalPrice: 70,
    durationMinutes: 40,
    advanceEnabled: true,
    advanceType: "fixed",
    advanceValue: 20
  };

  const svcBooking = core.buildBookingRequestPayload({
    slug: "studio-pix",
    profile: manualProfile,
    selectedServices: [svcWithDeposit],
    selectedProfessional: null,
    selectedDate: "2026-12-22",
    selectedTime: "10:00",
    clientName: "Mariana",
    clientPhone: "(11) 99988-7766",
    notes: "",
    createdAtValue: "SERVER_TS",
    updatedAtValue: "SERVER_TS"
  });
  assert.equal(svcBooking.servicePrice, 50);
  assert.equal(svcBooking.advanceAmount, 20);
  assert.equal(svcBooking.pixMode, "manual");
  assert.equal(svcBooking.pixStatus, "awaiting_payment");

  const prodOrder = core.buildBookingRequestPayload({
    slug: "studio-pix",
    profile: manualProfile,
    selectedServices: [],
    selectedProducts: [{ productId: "p1", name: "Creme", unitPrice: 50, qty: 1 }],
    clientName: "Mariana",
    clientPhone: "(11) 99988-7766",
    notes: "",
    createdAtValue: "SERVER_TS",
    updatedAtValue: "SERVER_TS"
  });
  assert.equal(prodOrder.requestType, "product_order");
  assert.equal(prodOrder.advanceAmount, 25);
  assert.equal(prodOrder.pixStatus, "awaiting_payment");

  // Confirmation copy forces requiresAdvancePix & does not claim autoConfirm before payment
  const advSummary = core.computeOrderAdvanceSummary(manualProfile, [svcWithDeposit], []);
  const copyWithAdv = core.getConfirmationCopy(manualProfile, false, advSummary);
  assert.equal(copyWithAdv.requiresAdvancePix, true);
  assert.equal(copyWithAdv.isAutoConfirm, false);

  // Without deposit fields stay omitted
  const noDepBooking = core.buildBookingRequestPayload({
    slug: "studio-pix",
    profile: manualProfile,
    selectedServices: [{ id: "s2", name: "Corte", price: 60, durationMinutes: 30, advanceEnabled: false }],
    selectedDate: "2026-12-22",
    selectedTime: "11:00",
    clientName: "Mariana",
    clientPhone: "(11) 99988-7766",
    createdAtValue: "SERVER_TS",
    updatedAtValue: "SERVER_TS"
  });
  assert.equal("advanceAmount" in noDepBooking, false);
  assert.equal("pixStatus" in noDepBooking, false);
});

test("generatePixBrCode and encodeQrMatrix generate valid EMVCo PIX BR Code and intact QR finder patterns", () => {
  const brCode = core.generatePixBrCode({
    pixKey: "contato@studiomarqei.com.br",
    merchantName: "Studio Marqei Beleza",
    merchantCity: "São Paulo",
    amount: 45.5,
    txId: "REQ123"
  });
  assert.ok(brCode.startsWith("000201"), "BR Code must start with payload format indicator");
  assert.ok(brCode.includes("br.gov.bcb.pix"), "BR Code must identify Brazilian PIX GUI");
  assert.ok(brCode.includes("540545.50"), "BR Code must encode formatted BRL amount");
  assert.match(brCode, /6304[0-9A-F]{4}$/, "BR Code must end with CRC16 checksum");

  const checkFinder = (qr) => {
    const n = qr.size;
    const mat = qr.modules;
    assert.equal(mat.length, n);
    for (const [r0, c0] of [[0, 0], [0, n - 7], [n - 7, 0]]) {
      for (let dr = 0; dr < 7; dr++) {
        for (let dc = 0; dc < 7; dc++) {
          const expected = (dr === 0 || dr === 6 || dc === 0 || dc === 6 || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4)) ? 1 : 0;
          assert.equal(mat[r0 + dr][c0 + dc], expected, `Finder mismatch at (${r0 + dr},${c0 + dc})`);
        }
      }
    }
  };

  const checkFormatAndDarkModule = (qr) => {
    const n = qr.size;
    const mat = qr.modules;
    const expectedFormat = core.qrFormatBits(qr.mask);
    assert.equal(mat[n - 8][8], 1, "Mandatory dark module (size-8, 8) must always be 1");
    const tl = [];
    for (let i = 0; i <= 5; i++) tl.push(mat[8][i]);
    tl.push(mat[8][7], mat[8][8], mat[7][8]);
    for (let i = 9; i < 15; i++) tl.push(mat[14 - i][8]);
    const copy2 = [];
    for (let i = 0; i < 7; i++) copy2.push(mat[n - 1 - i][8]);
    for (let i = 7; i < 15; i++) copy2.push(mat[8][n - 15 + i]);
    const expectedStr = expectedFormat.toString(2).padStart(15, "0");
    assert.equal(tl.join(""), expectedStr, "Top-left format info mismatch");
    assert.equal(copy2.join(""), expectedStr, "Bottom-left/top-right format info mismatch");
  };

  const qrShort = core.encodeQrMatrix(brCode);
  assert.ok(qrShort && qrShort.size >= 21);
  assert.equal(qrShort.modules.length, qrShort.modules[0].length);
  checkFinder(qrShort);
  checkFormatAndDarkModule(qrShort);

  const longMpPayload = "00020101021226890014br.gov.bcb.pix2567pix-qr.mercadopago.com/instore/o/v2/abcdef0123456789abcdef0123456789520400005303986540550.005802BR5915STUDIO MARQEI6009SAO PAULO62070503***6304ABCD";
  const qrLong = core.encodeQrMatrix(longMpPayload);
  assert.ok(qrLong && qrLong.size >= 45);
  assert.equal(qrLong.modules.length, qrLong.modules[0].length);
  checkFinder(qrLong);
  checkFormatAndDarkModule(qrLong);

  // Verify BCB PIX key normalization for CPF, CNPJ, phone, email, and random key
  assert.equal(core.normalizePixKey("123.456.789-01", "cpf"), "12345678901");
  assert.equal(core.normalizePixKey("12.345.678/0001-90", "cnpj"), "12345678000190");
  assert.equal(core.normalizePixKey("(11) 99988-7766", "telefone"), "+5511999887766");
  assert.equal(core.normalizePixKey("Contato@Studio.COM", "email"), "contato@studio.com");
  assert.equal(
    core.normalizePixKey("123E4567-E89B-12D3-A456-426614174000", "aleatoria"),
    "123e4567-e89b-12d3-a456-426614174000"
  );
  const cpfBr = core.generatePixBrCode({
    pixKey: "123.456.789-01",
    pixKeyType: "cpf",
    merchantName: "Conta 2",
    merchantCity: "SAO PAULO",
    amount: 5,
    txId: "REQ123"
  });
  assert.ok(cpfBr.includes("011112345678901"), "Formatted CPF must be encoded as 11 digits");
  const qrCpf = core.encodeQrMatrix(cpfBr);
  checkFinder(qrCpf);
  checkFormatAndDarkModule(qrCpf);
});

