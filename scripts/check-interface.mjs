// Run after mvn -Dtest=InterfaceFixtures test. Network is intercepted for every page.
// Nothing in this test talks to the running app or to Keycloak.
import { chromium } from 'playwright-core';
import axe from 'axe-core';
import assert from 'node:assert/strict';
import { readFile, mkdir, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { verifyFrontendContracts } from './verify-frontend-contracts.mjs';

const fixtures = resolve('target/interface-fixtures');
const images = resolve('target/interface-checks');
const output = { screens: [], issues: [], contracts: verifyFrontendContracts() };
const tenant = '/administration/tenants/demo/manage';
const routes = {
  landing: '/', empty: '/dashboard', workspaces: '/dashboard', invitations: '/onboarding',
  'no-invitations': '/onboarding', 'administration-tenant': '/administration',
  'administration-platform': '/administration', 'platform-tenants': '/platform/tenants',
  'platform-new': '/platform/tenants/new', 'platform-detail': '/platform/tenants/example',
  tenant, 'tenant-lookup':tenant, 'tenant-found':tenant, initial:tenant,
  'tenant-records':'/administration/tenants/demo/records', services:'/workspace/services',
  workflows:'/workspace/workflows', 'workflow-start':'/workspace/services/travel/start',
  'workflow-detail':'/workspace/workflows/example', 'expense-service':'/workspace/catalogue',
  expenses:'/workspace/requests', 'expense-form':'/workspace/expenses/new',
  'expense-review':'/workspace/requests/example',configuration:'/admin/configuration',
  schema:'/admin/configuration/schemas/new','form-designer':'/admin/configuration/forms/new',
  inspector:'/admin/configuration/forms/example', package:'/admin/configuration/packages/new',
  'package-review':'/admin/configuration/packages/example','package-edit':'/admin/configuration/packages/example/edit',
  versions:'/admin/configuration/packages/travel/versions',authority:'/admin/authority',
  audit:'/admin/audit',help:'/session/help',bootstrap:'/platform/setup',
  'platform-review':'/platform/tenants/new/review','configuration-error':'/admin/configuration',
  verify:tenant, retry:'/administration/tenants/demo/commands'
};
const base = 'https://sample.invalid';
const csp = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'";
const mime = {css:'text/css',js:'text/javascript',svg:'image/svg+xml',woff2:'font/woff2'};
const assets = new Map();
const widths = [1440, 1024, 768, 390, 320];
const browser = await chromium.launch(process.env.CHROME_BIN
  ? {executablePath:process.env.CHROME_BIN} : {channel:'chrome'});
const context = await browser.newContext({locale:'en-GB',timezoneId:'Africa/Lagos',serviceWorkers:'block'});
const page = await context.newPage();
page.setDefaultTimeout(6000);
let html, label;
const issue = (kind,detail) => output.issues.push({screen:label,kind,detail});
page.on('pageerror', err => issue('script',err.message));
await context.route('**/*', async route => {
  const req = route.request(), url = new URL(req.url());
  if (url.origin === base && req.method()==='GET') {
    if (url.pathname==='/api/v1/audit/options') {
      return route.fulfill({json:{members:[{name:'Sample employee',id:'00000000-0000-4000-8000-000000000002'}],actions:['requestCreated']}});
    }
    if (req.resourceType()==='document') {
      return route.fulfill({contentType:'text/html;charset=utf-8',body:html,headers:{
        'Content-Security-Policy':csp
      }});
    }
    if (/^\/(css|js)\/[\w.-]+\.(css|js|svg|woff2)$/.test(url.pathname)) {
      if (!assets.has(url.pathname)) {
        assets.set(url.pathname, await readFile(resolve('src/main/resources/static',url.pathname.slice(1))));
      }
      return route.fulfill({body:assets.get(url.pathname),contentType:mime[url.pathname.split('.').at(-1)]});
    }
  }
  issue('unexpected request',req.method()+' '+url.pathname);
  return route.abort();
});
await page.addInitScript(axe.source);
async function open(name,width,section='') {
  label = name+section+'@'+width;
  html = await readFile(resolve(fixtures,name+'.html'),'utf8');
  await page.setViewportSize({width,height:width<500?844:960});
  // Distinct query strings force document loads when two states share a path.
  await page.goto(base+routes[name]+'?fixture='+name+section);
  await page.evaluate(() => document.fonts.ready);
}
async function inspect() {
  const result = await page.evaluate(async () => {
    const overflow = document.documentElement.scrollWidth - document.documentElement.clientWidth;
    const titleCount = document.querySelectorAll('main h1').length;
    const localIds = [...document.querySelectorAll('[id]')].map(e=>e.id);
    const duplicates = [...new Set(localIds.filter((id,i)=>localIds.indexOf(id)!==i))];
    const missing = [...document.querySelectorAll('use')].filter(el => el.getClientRects().length && !el.getBBox().width)
      .map(el=>el.getAttribute('href'));
    const audit = await window.axe.run(document,{
      runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']},
      resultTypes:['violations']
    });
    return {overflow,titleCount,duplicates,missing,violations:audit.violations.map(v=>({
      id:v.id,nodes:v.nodes.map(n=>({selector:n.target.join(' '),detail:n.failureSummary}))
    }))};
  });
  if (result.overflow>1) issue('horizontal overflow',result.overflow);
  if (result.titleCount!==1) issue('main heading count',result.titleCount);
  if (result.duplicates.length) issue('duplicate IDs',result.duplicates);
  if (result.missing.length) issue('empty icon',result.missing);
  for(const v of result.violations) issue(v.id,v.nodes);
  output.screens.push(label);
}
async function snapshot(name) {
  await page.screenshot({path:resolve(images,name+'.png'),animations:'disabled'});
}
async function signOut() {
  await open('workspaces',1366);
  const steps = [];
  const logout = await readFile(resolve(fixtures,'logout.html'),'utf8');
  await page.route(base+'/logout', route => {
    const request = route.request();
    steps.push([request.method(), 'local', Boolean(new URLSearchParams(request.postData()).get('_csrf'))]);
    return route.fulfill({contentType:'text/html;charset=utf-8',body:logout,headers:{'Content-Security-Policy':csp}});
  }, {times:1});
  await page.route(url => url.origin === 'https://identity.example.invalid' && url.pathname === '/logout', route => {
    const request = route.request(), params = new URL(request.url()).searchParams;
    steps.push([request.method(), 'provider', Boolean(params.get('id_token_hint')), params.get('post_logout_redirect_uri')]);
    // A 302 from a fulfilled Playwright route would bypass interception for its next hop.
    return route.fulfill({contentType:'text/html',body:`<meta http-equiv="refresh" content="0;url=${base}/">`});
  }, {times:1});
  html = await readFile(resolve(fixtures,'landing.html'),'utf8');
  await page.locator('.profile-menu summary').click();
  await page.getByRole('button',{name:'Sign out'}).click();
  await page.waitForURL(base+'/');
  await page.getByRole('link',{name:'Sign in',exact:true}).waitFor();
  assert.deepEqual(steps,[['POST','local',true],['GET','provider',true,base+'/']]);
  console.log('Sign out reached the offline identity provider and returned to the public landing page.');
}
async function interactions() {
  await open('tenant',1366);
  assert.equal(await page.locator('.tenant-tabs [aria-current]').count(),1);
  await page.locator('#collapse-sidebar').click();
  assert.equal(await page.locator('#collapse-sidebar').getAttribute('aria-expanded'),'false');
  await page.reload();
  assert.equal(await page.locator('#collapse-sidebar').getAttribute('aria-expanded'),'false');
  await page.locator('#collapse-sidebar').click();
  const invite = page.locator('.tc-tools a[href="#new-invitation"]').first();
  await invite.focus();
  await page.keyboard.press('Enter');
  await page.locator('#directory-email').waitFor();
  assert.equal(await page.locator('.tc-panel:visible').count(),1);
  assert.equal(await page.locator('.tenant-tabs [aria-current]').getAttribute('href'),'#invite');
  assert.equal(await page.locator('#new-invitation form[method="post"]').count(),0);
  await page.locator('.tenant-tabs a[href="#organizations"]').click();
  await page.getByText('Deactivate organization',{exact:true}).filter({visible:true}).first().click();
  const button = page.locator('#organizations .button-danger').first();
  await button.locator('xpath=ancestor::form[1]').locator('[name=reason]').fill('Offline cancellation check');
  await button.click();
  await page.locator('#action-confirmation[open]').waitFor();
  await page.keyboard.press('Escape');
  await page.locator('#action-confirmation').waitFor({state:'hidden'});
  assert.equal(await page.locator('form[data-busy]').count(),0);
  // Count native submits without letting an operation reach the network.
  await page.evaluate(() => {
    window.confirmedSubmissions = [];
    document.addEventListener('submit', e => {
      if (e.target.method === 'post' && !e.defaultPrevented) {
        e.preventDefault();
        window.confirmedSubmissions.push(new FormData(e.target).get('action'));
      }
    });
  });
  await button.click();
  await page.locator('#action-confirmation [value="confirm"]').click();
  await page.waitForFunction(() => window.confirmedSubmissions.length === 1);
  assert.deepEqual(await page.evaluate(() => window.confirmedSubmissions),['ORGANIZATION_STATUS']);
  await open('tenant-lookup',1366);
  assert.equal(await page.locator('#invite-submit').innerText(),'Send invitation');
  await page.locator('#invite-bundle').selectOption('AUTHOR');
  assert.equal(await page.locator('#invite-submit').innerText(),'Request approval');
  await page.locator('#invite-bundle').selectOption('REQUESTER');
  await page.locator('#invite-admin').check();
  assert.equal(await page.locator('#invite-submit').innerText(),'Request approval');
  await open('tenant-found',390);
  const choice = page.locator('select[name="selectedSubject"]');
  assert.equal(await choice.evaluate(s=>s.required && !s.validity.valid),true);
  await choice.selectOption({index:1});
  assert.equal(await choice.evaluate(s=>s.validity.valid),true);
  await page.locator('#open-menu').click();
  await page.locator('#app-navigation').waitFor();
  assert.equal(await page.locator('main').evaluate(el=>el.inert),true);
  await page.keyboard.press('Escape');
  assert.equal(await page.locator('#open-menu').evaluate(el=>el===document.activeElement),true);
  assert.equal(await page.locator('main').evaluate(el=>el.inert),false);
  await open('empty',1366);
  assert.equal(await page.locator('.side-nav a[href="/workspace/services"]').count(),0);
  assert.equal(await page.locator('main a[href="/onboarding"]').count(),1);
  await page.keyboard.press('Tab');
  assert.equal(await page.locator('.skip-link').evaluate(el=>el===document.activeElement),true);
  await open('workflows',1024);
  const search = page.locator('[data-biz-search] input');
  await search.fill('Equipment');
  assert.equal(await page.locator('[data-biz-item]:visible').count(),1);
  await search.fill('No such sample request');
  assert.equal(await page.locator('[data-biz-item]:visible').count(),0);
  await search.clear();
  assert.equal(await page.locator('[data-biz-item]:visible').count(),2);
  await open('audit',390);
  await page.locator('.biz-expand summary').click();
  await page.locator('[aria-label="UTC date range preset"]').selectOption('7');
  assert.match(await page.locator('input[name="from"]').inputValue(),/Z$/);
  await page.locator('[aria-label="Matching audit actors"] option').nth(1).waitFor({state:'attached'});
  assert.equal(await page.locator('[aria-label="Matching audit actors"] option').count(),2);
  console.log('Navigation, keyboard, role guidance, explicit account choice and safe cancellation passed.');
}
try {
  await mkdir(images,{recursive:true});
  const subset = process.env.UI_SCREENS?.split(',');
  for(const name of subset || Object.keys(routes)) {
    for (const width of widths) {
      await open(name,width);
      await inspect();
      if (width===1440 || width===390) await snapshot(name+'-'+width);
    }
    console.log(name+' checked. Issues so far '+output.issues.length);
  }
  if (!subset || subset.includes('tenant')) {
    for (const section of ['members','invite','new-invitation','organizations','operations','audit','capacity']) {
      for (const width of widths) {
        await open('tenant',width,'#'+section);
        await inspect();
        if (width===1440 || width===390) await snapshot('tenant-'+section+'-'+width);
      }
    }
    await interactions();
  }
  if (!subset || subset.includes('workspaces')) await signOut();
} finally {
  await writeFile(resolve(images,'results.json'),JSON.stringify(output,null,2));
  await browser.close();
}
console.log(output.screens.length+' layouts checked, '+output.issues.length+' issues.');
if (output.issues.length) process.exitCode=1;

