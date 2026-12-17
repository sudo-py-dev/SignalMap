const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {pathToFileURL} = require('node:url');
const {chromium, webkit} = require('playwright');

const out = process.env.SIGNALMAP_HTML_QA_OUTPUT;
const documentPath = path.join(out, 'SignalMap-interactive-demo.html');
const url = pathToFileURL(documentPath).href;
const html = fs.readFileSync(documentPath, 'utf8');
const checks = [];
const visible = (page, selector) => page.locator(selector).evaluateAll(items => items.filter(item => getComputedStyle(item).visibility === 'visible').length);

async function review(engine, name) {
    const browser = await engine.launch();
    try {
        // Chromium checks file:// directly; WebKit here tests an offline viewer loading the same bytes.
        // The Linux WebKit runner does not establish an iPhone Files or Quick Look opening path.
        const open = page => name === 'chromium-mobile' ? page.goto(url) : page.setContent(html);
        const context = await browser.newContext({viewport: {width: 430, height: 650}, isMobile: true, hasTouch: true, deviceScaleFactor: 2, offline: true});
        const page = await context.newPage();
        const external = [], errors = [];
        page.on('request', request => {if (/^https?:/.test(request.url())) external.push(request.url());});
        page.on('pageerror', error => errors.push(error.message));
        await open(page);
        assert.equal(await page.locator('#tools').isVisible(), true);
        assert.equal(await visible(page, '.labels text.minor'), 0);
        assert.ok(await visible(page, '.labels text:not(.minor)') > 0);
        assert.equal(await page.locator('.pin').count(), 4);
        assert.equal(await page.locator('.weak').count(), 1);
        assert.match(await page.locator('.roads').getAttribute('d'), /^M\d+/);
        await page.screenshot({path: path.join(out, `${name}-overview.png`)});
        if (name === 'chromium-mobile') {
            const cdp = await context.newCDPSession(page);
            const box = await page.locator('#map').boundingBox();
            const cx = Math.round(box.x + box.width / 2), cy = Math.round(box.y + box.height / 2);
            const points = d => [{x: cx - d, y: cy, id: 1}, {x: cx + d, y: cy, id: 2}];
            await cdp.send('Input.dispatchTouchEvent', {type: 'touchStart', touchPoints: points(30)});
            for (const d of [42, 58, 76]) await cdp.send('Input.dispatchTouchEvent', {type: 'touchMove', touchPoints: points(d)});
            await cdp.send('Input.dispatchTouchEvent', {type: 'touchEnd', touchPoints: []});
            assert.ok(Number((await page.locator('#map').getAttribute('viewBox')).split(' ')[2]) < 600);
            await page.locator('#reset').click();
        }
        await page.locator('#in').click();
        await page.locator('#in').click();
        assert.ok(await visible(page, '.labels text.minor') > 0);
        await page.screenshot({path: path.join(out, `${name}-zoom.png`)});
        const viewBox = await page.locator('#map').getAttribute('viewBox');
        await page.locator('#map').press('ArrowRight');
        assert.notEqual(await page.locator('#map').getAttribute('viewBox'), viewBox);
        await page.locator('#reset').click();
        assert.equal(await page.locator('#map').getAttribute('viewBox'), '0 0 960 640');
        assert.deepEqual(external, []);
        assert.deepEqual(errors, []);
        await context.close();
        const staticContext = await browser.newContext({viewport: {width: 430, height: 650}, isMobile: true, hasTouch: true, offline: true, javaScriptEnabled: false});
        const preview = await staticContext.newPage();
        await open(preview);
        assert.equal(await preview.locator('#static').isVisible(), true);
        assert.equal(await preview.locator('#tools').isVisible(), false);
        assert.equal(await preview.locator('#map').isVisible(), true);
        assert.equal(await preview.locator('.pin').count(), 4);
        if (name === 'chromium-mobile') await preview.screenshot({path: path.join(out, 'static-preview.png')});
        checks.push(`${name}: ${name === 'chromium-mobile' ? 'offline local file' : 'offline viewer-rendered bytes'}, progressive street labels, overlays, pan, zoom and reset; static fallback with scripts disabled.`);
    } finally {
        await browser.close();
    }
}

(async () => {
    await review(chromium, 'chromium-mobile');
    await review(webkit, 'webkit-mobile');
    fs.writeFileSync(path.join(out, 'verified.txt'), checks.join('\n') + '\n');
})().catch(error => {console.error(error); process.exitCode = 1;});
