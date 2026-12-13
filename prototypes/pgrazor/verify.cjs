const { chromium } = require("../../website/node_modules/playwright");
const assert = require("node:assert/strict");
const out = require("node:fs").mkdtempSync(
  require("node:path").join(require("node:os").tmpdir(), "pgrazor-ui-"),
);

(async () => {
  const browser = await chromium.launch({
    executablePath: process.env.CHROMIUM_PATH || "/usr/bin/chromium",
    headless: true,
    args: ["--no-sandbox"],
  });
  const p = await browser.newPage({ viewport: { width: 1440, height: 1040 } });
  const errors = [];
  p.on("pageerror", (e) => errors.push(e.message));
  await p.goto("http://127.0.0.1:3000");
  await p.evaluate(() => document.fonts.ready);
  for (const design of ["a", "b", "c"]) {
    await p.locator(`.design-option[data-design=${design}]`).click();
    await p.screenshot({ path: `${out}/${design}-main.png`, fullPage: true });
    await p.locator("#close-panel").click();
    await p.locator("#launcher").click();
    assert.equal(await p.locator("#quick-menu button").count(), 8);
    await p.waitForTimeout(3400);
    await p.screenshot({ path: `${out}/${design}-menu.png`, fullPage: true });
    await p.locator("#quick-menu [data-open=hunting]").click();
    await p.locator("[data-setting=species]").selectOption("Audino");
    await p.locator("[data-toggle=background]").click();
    await p.locator("[data-action=start-hunting]").click();
    await p.locator("[data-action=pause-hunting]").click();
    assert.equal(await p.locator(".status-text").textContent(), "Paused");
    await p.locator("[data-action=pause-hunting]").click();
    await p.locator("[data-action=error-hunting]").click();
    assert.equal(await p.locator(".status-text").textContent(), "Error");
    await p.locator("[data-action=start-hunting]").click();
    await p.locator("[data-action=stop-hunting]").click();
    await p.locator("#back-button").click();
  }
  await p.locator(".design-option[data-design=a]").click();
  await p.locator("#search").fill("cells");
  assert.equal(await p.locator(".feature").count(), 1);
  await p.locator("#panel-content .feature[data-open=routes]").click();
  await p.locator('[data-mode="Daily Cells"]').click();
  await p.locator("[data-action=start-routes]").click();
  await p.waitForFunction(
    () => document.querySelector(".status-text").textContent === "Completed",
    {},
    { timeout: 26000 },
  );
  assert.match(
    await p.locator(".job-detail").textContent(),
    /3 \/ 3 simulated cells/,
  );
  await p.locator("#back-button").click();
  await p.locator("#panel-content .feature[data-open=rallies]").click();
  assert.equal(await p.locator("[data-rally]").count(), 5);
  await p.locator('[data-rally="3"]').click();
  assert.match(
    await p.locator("#panel-content").textContent(),
    /8 unique stops/,
  );
  await p.locator("#back-button").click();
  await p.locator('[data-rally="4"]').click();
  assert.match(
    await p.locator("#panel-content").textContent(),
    /122 path points/,
  );
  await p.locator("#back-button").click();
  await p.locator("#back-button").click();
  await p.locator("#panel-content .feature[data-open=display]").click();
  await p.getByLabel("Move Hunting up", { exact: true }).click();
  assert.match(
    await p.locator(".shortcut-row").first().textContent(),
    /Hunting/,
  );
  await p.reload();
  await p.locator("#panel-content .feature[data-open=hunting]").click();
  assert.equal(
    await p.locator("[data-setting=species]").inputValue(),
    "Audino",
  );
  await p.locator("#back-button").click();
  await p.locator("#panel-content .feature[data-open=party]").click();
  await p.locator("[data-action=join]").click();
  assert.match(await p.locator("#toast").textContent(), /9-digit/);
  await p.locator("[data-action=invite-482731095]").click();
  await p.locator("[data-action=join]").click();
  assert.match(await p.locator("#toast").textContent(), /Joined/);
  await p.locator("#back-button").click();
  for (const size of [
    { width: 360, height: 800 },
    { width: 844, height: 390 },
    { width: 1280, height: 1000 },
  ]) {
    await p.setViewportSize(size);
    for (const d of ["a", "b", "c"]) {
      await p.locator(`.design-option[data-design=${d}]`).click();
      assert.ok(
        await p.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
      );
      await p.locator("#text-button").click();
      await p.locator("#panel-content .feature[data-open=hunting]").click();
      await p.locator("[data-setting=size]").selectOption("XXL");
      await p.locator("#back-button").click();
      await p.locator("#text-button").click();
    }
  }
  await p.locator("[data-device=tablet]").click();
  await p.screenshot({ path: `${out}/tablet.png`, fullPage: true });
  assert.deepEqual(errors, []);
  console.log(
    "PASS: all three designs, menu navigation, saved filters, search, reorder, GPX counts, start/pause/resume/error/retry/stop/completion, party validation, 360px phone, landscape, tablet, enlarged text. No JavaScript errors.",
  );
  await browser.close();
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
