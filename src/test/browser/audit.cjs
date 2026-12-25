// Only run against a disposable, initially empty database. See AUDIT.md.
const {chromium} = require('playwright-core');
const assert = require('node:assert/strict');
const base = 'http://127.0.0.1:18475/';
const mode = process.argv[2];
const issues = [];
const commands = new Set();
const pages = [];
const action = name => '[data-action="'+name+'"]';
const click = (p,name) => p.locator(action(name)).first().click();
async function go(p,hash,selector) {
  await p.goto(base+'#'+hash);
  await p.waitForSelector(selector);
}
async function account(browser, handle, register=false) {
  const p = await browser.newPage({viewport:{width:1366,height:820}});
  pages.push(p);
  p.setDefaultTimeout(8000);
  p.on('pageerror',e=>issues.push(e.message));
  p.on('console',m=>{if(m.type()==='error')issues.push(m.text())});
  p.on('response',r=>{if(r.status()>=400)issues.push(r.status()+' '+r.url())});
  p.on('websocket',ws=>ws.on('framereceived',e=>{
    if(typeof e.payload==='string'&&e.payload.startsWith('MESSAGE')) {
      const match=e.payload.match(/"type":"(\w+)"/);
      if(match)commands.add(match[1]);
    }
  }));
  await p.goto(base+(register?'#signup':''));
  if(register){
    await p.fill('[name=displayName]',handle+' Test');
    await p.fill('[name=email]',handle+'@example.org');
  }
  await p.fill('[name=handle]',handle);
  await p.fill('[name=password]','DisposableTest123!');
  await p.click('#access button');
  await p.waitForSelector('.composer');
  return p;
}
async function badge(p,n){
  await p.waitForFunction(n=>Number(document.querySelector('#tools .badge')?.textContent||0)===n,n);
}
async function create(p,body) {
  await p.fill('.composer textarea',body);
  await p.click('.composer .primary');
  await p.locator('article .body').getByText(body,{exact:true}).or(p.locator('article .body').filter({hasText:body})).first().waitFor();
}
async function check(browser){
  const a=await account(browser,'river',mode==='create');
  if(mode==='create') {
    const b=await account(browser,'sky',true);
    const second=await account(browser,'river');
    await click(a,'create');await a.click('dialog [data-action=close]');
    await create(a,"It's a #garden <test> & hello");
    assert.equal(await a.innerText('.post .body'),"It's a #garden <test> & hello");
    await go(b,'profile/1',action('follow'));
    await click(b,'follow');await badge(a,1);await badge(second,1);
    await go(b,'home/following','article');
    await click(b,'like');await badge(a,2);
    await click(b,'bookmark');await b.waitForSelector('.active');
    await click(b,'comments');await b.fill('.comments input','A first comment');
    await b.click('.comments .primary');await badge(a,3);
    await click(b,'reply');await click(b,'cancelreply');await click(b,'reply');
    await b.fill('.comments input','Another thought');await b.click('.comments .primary');
    await b.getByText('Another thought').waitFor();
    await click(b,'share');await b.fill('dialog textarea','My share');await b.click('dialog .primary');await badge(a,4);
    await go(a,'notifications',action('notice'));await a.click('[href="#notifications/like"]');
    await a.waitForFunction(()=>document.querySelectorAll('.notification').length===1);
    await click(a,'notice');await a.waitForSelector('.comments');await badge(a,3);await badge(second,3);
    await go(a,'notifications',action('readall'));await click(a,'readall');await badge(a,0);await badge(second,0);
    console.log('PASS social graph, posts, replies, shares, notifications and multi-session read sync');
    await go(a,'communities',action('newgroup'));await click(a,'newgroup');
    await a.fill('dialog input','Gardens');await a.fill('dialog textarea','A local group');await a.click('dialog .primary');
    await a.waitForSelector('.composer');
    await go(b,'community/1',action('membership'));await click(b,'membership');await b.waitForSelector('.composer');
    const photo={name:'test.png',mimeType:'image/png',buffer:await a.screenshot()};
    await b.setInputFiles('.composer [type=file]',photo);await click(b,'clearphoto');
    await b.setInputFiles('.composer [type=file]',photo);await create(b,'Flower photo');
    await b.waitForSelector('article .media');
    await go(b,'settings','[name=bio]');await b.setInputFiles('input[type=file]',photo);
    await b.click('form[data-form=avatar] button');await b.waitForSelector('.avatar img');
    await b.fill('[name=bio]','I grow orchids.');await b.check('[name=hideStatus]');
    await b.click('form[data-form=settings] button');await b.getByText('Changes saved').waitFor();
    await click(b,'theme');await b.waitForSelector('html.dark');
    await go(b,'profile','.gallery img');await b.getByText('I grow orchids.').waitFor();
    await go(b,'settings','[name=bio]');assert(await b.isChecked('[name=hideStatus]'));
    await b.uncheck('[name=hideStatus]');await b.click('form[data-form=settings] button');
    await b.getByText('Changes saved').waitFor();
    await go(a,'messages/2','#history');await go(b,'messages/1','#history');
    await b.fill('[data-form=chat] input','Hello from Sky');await a.getByText('Typing…').waitFor();
    await b.click('[data-form=chat] button');await a.waitForSelector('.line');
    await a.fill('[data-form=chat] input','Hello from River');await a.click('[data-form=chat] button');
    await b.locator('.line').filter({hasText:'Hello from River'}).waitFor();
    assert.equal(await b.locator('.line').count(),2);
    for(const type of ['message','typing','read','notification'])assert(commands.has(type),type);
    console.log('PASS community, media, preferences, two-way delivery and STOMP frames');
    await go(a,'explore','[name=query]');await a.fill('[name=query]','#garden');await a.click('[data-form=find] button');
    await a.waitForSelector('h1:has-text("Results")');await a.waitForSelector('.post');
    await a.fill('#search input','sky');await a.press('#search input','Enter');
    await a.waitForSelector('h1:has-text("sky")');await a.click('.tabs a:has-text("People")');
    await a.waitForSelector('#view [href="#profile/2"]');
    await a.fill('#search input','Gardens');await a.press('#search input','Enter');await a.waitForSelector('h1:has-text("Gardens")');
    await a.click('.tabs a:has-text("Communities")');await a.waitForSelector('#view [href="#community/1"]');
    await click(a,'logout');await a.waitForSelector('#access');
    console.log('PASS search categories and logout');
  }
  if(mode==='controls'){
    const b=await account(browser,'sky');
    await go(b,'profile/1',action('follow')); await click(b,'follow');await badge(a,1);
    await go(a,'profile','.identity');await click(a,'followers');
    await a.waitForSelector('dialog a[href="#profile/2"]');await a.click('dialog [data-action=close]');
    await go(b,'profile','.identity');await click(b,'following');
    await b.waitForSelector('dialog a[href="#profile/1"]');await b.click('dialog [data-action=close]');
    await go(a,'home','.composer');
    await a.click('.composer .primary');await a.getByText('Add text or a photo first.').waitFor();
    await a.setInputFiles('.composer input[type=file]',{name:'bad.txt',mimeType:'text/plain',buffer:Buffer.from('invalid')});
    await a.getByText('Choose a PNG or JPEG up to 6 MB.').waitFor();
    await click(a,'create');await a.fill('dialog textarea','One temporary post');await a.click('dialog .primary');
    const article=a.locator('article').filter({hasText:'One temporary post'});
    await article.waitFor();
    await b.goto(base+'#home');await b.locator('article').filter({hasText:'One temporary post'}).locator(action('like')).click();
    await badge(a,2);
    a.once('dialog',d=>d.accept());await article.locator(action('delete')).click();await article.waitFor({state:'detached'});
    await go(a,'notifications','.notification');await a.locator('.notification').filter({hasText:'Post removed'}).click();
    await a.waitForSelector('.identity');await badge(a,1);
    await go(a,'notifications','.notification');
    for(const name of ['follow','comment','share','like']){
      await a.click('[href="#notifications/'+name+'"]');
      await a.waitForSelector('.selected[href="#notifications/'+name+'"]');
      await a.waitForSelector('.notification');
    }
    await click(a,'readall');await badge(a,0);
    await go(a,'home','.topic');await a.click('.topic');await a.waitForSelector('h1:has-text("Results")');
    console.log('PASS dialogs, draft validation, removed post notification, activity filters and topics');
    // Test the exact boundary, then a real second page.
    const fill=async count=>a.evaluate(async count=>{
      const token=await (await fetch('/api/csrf')).json();
      for(let i=0;i<count;i++){
        const r=await fetch('/api/posts',{method:'POST',headers:{[token.header]:token.token,'content-type':'application/json'},body:JSON.stringify({body:'Page fixture '+i})});
        if(!r.ok)throw Error('Fixture rejected');
      }
    },count);
    await fill(18);await go(a,'home','.composer');
    await a.waitForFunction(()=>document.querySelectorAll('article').length===20);
    assert.equal(await a.locator(action('next')).count(),0);
    await fill(1);await a.reload();await click(a,'next');await a.waitForSelector(action('prev'));
    assert.equal(await a.locator('article').count(),1);await click(a,'prev');await a.waitForSelector(action('next'));
    await go(b,'settings','[name=followersOnly]');await b.check('[name=followersOnly]');
    await b.click('form[data-form=settings] button');await b.getByText('Changes saved').waitFor();
    await b.reload();await b.waitForSelector('[name=followersOnly]');assert(await b.isChecked('[name=followersOnly]'));
    await b.click('#view [data-action=logout]');await b.waitForSelector('#access');
    console.log('PASS exact 20/21 pagination, privacy persistence and settings logout');
  }
  if(mode==='restart'){
    const b=await account(browser,'sky');
    assert(await b.locator('html.dark').count());
    await go(b,'profile','.gallery img');await b.getByText('I grow orchids.').waitFor();
    await go(b,'saved','.post .active');await b.waitForSelector('.post .liked');
    await click(b,'comments');await b.getByText('Another thought').waitFor();
    await go(a,'messages/2','.line');assert.equal(await a.locator('.line').count(),2);
    await go(a,'notifications','.notification');assert.equal(await a.locator('.notification').count(),4);await badge(a,0);
    await go(b,'community/1','button[title=Leave]');
    console.log('PASS post-restart profile, photos, preferences, bookmarks, likes, replies, chat, notices and membership');
    const routes={home:'.composer',explore:'[name=query]',profile:'.summary',notifications:'.notification','messages/2':'#history',admin:'.chart',settings:'[name=bio]',communities:'[data-action=newgroup]',saved:'h1:has-text("Bookmarks")'};
    for(const width of [1366,1024,768,390,320]){
      await a.setViewportSize({width,height:810});
      for(const [route,sel] of Object.entries(routes)){
        await go(a,route,sel);
        await a.waitForTimeout(90);
        const size=await a.evaluate(()=>document.documentElement.scrollWidth);
        if(size>width)issues.push('overflow '+route+' '+width+' -> '+size);
        assert(!(await a.innerText('#view')).includes('Unable to open'));
      }
    }
    await click(a,'menu');await a.click('nav [href="#messages"]');await a.waitForSelector('#lookup');
    await a.fill('#lookup','sky');await a.click('#contacts [href="#messages/2"]');await a.waitForSelector('#history');
    await click(a,'back');await a.waitForSelector('#contacts');
    console.log('PASS 45 page/width checks and mobile message navigation');
    await click(b,'membership');await b.waitForSelector('button[title=Join]');
    await go(b,'profile/1','button:has-text("Following")[data-action=follow]');await click(b,'follow');
    await b.waitForSelector('[data-action=follow].primary');
    await go(b,'saved','.active');await click(b,'like');await b.waitForSelector('[title=Like]');
    await click(b,'bookmark');await b.waitForSelector('.empty');
    await go(a,'admin','.chart');
    a.on('dialog',dialog=>dialog.accept());
    await a.locator('article').filter({hasText:'Flower photo'}).locator('[data-action=delete]').click();
    await a.getByText('Flower photo').waitFor({state:'detached'});
    console.log('PASS leave, unfollow, unlike, unsave and admin moderation');
  }
}
(async()=>{
  assert(['create','restart','controls'].includes(mode));
  const browser=await chromium.launch({executablePath:process.env.CHROME});
  try{await check(browser);assert.deepEqual(issues,[]);console.log('PASS zero recorded console, JS or HTTP errors')}
  catch(e){for(const p of pages)console.error(p.url(),(await p.innerText('body')).slice(-230));console.error(issues);throw e}
  finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
