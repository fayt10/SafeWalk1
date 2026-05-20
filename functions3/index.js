const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();
const db = getFirestore();

exports.sendGuardianAlert = onDocumentCreated("alerts/{alertId}", async (event) => {
  const alertData = event.data.data();
  console.log("🔥 Alert received:", alertData);

  const userId = alertData.userId;
  if (!userId) {
    console.error("❌ No userId found in alert");
    return;
  }

  // Fetch guardians of this user
  const guardiansRef = db.collection("guardians").where("userId", "==", userId);
  const guardiansSnap = await guardiansRef.get();

  if (guardiansSnap.empty) {
    console.log("⚠ No guardians found for user:", userId);
    return;
  }

  const tokens = [];
  guardiansSnap.forEach((doc) => {
    const data = doc.data();
    if (data.fcmToken) tokens.push(data.fcmToken);
  });

  if (tokens.length === 0) {
    console.log("⚠ No FCM tokens found for guardians");
    return;
  }

  const message = {
    notification: {
      title: "🚨 SOS Alert",
      body: `Your contact ${userId} triggered an SOS alert.`,
    },
    tokens: tokens,
  };

  try {
    const response = await getMessaging().sendEachForMulticast(message);
    console.log("📨 FCM sent:", response);
  } catch (error) {
    console.error("❌ Error sending FCM:", error);
  }
});
