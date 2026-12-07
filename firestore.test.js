const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_user_001";
const ADMIN_EMAIL = "hesmarufofficial@gmail.com";
const ALICE_UID = "customer_alice_123";
const BOB_UID = "customer_bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function sampleProductPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    name: "Rong Kart Studio Headphones",
    description: "Wireless ANC headphones with 40-hour battery life.",
    category: "NEW",
    price: 120.0,
    discountPrice: 89.99,
    photos: [
      "https://example.com/photo1.jpg",
      "https://example.com/photo2.jpg",
      "https://example.com/photo3.jpg",
      "https://example.com/photo4.jpg",
    ],
    status: "ACTIVE",
    createdBy: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function sampleOrderPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    userEmail: "alice@example.com",
    customerName: "Alice Rahman",
    customerPhone: "+8801711223344",
    deliveryAddress: "House 14, Road 6, Dhanmondi, Dhaka",
    notes: "Call upon arrival",
    items: [
      {
        productId: "prod_1",
        productName: "Rong Kart Studio Headphones",
        category: "NEW",
        quantity: 2,
        unitPrice: 89.99,
        originalPrice: 120.0,
      },
    ],
    subtotal: 240.0,
    totalDiscount: 60.02,
    totalPrice: 179.98,
    orderChannel: "WHATSAPP",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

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

test("Unauthenticated user is denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("products").where("status", "==", "ACTIVE").get());
  await assertFails(unauthDb.collection("orders").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertFails(unauthDb.collection("settings").doc("store").get());
});

test("Spoofed admin with unverified email cannot write products or read orders", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  await assertFails(
    spoofDb.collection("products").doc("prod_spoof").set(sampleProductPayload({ createdBy: "spoof_uid" }))
  );
  await assertFails(spoofDb.collection("orders").get());
});

test("Admin can create, update, and delete products; non-admin cannot mutate products", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Admin creates valid product (without @DocumentId 'id')
  await assertSucceeds(adminDb.collection("products").doc("prod_1").set(sampleProductPayload()));

  // Non-admin cannot create product
  await assertFails(
    aliceDb.collection("products").doc("prod_2").set(sampleProductPayload({ createdBy: ALICE_UID }))
  );

  // Reject product containing @DocumentId 'id' or ghost field
  await assertFails(
    adminDb.collection("products").doc("prod_bad_id").set(sampleProductPayload({ id: "prod_bad_id" }))
  );
  await assertFails(
    adminDb.collection("products").doc("prod_ghost").set(sampleProductPayload({ isFeatured: true }))
  );

  // Reject invalid discountPrice >= price
  await assertFails(
    adminDb.collection("products").doc("prod_bad_price").set(sampleProductPayload({ discountPrice: 150.0 }))
  );

  // Admin partial update preserves createdAt and updates allowed fields
  await assertSucceeds(
    adminDb.collection("products").doc("prod_1").update({
      name: "Rong Kart Studio Headphones Pro",
      price: 130.0,
      discountPrice: 95.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt tampering
  await assertFails(
    adminDb.collection("products").doc("prod_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Authenticated customer can list ACTIVE products
  await assertSucceeds(aliceDb.collection("products").where("status", "==", "ACTIVE").get());
  // Unfiltered query on products fails for non-admin
  await assertFails(aliceDb.collection("products").get());

  // Non-admin cannot delete; admin can delete
  await assertFails(aliceDb.collection("products").doc("prod_1").delete());
  await assertSucceeds(adminDb.collection("products").doc("prod_1").delete());
});

test("Customer cart is strictly isolated per user and validates referenced product exists", async () => {
  const adminDb = adminContext().firestore();
  await assertSucceeds(adminDb.collection("products").doc("prod_1").set(sampleProductPayload()));

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const cartItem = {
    productId: "prod_1",
    productName: "Rong Kart Studio Headphones",
    category: "NEW",
    unitPrice: 89.99,
    originalPrice: 120.0,
    photo: "https://example.com/photo1.jpg",
    quantity: 2,
    createdAt: now,
    updatedAt: now,
  };

  // Missing product fails exists() check
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("missing_prod").set({
      ...cartItem,
      productId: "missing_prod",
    })
  );

  // Valid cart item create & update for Alice
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("prod_1").set(cartItem)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("prod_1").update({
      quantity: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice can list her own cart; Bob cannot read/write Alice's cart
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cart").doc("prod_1").delete());
});

test("Customer orders isolate PII; Admin can list and update order status", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminContext().firestore();

  // Alice places an order
  await assertSucceeds(
    aliceDb.collection("orders").doc("order_1").set(sampleOrderPayload(ALICE_UID))
  );

  // Alice cannot forge an order as Bob or set initial status to DELIVERED
  await assertFails(
    aliceDb.collection("orders").doc("order_forged").set(sampleOrderPayload(BOB_UID))
  );
  await assertFails(
    aliceDb.collection("orders").doc("order_status_cheat").set(sampleOrderPayload(ALICE_UID, { status: "DELIVERED" }))
  );

  // Alice can query her own orders; unfiltered query fails for Alice; Bob cannot read Alice's order
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("orders").get());
  await assertFails(bobDb.collection("orders").doc("order_1").get());

  // Customer cannot mutate order status
  await assertFails(
    aliceDb.collection("orders").doc("order_1").update({
      status: "CONFIRMED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can list all orders and update order status
  await assertSucceeds(adminDb.collection("orders").get());
  await assertSucceeds(
    adminDb.collection("orders").doc("order_1").update({
      status: "CONFIRMED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Store settings readable by signed-in users, writable only by admin", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    aliceDb.collection("settings").doc("store").set({
      whatsappNumber: "+8801700000000",
      storeName: "Rong Kart",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("settings").doc("store").set({
      whatsappNumber: "+8801700000000",
      storeName: "Rong Kart",
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("settings").doc("store").get());
  await assertFails(aliceDb.collection("settings").get());
});
