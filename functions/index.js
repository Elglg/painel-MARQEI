"use strict";

const { initializeApp, getApps } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const logger = require("firebase-functions/logger");

const { DATABASE_ID } = require("./autoConfirmCore");
const { processBookingRequestCreated } = require("./bookingProcessor");

const app = getApps().length > 0 ? getApps()[0] : initializeApp();
const db = getFirestore(app, DATABASE_ID);
const auth = getAuth(app);

const triggerConfig = {
  document: "public_booking/{slug}/requests/{requestId}",
  database: DATABASE_ID,
};
if (process.env.FUNCTION_REGION) {
  triggerConfig.region = process.env.FUNCTION_REGION;
}

exports.autoConfirmOnlineBooking = onDocumentCreated(triggerConfig, async (event) => {
  const { slug, requestId } = event.params || {};
  if (!slug || !requestId) return;

  try {
    const result = await processBookingRequestCreated({
      db,
      slug,
      requestId,
      nowMs: Date.now(),
      serverTimestamp: FieldValue.serverTimestamp(),
      getOwnerEmail: async (uid) => {
        const userRecord = await auth.getUser(uid);
        return userRecord?.email || "";
      },
    });
    logger.info("autoConfirmOnlineBooking processed", { slug, requestId, ...result });
  } catch (err) {
    logger.error("autoConfirmOnlineBooking failed", {
      slug,
      requestId,
      message: err?.message || String(err),
    });
    throw err;
  }
});
