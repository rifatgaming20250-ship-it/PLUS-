const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_1";
const BOB_UID = "bob_trader_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated users cannot access any user collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("saved_signals").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("alert_rules").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").get());
});

test("Watchlist CRUD and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("BTCUSDT");

  await assertSucceeds(ref.set({
    symbol: "BTCUSDT",
    displayName: "BTC/USD",
    marketType: "CRYPTO",
    notes: "Watch breakout above resistance",
    pinned: true,
    createdAt: pastDate(10000),
    updatedAt: pastDate(10000),
  }));

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertSucceeds(ref.update({ pinned: false, notes: "Updated level", updatedAt: pastDate(1000) }));

  // Reject ghost field / @DocumentId id leak
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("ETHUSDT").set({
    id: "ETHUSDT",
    symbol: "ETHUSDT",
    displayName: "ETH/USD",
    marketType: "CRYPTO",
    pinned: true,
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  }));

  // Reject cross-user read and write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("BTCUSDT").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("BTCUSDT").delete());

  await assertSucceeds(ref.delete());
});

test("Saved signals CRUD, validation, and terminal CLOSED lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("saved_signals").doc("sig_1");

  await assertSucceeds(ref.set({
    symbol: "EURUSD",
    displayName: "EUR/USD",
    marketType: "FOREX",
    direction: "STRONG_BUY",
    timeframe: "1h",
    entryPrice: 1.0842,
    stopLoss: 1.0801,
    takeProfit1: 1.0904,
    takeProfit2: 1.0945,
    confidence: 86,
    riskReward: 2.5,
    status: "ACTIVE",
    summary: "EMA 9>21>50 alignment with bullish MACD crossover and RSI momentum.",
    createdAt: pastDate(10000),
    updatedAt: pastDate(10000),
  }));

  await assertSucceeds(ref.update({ status: "HIT_TP", updatedAt: pastDate(2000) }));
  await assertSucceeds(ref.update({ status: "CLOSED", updatedAt: pastDate(1500) }));
  // Terminal CLOSED state rejects subsequent status changes
  await assertFails(ref.update({ status: "ACTIVE", updatedAt: pastDate(1000) }));

  // Future timestamp rejected
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("saved_signals").doc("sig_2").set({
    symbol: "BTCUSDT",
    displayName: "BTC/USD",
    marketType: "CRYPTO",
    direction: "BUY",
    timeframe: "4h",
    entryPrice: 95000,
    stopLoss: 93000,
    takeProfit1: 98000,
    takeProfit2: 100000,
    confidence: 80,
    riskReward: 2.5,
    status: "ACTIVE",
    summary: "Future timestamp attack",
    createdAt: new Date(Date.now() + 60000),
    updatedAt: new Date(Date.now() + 60000),
  }));
});

test("Alert rules CRUD and bounds enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("alert_rules").doc("rule_1");

  await assertSucceeds(ref.set({
    symbol: "SOLUSDT",
    displayName: "SOL/USD",
    marketType: "CRYPTO",
    condition: "PRICE_ABOVE",
    targetPrice: 215.5,
    minConfidence: 75,
    enabled: true,
    triggered: false,
    createdAt: pastDate(10000),
    updatedAt: pastDate(10000),
  }));

  await assertSucceeds(ref.update({ enabled: false, triggered: true, updatedAt: pastDate(1000) }));
  await assertFails(ref.update({ minConfidence: 150, updatedAt: pastDate(500) }));
  await assertFails(ref.update({ symbol: "BTCUSDT", updatedAt: pastDate(500) }));
});

test("User preferences CRUD and validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings");

  await assertSucceeds(ref.set({
    darkMode: true,
    pushNotificationsEnabled: true,
    defaultTimeframe: "1h",
    minSignalConfidence: 70,
    autoRefreshSeconds: 30,
    createdAt: pastDate(10000),
    updatedAt: pastDate(10000),
  }));

  await assertSucceeds(ref.update({ darkMode: false, minSignalConfidence: 80, updatedAt: pastDate(1000) }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").get());
  await assertFails(ref.update({ minSignalConfidence: 10, updatedAt: pastDate(500) }));
});
