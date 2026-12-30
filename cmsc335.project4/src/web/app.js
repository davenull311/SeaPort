import {berth, profile} from './harbor.js';

// Only these fixed SVG paths and the app's own template strings are markup.
// Every field originating in a world file passes through escapeText first.
const paths = {
  grid:'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
  book:'M3 5q5-3 9 0 4-3 9 0v15q-5-3-9 0-4-3-9 0zM12 5v15',
  pulse:'M2 12h5l3-9 4 18 3-9h5',
  upload:'M12 16V3M7 8l5-5 5 5M3 15v5h18v-5',
  down:'M6 9l6 6 6-6', right:'M9 6l6 6-6 6',
  clock:'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M12 6v6l4 2',
  reset:'M3 10a9 9 0 1 1 2 8M3 4v6h6',
  pause:'M8 5v14M16 5v14', play:'M6 4v16l13-8z', x:'M6 6l12 12M6 18 18 6',
  anchor:'M15 5a3 3 0 1 1-6 0 3 3 0 1 1 6 0M12 8v14M7 11h10M2 15l3-2m-3 2 2 4M2 15q5 6 10 7 5-1 10-7m-3-2 3 2-2 4',
  ship:'M4 17l-2-5 10-4 10 4-2 5M12 8v9M6 10V5h12v5M12 5V2M2 20q2 2 5 0 2-2 5 0 3 2 5 0 3-2 5 0',
  search:'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0M16 16l5 5',
  people:'M15 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0M3 21v-2a6 5 0 0 1 6-5h4a6 5 0 0 1 6 5v2M18 5q6 3 0 7M20 15q3 1 3 6'
};
const icon = name => `<svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none"
  stroke="currentColor" stroke-width="${name==='pause'?3.5:1.9}" stroke-linecap="round"
  stroke-linejoin="round"><path d="${paths[name]}"/></svg>`;
document.querySelectorAll('[data-icon]').forEach(el => el.innerHTML = icon(el.dataset.icon));

const $ = id => document.getElementById(id);
const dialog = document.querySelector('dialog');
const escapeText = value => String(value).replaceAll('&','&amp;').replaceAll('<','&lt;')
  .replaceAll('>','&gt;').replaceAll('"','&quot;').replaceAll("'",'&#39;');
const label = item => item.name.replaceAll('_',' ');
const titleCase = word => word[0] + word.slice(1).toLowerCase();
const duration = ms => [3600000,60000,1000].map((divisor,i) =>
  String(Math.floor(ms/divisor) % (i?60:Infinity)).padStart(2,'0')).join(':');
const empty = message => `<p class="empty">${message}</p>`;
const byId = (list,id) => list.find(item => item.id === id);
const matches = (query,...fields) => fields.join(' ').toLowerCase().includes(query.trim().toLowerCase());
const named = item => `<button class="name" data-detail="${item.id}">${escapeText(label(item))}</button>`;
const requirements = job => Object.entries(job.needs).map(([skill,n])=> n>1?`${n} × ${skill}`:skill).join(', ') || 'None';
let state, port, selected, view = 'overview';

// Keep controls in place between polls. When a row must be replaced, restore
// keyboard focus by stable record/action, even if a filter changed its position.
const previous = new Map();
function update(id, html) {
  if (previous.get(id) === html) return;
  const node = $(id);
  const focus = node.contains(document.activeElement) ? document.activeElement.dataset : null;
  previous.set(id,html);
  node.innerHTML = html;
  if (focus) {
    const target = focus.detail ? `[data-detail="${focus.detail}"]` : `[data-job="${focus.job}"][data-action="${focus.action}"]`;
    node.querySelector(target)?.focus({preventScroll:true});
  }
}

// Serialize writes and polls. An older response must never overwrite the
// result of a newer command, including a world upload from this tab.
let pending = Promise.resolve();
let errorUntil = 0;
function request(route='state', body='') {
  const revision = state?.revision;
  pending = pending.then(async () => {
    try {
      const response = await fetch('/'+route, route==='state'?{}:{
        method:'POST', headers:{'X-World':String(revision)}, body
      });
      if (!response.ok) throw new Error(await response.text());
      const data = await response.json();
      if (data.revision !== state?.revision) {
        dialog.close();
        selected = null;
        update('ports', data.ports.map(p=>`<option value="${p.id}">${escapeText(label(p))} · #${p.id}</option>`).join(''));
        if (route !== 'reset') {
          $('ports').value = data.ports[0].id;
          $('find').value = $('status').value = $('query').value = '';
          $('kind').selectedIndex = $('scope').selectedIndex = 0;
          sortOptions();
        }
      }
      state = data;
      if (Date.now() >= errorUntil) $('error').hidden = true;
      render();
    } catch (error) {
      const message = error instanceof TypeError ? 'Connection lost. Check that SeaPort is running.' : error.message;
      if (dialog.open && $('fileError')) {
        $('fileError').textContent = message;
        $('fileError').hidden = false;
      } else {
        $('error').textContent = message;
        $('error').hidden = false;
        errorUntil = route === 'state' ? 0 : Date.now()+5000;
      }
    }
  });
  return pending;
}

// The toolbar follows the whole world. Switching the selected port is
// purely local to this tab and never changes the underlying clock.
function render() {
  if (!state) return;
  $('load').disabled = $('reset').disabled = false;
  port = byId(state.ports,Number($('ports').value)) || state.ports[0];
  $('title').textContent = label(port);
  $('clock').textContent = duration(state.elapsed);
  $('speed').value = state.speed;
  const held = !state.ports.some(p => p.ships.some(s => s.jobs.some(j => j.status==='RUNNING')));
  const status = state.complete?'Complete':state.paused?'Paused':held?'Idle':'Running';
  $('live').textContent = status;
  $('live').className = 'badge '+status.toLowerCase();
  $('play').disabled = state.complete;
  update('play', state.complete? 'Finished' : state.paused?icon('play')+' Resume':icon('pause')+' Pause');
  if (view === 'overview') overview();
  if (view === 'directory') directory();
  if (view === 'activity') update('events',state.events.filter(e=>e.port===port.id).map(event =>
    `<div class="event"><time>${duration(event.time)}</time>${escapeText(event.message)}</div>`).join('') || empty('No recent events at this port.'));
  if (selected) details(selected);
}

// Preserve the input order of the docks and the live FIFO order of arrivals.
// Empty berths still open a detail view even when all ships have departed.
function overview() {
  const {ships, docks, queue, crew} = port;
  const fleet = new Map(ships.map(ship=>[ship.id,ship]));
  $('occupied').textContent = `${docks.filter(d=>d.ship).length} of ${docks.length} occupied`;
  update('map',docks.map((dock,i)=>{
    const ship = fleet.get(dock.ship);
    return `<button data-detail="${ship?.id || dock.id}" title="${escapeText(label(dock))}">
      ${berth(ship,i)}<span class="tag"><b>${String(i+1).padStart(2,'0')}</b>
      <span>${ship?escapeText(label(ship)):'Available'}</span></span></button>`;
  }).join('') || empty('No berths at this port.'));
  $('waiting').textContent = queue.length;
  update('queue',queue.map((id,i)=>{
    const ship = fleet.get(id);
    return `<button class="row" data-detail="${id}"><b>${i+1}</b>${profile(ship,i)}
      <span><strong>${escapeText(label(ship))}</strong><span class="sub">${ship.type} · ${ship.length} m</span></span>
      <i>${icon('right')}</i></button>`;
  }).join('') || empty('No ships waiting.'));
  $('free').textContent = `${crew.filter(p=>!p.job).length} of ${crew.length} free`;
  const skills = new Map();
  for (const person of crew) {
    if (!skills.has(person.skill)) skills.set(person.skill,{free:0,total:0});
    const group = skills.get(person.skill);
    group.total++;
    if (!person.job) group.free++;
  }
  update('crew',[...skills].map(([skill,{free,total}])=>
    `<div class="line">${escapeText(skill)}<span><progress aria-label="Available ${escapeText(skill)}" max="${total}" value="${free}"></progress>${free} / ${total}</span></div>`
  ).join('') || empty('No workers in this port.'));
  jobs();
}

function jobButton(job,action,symbol) {
  const description = escapeText(titleCase(action)+' '+label(job)+' #'+job.id);
  return `<button class="action" data-job="${job.id}" data-action="${action}" aria-label="${description}" title="${description}">${icon(symbol)}</button>`;
}

function jobs() {
  if (!port) return;
  const percentages = [];
  const rows = port.ships.flatMap(ship=>ship.jobs.map(job=>{
    const status = titleCase(job.status);
    if ($('status').value && $('status').value!==status) return '';
    if (!matches($('find').value,job.id,job.name,label(job),label(ship),requirements(job))) return '';

    let actions = '';
    if (status==='Running') actions += jobButton(job,'pause','pause');
    if (status==='Paused') actions += jobButton(job,'resume','play');
    if (['Running','Paused','Waiting'].includes(status)) actions += jobButton(job,'cancel','x');
    const progress = Math.floor((job.duration-job.remaining)*100/job.duration);
    percentages.push(progress);
    return `<tr><td>${named(job)}</td><td>${named(ship)}</td>
      <td><span class="badge ${status.toLowerCase()}" title="${escapeText(job.reason)}">${status}</span></td>
      <td><span class="track"><progress aria-label="Progress" max="100" value="0"></progress><span></span></span></td>
      <td>${actions || '—'}</td></tr>`;
  })).join('');
  $('total').textContent = percentages.length;
  update('jobs',rows || '<tr><td colspan="5">No matching jobs</td></tr>');
  // Frequent ticks only change the meters. Do not tear down the buttons
  // between a pointer press and release or disturb a keyboard user's focus.
  $('jobs').querySelectorAll('progress').forEach((meter,index)=>{
    meter.value = percentages[index];
    meter.nextElementSibling.textContent = percentages[index]+'%';
  });
}

// The directory is an independent projection. Sort only this array, never
// the FIFO or worker lists used by the simulation.
function records(p) {
  const items = [];
  const positions = new Map(p.queue.map((id,i)=>[id,i]));
  function add(item,type,info,fields) {
    items.push({item,type,info,fields,port:p});
  }
  add(p,'Port',`${p.docks.length} berths`,{Ships:p.ships.length,Waiting:p.queue.length,Crew:p.crew.length});
  for (const dock of p.docks) {
    const ship = byId(p.ships,dock.ship);
    add(dock,'Dock',ship?label(ship):'Available',{Vessel:ship?label(ship):'Available'});
  }
  for (const ship of p.ships) {
    const position = positions.get(ship.id) ?? -1;
    const location = ship.dock?label(byId(p.docks,ship.dock)):position>=0?'Queue #'+(position+1):'Departed';
    add(ship,'Ship',ship.type+' · '+location,{
      Type:ship.type,Location:location,Weight:ship.weight,Length:ship.length+' m',
      Width:ship.width+' m',Draft:ship.draft+' m',...ship.manifest,
      Jobs:ship.jobs.map(label).join(', ') || 'None'
    });
    for (const job of ship.jobs) {
      add(job,'Job',label(ship)+' · '+titleCase(job.status),{
        Vessel:label(ship),Status:titleCase(job.status),Reason:job.reason || '—',
        Duration:job.duration/1000+' s',Remaining:job.remaining/1000+' s',
        Required:requirements(job),Assigned:job.workers.map(id=>label(byId(p.crew,id))).join(', ') || 'None'
      });
    }
  }
  for (const worker of p.crew) {
    add(worker,'Crew',worker.skill,{Skill:worker.skill,Assignment:worker.job?'Job #'+worker.job:'Available'});
  }
  return items;
}

function sortOptions() {
  const fields = ['Name','ID'];
  if (['Ships','Queue'].includes($('kind').value)) fields.push('Weight','Length','Width','Draft');
  $('sort').innerHTML = fields.map(f=>`<option value="${f.toLowerCase()}">By ${f.toLowerCase()}</option>`).join('');
}

function directory() {
  if (!port) return;
  const kind = $('kind').value, field = $('sort').value;
  const ports = $('scope').selectedIndex?state.ports:[port];
  const queued = new Set(ports.flatMap(p=>p.queue));
  const results = ports.flatMap(records).filter(({item,type})=>{
    const include = kind==='All records' || kind===type+'s' || kind===type ||
      (kind==='Queue' && queued.has(item.id));
    return include && matches($('query').value,item.name,label(item),item.id,item.skill || '',item.needs?requirements(item):'');
  });
  results.sort(({item:a},{item:b})=> field==='name'?label(a).localeCompare(label(b)):a[field]-b[field]);
  update('records',results.map(({item,type,info,port:p})=>
    `<tr><td>${named(item)}</td><td>#${item.id}</td><td>${type}</td><td>${escapeText(label(p))}</td>
    <td>${escapeText(['name','id'].includes(field)?info:info+' · '+field+' '+item[field])}</td></tr>`
  ).join('') || '<tr><td colspan="5">No matching records</td></tr>');
}

// Recompute from the latest snapshot so an open dialog can follow a
// handoff, a worker reassignment or a job finishing in another tab.
function details(id) {
  const record = state.ports.flatMap(records).find(r=>r.item.id===id);
  if (!record) return;
  selected = id;
  const {item,type,fields,port:p} = record;
  const values = {ID:'#'+id,Port:label(p),...fields};
  showDialog(type+' · '+label(item),'<dl>'+Object.entries(values).map(([key,value])=>
    `<dt>${escapeText(key)}</dt><dd>${escapeText(value)}</dd>`).join('')+'</dl>');
}

function showDialog(title, html) {
  $('dialogTitle').textContent = title;
  update('details',html);
  if (!dialog.open) dialog.showModal();
}

function tab(name) {
  view = name;
  document.querySelectorAll('[data-tab]').forEach(button=>{
    $(button.dataset.tab).hidden = button.dataset.tab!==name;
    if (!$(button.dataset.tab).hidden) button.setAttribute('aria-current','page');
    else button.removeAttribute('aria-current');
  });
  render();
}

document.addEventListener('click', event=>{
  const button = event.target.closest('button');
  if (!button) return;
  const {detail,job,action,tab:name} = button.dataset;
  if (detail) details(Number(detail));
  if (job) request('job',action+' '+job);
  if (name) tab(name);
});
$('close').onclick = ()=>dialog.close();
dialog.onclose = ()=>{ selected=null; };
$('ports').onchange = render;
$('play').onclick = ()=>request(state.paused?'resume':'pause');
$('speed').onchange = ()=>request('speed',$('speed').value);
$('find').oninput = $('status').onchange = jobs;
$('query').oninput = $('sort').onchange = $('scope').onchange = directory;
$('kind').onchange = ()=>{ sortOptions(); directory(); };
$('roster').onclick = ()=>{
  $('scope').selectedIndex=0;
  $('kind').value='Crew';
  $('query').value='';
  sortOptions();
  tab('directory');
  $('query').focus();
};
$('reset').onclick = ()=>{
  showDialog('Restart world?', '<p>All ports will return to their starting positions. Current progress will be lost.</p><button class="primary" id="restart">Restart</button>');
  $('restart').onclick = ()=>request('reset');
};
$('load').onclick = ()=>{
  showDialog('Load world',`<p>Choose a UTF-8 world file up to 256 KiB. Loading replaces the current simulation for all tabs.</p>
    <p><a href="/sample.txt" download>Download example file</a></p>
    <p id="fileError" class="error" role="alert" hidden></p>
    <input id="file" type="file" aria-label="World file" accept=".txt,.text,text/plain">
    <button class="primary" id="open" disabled>Load file</button> <button id="sample">Use example</button>`);
  $('file').value='';
  $('fileError').hidden=true;
  $('open').disabled=true;
  $('file').onchange = ()=>{ $('open').disabled=!$('file').files.length; };
  $('open').onclick = ()=>request('load',$('file').files[0]);
  $('sample').onclick = ()=>request('sample');
};

$('load').disabled = $('reset').disabled = $('play').disabled = true;
sortOptions();
// Schedule after completion to prevent overlapping polls on a slow machine.
async function poll() {
  await request();
  window.setTimeout(poll,document.hidden?3000:650);
}
poll();
