(() => {
    function stage(url) {
        const path = url.pathname.toLowerCase();
        if (path.includes('two_step_verification') || /\/(challenge|checkpoint|auth_platform)(\/|$)/.test(path)) {
            return 'verification';
        }
        if (/\/(accounts\/login|login)(\/|$)/.test(path)) return 'sign-in';
        if (/(^|\.)(facebook\.com|meta\.com)$/.test(url.hostname) && /\/(oauth|dialog)(\/|$)/.test(path)) {
            return 'Meta authentication';
        }
        return null;
    }

    function report(details, redirect) {
        if (details.tabId < 0 || !['GET', 'POST'].includes(details.method)) return;
        const url = new URL(details.url);
        const category = stage(url) ||
            (details.method === 'POST' && /\/graphql\/query\/?$/.test(url.pathname) ? 'GraphQL' : null) ||
            (details.method === 'GET' && /^\/api\/v1\/media\/\d+\/info\/?$/.test(url.pathname) ? 'media API' : null);
        if (!category) return;
        browser.runtime.sendNativeMessage('instatheftInstagramDiagnostics', {
            stage: category, method: details.method, status: details.statusCode, redirect,
        }).catch(() => {});
    }

    const filter = {
        urls: ['https://*.instagram.com/*', 'https://*.facebook.com/*', 'https://*.meta.com/*'],
        types: ['main_frame', 'sub_frame', 'xmlhttprequest'],
    };
    browser.webRequest.onCompleted.addListener(details => report(details, false), filter);
    browser.webRequest.onBeforeRedirect.addListener(details => report(details, true), filter);
})();
