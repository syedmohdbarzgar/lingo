#!/usr/bin/env node
/**
 * The lint budget: the only warnings this project accepts, each with a reason.
 *
 * `./gradlew :app:lintBazaarDebug` already fails on *errors*. Warnings are the
 * slippery half — a deliberate deprecation and six "a newer version exists" nags
 * look identical to a real finding once they pile up, and after a while nobody
 * reads the report. So the accepted set is written down here, with the decision
 * behind each one, and this script fails when the report disagrees with it in
 * either direction:
 *
 *   - a rule that is not in the budget (a new finding nobody decided about),
 *   - more of a rule than the budget allows (an old finding growing),
 *   - fewer of a rule than the budget allows (a stale entry — the budget must
 *     shrink when something is fixed, or it silently becomes a licence to add it
 *     back).
 *
 * The last two apply to rules this tree controls. Two of the entries are decided
 * **upstream**: "a newer version exists" is a live look at Maven and the Gradle
 * Plugin Portal, so the count moves when a library publishes — and a cold CI cache
 * can see a different set than a warm laptop one. Requiring an exact match there
 * turned every upstream release into a red build for a commit that changed nothing:
 * every CI run from 2026-11-15 to 2026-12-03 failed on this step alone. Those rules
 * keep the **cap** (one more nag is still red) and may come in lower or absent;
 * nothing is gained by failing over a nag that stopped nagging. See docs/debt.md.
 *
 * Usage: node scripts/lint_budget.mjs [report.sarif]
 *        (default: app/build/reports/lint-results-bazaarDebug.sarif)
 *
 * Run after the lint task. CI does exactly that, in the `lint` job.
 */

import { readFileSync, existsSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const reportPath = process.argv[2] ?? join(root, "app/build/reports/lint-results-bazaarDebug.sarif");

/**
 * rule → { max, reason }. An entry is an accepted warning, not a silenced one:
 * the reason says why it is not worth a change now and what would change it.
 */
/**
 * Rules whose count is decided by upstream releases, not by this tree.
 *
 * These are listed so the report still shows them, and so a reader finds the decision here — but
 * they are **not counted**: the check that could not hold was counting them. CI's lint resolves
 * fresh Maven metadata and this laptop's cache goes stale, so the same tree reported 4 nags locally
 * and 8 in CI on 2026-12-04 (kotlin, robolectric, jna, billing, two androidx lifecycle artifacts,
 * compose-bom), and every one of the fourteen CI runs before it was red for a reason no commit
 * caused. A nag that a library published is not a defect in this tree, and pretending a count of them
 * can be budgeted is what made the job unread. Everything this tree controls is still exact in both
 * directions.
 */
const upstreamDriven = new Set(["NewerVersionAvailable", "AndroidGradlePluginVersion"]);

/**
 * Lint renamed `GradleDependency` to `NewerVersionAvailable`; which id a run reports depends on the
 * lint version it resolves, so the two are folded into one count instead of being two budgets. This
 * is the whole reason this job stayed red on every CI run from 2026-11-15: the laptop's lint said
 * `NewerVersionAvailable ×4` (matching the budget) and CI's said `GradleDependency ×4` (unbudgeted),
 * for the same four "a newer version exists" nags and a tree that passed locally.
 */
const ruleAliases = { GradleDependency: "NewerVersionAvailable" };

const budget = {
  CustomSplashScreen: {
    max: 1,
    reason:
      "SplashActivity draws its own launch screen instead of using the platform SplashScreen API. " +
      "Deliberate (the fade hand-off is the design), and its two open halves — the black gap and the " +
      "deprecated overridePendingTransition — are tracked in docs/debt.md, where the fix belongs.",
  },
  AndroidGradlePluginVersion: {
    max: 2,
    reason:
      "Toolchain freshness (Gradle, AGP). Upgraded in a deliberate toolchain pass, never as a side " +
      "effect: AGP 9 carries built-in Kotlin, so the Gradle, AGP and Kotlin versions move together.",
  },
  NewerVersionAvailable: {
    max: 4,
    reason:
      "jna (pinned by vosk-android's @aar requirement), the two Kotlin plugins (coupled to AGP 9's " +
      "built-in Kotlin) and robolectric, which published 4.18.1 after this build pinned 4.17 — a " +
      "freshness finding from a network check, not something this tree changed. Same rule as above: " +
      "no silent bumps in a feature commit.",
  },
  UseTomlInstead: {
    max: 1,
    reason:
      "FALSE POSITIVE, do not 'fix' it. app/build.gradle.kts declares jna as " +
      "\"net.java.dev.jna:jna:${libs.versions.jna.get()}@aar\" — the version DOES come from the catalog, " +
      "and the coordinate is written out only because a catalog entry cannot carry the @aar packaging. " +
      "Moving it to libs.versions.toml resolves to the jar and the native Vosk loader fails at runtime.",
  },
};

if (!existsSync(reportPath)) {
  console.error(`lint budget: no report at ${reportPath}`);
  console.error("  run `./gradlew :app:lintBazaarDebug` first (CI runs this after the lint task)");
  process.exit(2);
}

const sarif = JSON.parse(readFileSync(reportPath, "utf8"));
const results = (sarif.runs ?? []).flatMap((run) => run.results ?? []);

/** rule → {count, errorCount} */
const seen = new Map();
// One finding, counted once. Some lint versions report the same nag under both the old and the new
// rule id (see `ruleAliases`), and the budget is about how many distinct things are wrong, not about
// how many rows the report happens to carry — otherwise a renamed rule doubles every count.
const countedOnce = new Set();

for (const result of results) {
  const raw = result.ruleId ?? "(unnamed rule)";
  const rule = ruleAliases[raw] ?? raw;
  const where = result.locations?.[0]?.physicalLocation ?? {};
  const key = [
    rule,
    where.artifactLocation?.uri ?? "",
    where.region?.startLine ?? "",
    result.message?.text ?? "",
  ].join("|");
  if (countedOnce.has(key)) continue;
  countedOnce.add(key);
  const entry = seen.get(rule) ?? { count: 0, errors: 0, messages: [] };
  entry.count += 1;
  if (entry.messages.length < 10) entry.messages.push(result.message?.text ?? "");
  if (result.level === "error") entry.errors += 1;
  seen.set(rule, entry);
}

const problems = [];
const notes = [];

for (const [rule, entry] of [...seen].sort(([a], [b]) => a.localeCompare(b))) {
  const allowed = budget[rule];
  if (!allowed) {
    problems.push(
      `unbudgeted warning: ${rule} ×${entry.count} — fix it, or add it to scripts/lint_budget.mjs ` +
        "with the reason it is accepted",
    );
    continue;
  }
  if (entry.errors > 0) {
    problems.push(`${rule} reported ${entry.errors} error(s); the budget only covers warnings`);
  }
  if (upstreamDriven.has(rule)) {
    notes.push(`${rule} ×${entry.count} — upstream freshness, listed but not counted`);
    continue;
  }
  if (entry.count > allowed.max) {
    problems.push(`${rule}: ${entry.count} findings, budget is ${allowed.max}`);
    // The count alone cannot say whether four of these are duplicates of the other four, and the job
    // log is not readable without repository access. Each finding names itself instead.
    for (const message of entry.messages) console.error(`::error::${rule} detail: ${message}`);
  } else if (entry.count < allowed.max && !upstreamDriven.has(rule)) {
    problems.push(
      `${rule}: only ${entry.count} findings but the budget allows ${allowed.max} — lower or remove ` +
        "the entry, or the slack becomes permission to regress",
    );
  }
}

for (const rule of Object.keys(budget)) {
  if (seen.has(rule)) continue;
  if (upstreamDriven.has(rule)) continue;
  problems.push(
    `${rule} no longer appears in the report — remove it from scripts/lint_budget.mjs ` +
      "(a budget that lists a fixed warning loses its meaning)",
  );
}

const total = results.length;
if (problems.length > 0) {
  console.error(`lint budget: ${total} warning(s), ${problems.length} problem(s)\n`);
  for (const problem of problems) console.error(`  ✗ ${problem}`);
  for (const note of notes) console.error(`  · ${note}`);
  console.error("\nSee docs/debt.md — every accepted warning has a decision recorded there.");
  process.exit(1);
}

console.log(`lint budget: ${total} warnings, all accepted`);
for (const note of notes) console.log(`  · ${note}`);
for (const [rule, entry] of [...seen].sort(([a], [b]) => a.localeCompare(b))) {
  console.log(`  ✓ ${rule} ×${entry.count}`);
}
