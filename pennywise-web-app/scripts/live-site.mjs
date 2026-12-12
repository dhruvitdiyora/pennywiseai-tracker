// Runs a command against a really running site, then throws the site away:
//
//   node scripts/live-site.mjs [--build] [--site <dir>] "<command>"
//
// Used by the app's LiveSiteSyncTest (docs/sync-protocol.md, "Checking against a real site"). It starts the
// production build (--build makes it first) on a free port of 127.0.0.1, with an empty database in a
// temporary folder, random secrets and a first account with made-up details, and passes the command
//
//   PENNYWISE_LIVE_SITE, PENNYWISE_LIVE_EMAIL, PENNYWISE_LIVE_PASSWORD
//
// The site, the database and its folder are gone when the command ends; its exit code is this one's.
// --site runs another checkout's build (an older version of the site).
//
// A production site takes only a Postgres address, so PGlite answers on one here: see servePglite.
import { spawn, spawnSync } from "node:child_process";
import { randomBytes } from "node:crypto";
import { cpSync, existsSync, mkdtempSync, rmSync } from "node:fs";
import { createRequire } from "node:module";
import { createServer } from "node:net";
import { tmpdir } from "node:os";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const HOST = "127.0.0.1";
const args = process.argv.slice(2);
const flag = (name) => { const i = args.indexOf(name); if (i >= 0) args.splice(i, 1); return i >= 0; };
const option = (name) => { const i = args.indexOf(name); return i >= 0 ? args.splice(i, 2)[1] : undefined; };
const build = flag("--build");
const site = path.resolve(option("--site") ?? path.join(path.dirname(fileURLToPath(import.meta.url)), ".."));
const command = args.join(" ");
if (!command) {
  console.error('Usage: node scripts/live-site.mjs [--build] [--site <dir>] "<command>"');
  process.exit(2);
}
const next = path.join(site, "node_modules/next/dist/bin/next");
const standalone = path.join(site, ".next/standalone");

/** Listens on a free local port; answers it. */
const listen = (server) => new Promise((resolve, reject) => {
  server.once("error", reject);
  server.listen(0, HOST, () => resolve(server.address().port));
});

async function freePort() {
  const s = createServer();
  const port = await listen(s);
  await new Promise((r) => s.close(r));
  return port;
}

/**
 * Speaks enough of Postgres' wire protocol for the `pg` driver to use [db] (PGlite). PGlite is one session, so a
 * connection has it to itself from a query's first message to the end of its transaction.
 */
function servePglite(db) {
  let turn = Promise.resolve();
  /** Waits for the database; answers the function that gives it back. */
  const take = () => {
    let release;
    const mine = turn;
    turn = new Promise((r) => { release = r; });
    return mine.then(() => release);
  };
  const message = (type, body) => {
    const head = Buffer.alloc(5);
    head.write(type, 0, "latin1");
    head.writeInt32BE(body.length + 4, 1);
    return Buffer.concat([head, body]);
  };
  const READY = message("Z", Buffer.from("I"));
  const parameter = (k, v) => message("S", Buffer.from(`${k}\0${v}\0`));
  const greeting = Buffer.concat([
    message("R", Buffer.alloc(4)), parameter("client_encoding", "UTF8"), parameter("DateStyle", "ISO, MDY"),
    parameter("integer_datetimes", "on"), parameter("standard_conforming_strings", "on"), READY,
  ]);
  const ROLLBACK = message("Q", Buffer.from("ROLLBACK\0"));

  /** Every message type in an answer, and the transaction state its last ReadyForQuery gives. */
  const read = (answer) => {
    let failed = false, state = null;
    for (let i = 0; i + 5 <= answer.length; i += 1 + answer.readInt32BE(i + 1)) {
      const type = String.fromCharCode(answer[i]);
      if (type === "E") failed = true;
      if (type === "Z") state = String.fromCharCode(answer[i + 5]);
    }
    return { failed, state };
  };

  return createServer((socket) => {
    socket.setNoDelay(true);
    let pending = Buffer.alloc(0), started = false, skipping = false, release = null;
    let work = Promise.resolve();

    async function handle(msg) {
      const type = String.fromCharCode(msg[0]);
      if (type === "X") return socket.end();
      // After an error Postgres ignores everything up to the next Sync.
      if (skipping && type !== "S") return;
      skipping = false;
      release ??= await take();
      const answer = Buffer.from(await db.execProtocolRaw(msg));
      const { failed, state } = read(answer);
      if (failed && state === null) skipping = true;
      if (state === "I") { release(); release = null; }
      if (!socket.destroyed) socket.write(answer);
    }

    socket.on("data", (chunk) => {
      pending = Buffer.concat([pending, chunk]);
      for (;;) {
        // The first message has no type byte.
        const at = started ? 1 : 0;
        if (pending.length < at + 4) return;
        const size = at + pending.readInt32BE(at);
        if (pending.length < size) return;
        const msg = Buffer.from(pending.subarray(0, size));
        pending = pending.subarray(size);
        if (!started) { started = true; socket.write(greeting); continue; }
        work = work.then(() => handle(msg)).catch((e) => { console.error("database:", e.message); socket.destroy(); });
      }
    });
    socket.on("error", () => socket.destroy());
    // A connection dropped mid-transaction must not keep the database.
    socket.on("close", () => {
      work = work.then(async () => {
        if (!release) return;
        await db.execProtocolRaw(ROLLBACK);
        release();
        release = null;
      });
    });
  });
}

/** Runs [line] in a shell from where this was called; answers its exit code. */
const run = (line, env) => new Promise((resolve) => {
  spawn(line, { stdio: "inherit", shell: true, env }).on("exit", (code) => resolve(code ?? 1)).on("error", () => resolve(1));
});

async function main() {
  if (build) {
    const made = spawnSync(process.execPath, [next, "build"], { cwd: site, stdio: "inherit", env: { ...process.env, NEXT_TELEMETRY_DISABLED: "1" } });
    if (made.status !== 0) return made.status ?? 1;
  }
  if (!existsSync(path.join(standalone, "server.js"))) {
    console.error("There's no production build. Run this with --build once.");
    return 2;
  }
  // What the Dockerfile puts beside the standalone server.
  for (const part of [".next/static", "public", "drizzle"]) {
    if (existsSync(path.join(site, part))) cpSync(path.join(site, part), path.join(standalone, part), { recursive: true, force: true });
  }
  const dir = mkdtempSync(path.join(tmpdir(), "pennywise-live-"));
  let db, bridge, server;
  try {
    const require = createRequire(path.join(site, "package.json"));
    const { PGlite } = await import(pathToFileURL(require.resolve("@electric-sql/pglite")).href);
    db = new PGlite(path.join(dir, "db"));
    await db.waitReady;
    bridge = servePglite(db);
    const dbPort = await listen(bridge);
    const port = await freePort();
    const url = `http://${HOST}:${port}`;
    const setupToken = randomBytes(24).toString("base64url");

    // The site gets everything it reads from here, whatever the caller has set.
    server = spawn(process.execPath, ["server.js"], {
      cwd: standalone, stdio: ["ignore", "ignore", "inherit"],
      env: {
        ...process.env, NODE_ENV: "production", PORT: String(port), HOSTNAME: HOST, NEXT_TELEMETRY_DISABLED: "1", DATABASE_URL: `postgres://live@${HOST}:${dbPort}/live`,
        BETTER_AUTH_URL: url, BETTER_AUTH_SECRET: randomBytes(32).toString("base64url"), SETUP_TOKEN: setupToken,
        GOOGLE_CLIENT_ID: "", GOOGLE_CLIENT_SECRET: "",
      },
    });
    let stopped = false;
    server.on("exit", () => { stopped = true; });
    for (let i = 0; ; i++) {
      const up = await fetch(`${url}/api/healthz`).then((r) => r.ok, () => false);
      if (up) break;
      if (stopped || i > 120) throw new Error("The site didn't start.");
      await new Promise((r) => setTimeout(r, 500));
    }

    const email = `owner-${randomBytes(4).toString("hex")}@example.test`;
    const password = randomBytes(18).toString("base64url");
    const made = await fetch(`${url}/api/auth/sign-up/email`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Origin: url, "x-setup-token": setupToken },
      body: JSON.stringify({ name: "Test Owner", email, password }),
    });
    if (!made.ok) throw new Error(`The first account wasn't made (${made.status}).`);
    console.log(`Live site ready on ${url}`);
    return await run(command, { ...process.env, PENNYWISE_LIVE_SITE: url, PENNYWISE_LIVE_EMAIL: email, PENNYWISE_LIVE_PASSWORD: password });
  } finally {
    if (server && server.exitCode === null) {
      const gone = new Promise((r) => server.once("exit", r));
      server.kill();
      await gone;
    }
    bridge?.close();
    await db?.close().catch(() => {});
    rmSync(dir, { recursive: true, force: true, maxRetries: 10, retryDelay: 200 });
    console.log("Live site stopped, its data deleted.");
  }
}

process.exit(await main().catch((e) => { console.error(e.message); return 1; }));
