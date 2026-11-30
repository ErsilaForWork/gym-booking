import { createHash } from "node:crypto";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";

const apiBaseUrl = new URL(process.env.DEMO_API_URL || "http://localhost:8080");
const seedDate = new Date().toISOString().slice(0, 10);
const trainerPlans = [
  { name: "Assessment demo: 4 sessions", price: 6000, sessionCount: 4, validityDays: 30 },
  { name: "Assessment demo: 8 sessions", price: 10000, sessionCount: 8, validityDays: 45 },
];
const purchasedPlanName = "Assessment demo: 8 sessions";
const walletTopUpAmount = 15000;

export function deterministicUuid(name) {
  const namespace = Buffer.from("6ba7b8109dad11d180b400c04fd430c8", "hex");
  const bytes = createHash("sha1")
    .update(namespace)
    .update(name)
    .digest()
    .subarray(0, 16);
  bytes[6] = (bytes[6] & 0x0f) | 0x50;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = bytes.toString("hex");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

export function demoTrainingTitle(date) {
  return `Assessment demo session ${date}`;
}

class ApiError extends Error {
  constructor(method, path, status) {
    super(`${method} ${path} failed with HTTP ${status}.`);
    this.status = status;
  }
}

async function request(path, { method = "GET", body, cookie } = {}) {
  const headers = new Headers({ Accept: "application/json" });
  if (body !== undefined) {
    headers.set("Content-Type", "application/json");
  }
  if (cookie) {
    headers.set("Cookie", cookie);
  }

  const response = await fetch(new URL(path, apiBaseUrl), {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch (cause) {
      throw new Error(`The API returned invalid JSON for ${method} ${path}.`, { cause });
    }
  }
  if (!response.ok) {
    throw new ApiError(method, path, response.status);
  }

  const cookies = typeof response.headers.getSetCookie === "function"
    ? response.headers.getSetCookie()
    : [response.headers.get("set-cookie")].filter(Boolean);
  const sessionCookie = cookies
    .map((value) => value.split(";", 1)[0])
    .find((value) => value.startsWith("jwt_token="));
  return { data, sessionCookie };
}

function accountFromEnvironment(role) {
  const prefix = role === "TRAINER" ? "DEMO_TRAINER" : "DEMO_STUDENT";
  const email = process.env[`${prefix}_EMAIL`];
  const password = process.env[`${prefix}_PASSWORD`];
  if (!email || !password) {
    throw new Error(`Set ${prefix}_EMAIL and ${prefix}_PASSWORD in your local environment.`);
  }
  return { role, email, password };
}

function registrationPayload(account) {
  const username = account.email.split("@")[0].replace(/[^A-Za-z0-9_]/g, "_").slice(0, 70);
  const roleLabel = account.role === "TRAINER" ? "Trainer" : "Student";
  return {
    email: account.email,
    password: account.password,
    firstName: "Demo",
    lastName: roleLabel,
    nickName: `demo_${account.role.toLowerCase()}_${username}`,
    role: account.role,
  };
}

async function login(account) {
  const result = await request("/api/v1/auth/login", {
    method: "POST",
    body: { email: account.email, password: account.password },
  });
  if (!result.sessionCookie) {
    throw new Error(`Login for ${account.email} succeeded without the expected JWT cookie.`);
  }
  if (result.data.role !== account.role) {
    throw new Error(`The configured account ${account.email} does not have role ${account.role}.`);
  }
  return { user: result.data, cookie: result.sessionCookie };
}

async function ensureAccounts() {
  const accounts = [
    accountFromEnvironment("TRAINER"),
    accountFromEnvironment("STUDENT"),
  ];
  const sessions = {};
  const pendingVerification = [];

  for (const account of accounts) {
    try {
      sessions[account.role] = await login(account);
      continue;
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) {
        throw error;
      }
    }

    try {
      await request("/api/v1/auth/register", {
        method: "POST",
        body: registrationPayload(account),
      });
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 409) {
        throw error;
      }
    }
    pendingVerification.push(account.email);
  }

  if (pendingVerification.length > 0) {
    throw new Error(
      `No authenticated session for: ${pendingVerification.join(", ")}. Verify these fictional accounts in local Mailpit, confirm the local passwords match, then rerun the seed script.`,
    );
  }
  return sessions;
}

async function pageItems(path, cookie) {
  const { data } = await request(path, { cookie });
  if (!data || !Array.isArray(data.items)) {
    throw new Error(`The API returned an unexpected page response for ${path}.`);
  }
  return data.items;
}

async function ensureTraining(trainer) {
  const title = demoTrainingTitle(seedDate);
  const existing = (await pageItems(
    "/api/v1/trainings/my-published?size=100&lang=en",
    trainer.cookie,
  )).find((training) => training.title === title);
  if (existing) {
    if (existing.status !== "OPEN" || Date.parse(existing.startTime) <= Date.now()) {
      throw new Error(`The demo training for ${seedDate} already exists but is no longer bookable.`);
    }
    return existing;
  }

  const start = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
  const end = new Date(start.getTime() + 60 * 60 * 1000);
  const localized = (ru, kk, en) => ({ ru, kk, en });
  const { data } = await request("/api/v1/trainings", {
    method: "POST",
    cookie: trainer.cookie,
    body: {
      title: localized(
        `Демо-тренировка ${seedDate}`,
        `Демо жаттығу ${seedDate}`,
        title,
      ),
      description: localized(
        "Вымышленная демонстрационная тренировка.",
        "Ойдан шығарылған демонстрациялық жаттығу.",
        "Fictional demonstration training.",
      ),
      location: localized("Демо-зал", "Демо залы", "Demo studio"),
      startTime: start.toISOString(),
      endTime: end.toISOString(),
      maxCapacity: 8,
      price: 4000,
      rewardsEnabled: true,
    },
  });
  return data;
}

async function ensurePlans(trainer) {
  const existingPlans = await pageItems("/api/v1/subscription-plans/my?size=100", trainer.cookie);
  const plans = [];
  for (const definition of trainerPlans) {
    const existing = existingPlans.find((plan) =>
      plan.name === definition.name && plan.active);
    if (existing) {
      plans.push(existing);
      continue;
    }
    const { data } = await request("/api/v1/subscription-plans", {
      method: "POST",
      cookie: trainer.cookie,
      body: {
        ...definition,
        description: "Fictional local assessment demonstration plan.",
      },
    });
    plans.push(data);
  }
  return plans;
}

async function findActiveSubscription(student, trainerId) {
  const subscriptions = await pageItems("/api/v1/subscriptions/my?size=100", student.cookie);
  return subscriptions.find((subscription) =>
    subscription.trainerId === trainerId
      && subscription.status === "ACTIVE"
      && subscription.remainingSessions > 0
      && Date.parse(subscription.expiresAt) > Date.now());
}

async function ensureWalletFunds(student) {
  const { data: current } = await request("/api/v1/wallet/my", { cookie: student.cookie });
  if (Number(current.balance) >= trainerPlans.find((plan) => plan.name === purchasedPlanName).price) {
    return;
  }
  await request("/api/v1/wallet/my/top-ups", {
    method: "POST",
    cookie: student.cookie,
    body: {
      amount: walletTopUpAmount,
      requestId: deterministicUuid(`gym-booking-assessment:${seedDate}:${student.user.email}:wallet`),
    },
  });
  const { data: updated } = await request("/api/v1/wallet/my", { cookie: student.cookie });
  if (Number(updated.balance) < trainerPlans.find((plan) => plan.name === purchasedPlanName).price) {
    throw new Error("The demo wallet balance is still below the subscription price after the idempotent top-up.");
  }
}

async function ensureSubscription(student, trainer, plan) {
  const existing = await findActiveSubscription(student, trainer.user.id);
  if (existing) {
    return existing;
  }
  await ensureWalletFunds(student);
  const { data } = await request("/api/v1/subscriptions/purchase", {
    method: "POST",
    cookie: student.cookie,
    body: {
      planId: plan.id,
      requestId: deterministicUuid(`gym-booking-assessment:${seedDate}:${student.user.email}:subscription`),
    },
  });
  return data;
}

async function ensureBooking(student, training, subscription) {
  const bookings = await pageItems("/api/v1/bookings/my?size=100&lang=en", student.cookie);
  const existing = bookings.find((booking) =>
    booking.trainingId === training.id && booking.status === "CONFIRMED");
  if (existing) {
    return existing;
  }
  const { data } = await request(`/api/v1/trainings/${training.id}/bookings`, {
    method: "POST",
    cookie: student.cookie,
    body: { subscriptionId: subscription.id },
  });
  return data;
}

async function ensureReview(student, trainerId) {
  const path = `/api/v1/trainers/${trainerId}/reviews/my`;
  try {
    const { data } = await request(path, { cookie: student.cookie });
    return data;
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 404) {
      throw error;
    }
  }
  const { data } = await request(`/api/v1/trainers/${trainerId}/reviews`, {
    method: "POST",
    cookie: student.cookie,
    body: {
      rating: 5,
      text: "Fictional assessment demonstration review.",
    },
  });
  return data;
}

async function main() {
  const { TRAINER: trainer, STUDENT: student } = await ensureAccounts();
  const [training, plans] = await Promise.all([
    ensureTraining(trainer),
    ensurePlans(trainer),
  ]);
  const purchasedPlan = plans.find((plan) => plan.name === purchasedPlanName);
  if (!purchasedPlan) {
    throw new Error(`The active demo plan "${purchasedPlanName}" was not found or created.`);
  }
  const subscription = await ensureSubscription(student, trainer, purchasedPlan);
  const [booking, review] = await Promise.all([
    ensureBooking(student, training, subscription),
    ensureReview(student, trainer.user.id),
  ]);

  console.log("Demo data is ready:");
  console.log(`- Trainer user ID: ${trainer.user.id}`);
  console.log(`- Student user ID: ${student.user.id}`);
  console.log(`- Training ID: ${training.id}`);
  console.log(`- Subscription plan IDs: ${plans.map((plan) => plan.id).join(", ")}`);
  console.log(`- Student subscription ID: ${subscription.id}`);
  console.log(`- Booking ID: ${booking.id}`);
  console.log(`- Trainer review ID: ${review.id}`);
  console.log("The administrator is initialized separately from APP_INITIAL_ADMIN_EMAIL/PASSWORD.");
  console.log("Training feedback can be added after the trainer marks attendance PRESENT and completes the session.");
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  main().catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
