from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport={'width':1274,'height':940},device_scale_factor=1.6); g.goto('file:///tmp/m2/p.html'); g.screenshot(path='/tmp/m2/source-page-full-mockup.png'); b.close()
