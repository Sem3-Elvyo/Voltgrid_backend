/* VoltGrid browser page. Plain JavaScript, no framework.
 * Every button calls the Java server (voltgrid.web.WebApp) with fetch() and draws the JSON answer.
 * Layout of this file: helpers -> API -> screens (one function per screen) -> actions -> start-up. */

// ------------------------------------------------------------------ small helpers
const $ = (sel, root = document) => root.querySelector(sel);
const view = () => $('#view');
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const money = n => (n < 0 ? '-' : '') + '₹' + Math.abs(Number(n || 0)).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const when = t => String(t || '').replace('T', ' ');
const stars = r => r > 0 ? '<span class="stars">' + '★'.repeat(Math.round(r)) + '☆'.repeat(5 - Math.round(r)) + '</span> ' + Number(r).toFixed(1) : '<span class="muted">no ratings</span>';

const STATUS_CLASS = { COMPLETED: 'good', SUCCESS: 'good', UNPAID: 'warn', FAILED: 'bad', REFUNDED: 'bad', STOPPED: 'info', ACTIVE: 'info', CANCELLED: 'bad' };
const badge = s => `<span class="badge ${STATUS_CLASS[s] || ''}">${esc(s)}</span>`;

let token = null, me = null, vehicles = [], currentView = null, pollTimer = null;
try { token = sessionStorage.getItem('vg_token'); } catch (e) { /* storage blocked: fine, user logs in again */ }

function toast(msg, bad) {
  if (!msg) return;
  const el = document.createElement('div');
  el.className = 'toast' + (bad ? ' bad' : '');
  el.textContent = msg;
  $('#toasts').appendChild(el);
  setTimeout(() => el.remove(), bad ? 6000 : 4000);
}

function openModal(html) { $('#modalBody').innerHTML = html; $('#modal').hidden = false; }
function closeModal() { $('#modal').hidden = true; $('#modalBody').innerHTML = ''; }

// ------------------------------------------------------------------ talking to the server
/** Every call is a POST with form fields. The login token travels in the X-Token header. */
async function api(path, params = {}, asText = false) {
  const body = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== null) body.append(k, v);
  const headers = { 'Content-Type': 'application/x-www-form-urlencoded' };
  if (token) headers['X-Token'] = token;
  const res = await fetch('/api' + path, { method: 'POST', headers, body });
  const text = await res.text();
  if (!res.ok) {
    let msg = text;
    try { msg = JSON.parse(text).error; } catch (e) { /* not JSON */ }
    if (res.status === 401 && token) { showAuth(); }
    throw new Error(msg || ('Error ' + res.status));
  }
  return asText ? text : JSON.parse(text);
}

/** Downloads a text answer (CSV or receipt) as a file. fetch() is used so the login token can be sent. */
async function download(path, params, filename) {
  const text = await api(path, params, true);
  const url = URL.createObjectURL(new Blob([text], { type: 'text/csv' }));
  const a = document.createElement('a');
  a.href = url; a.download = filename;
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  toast('Saved ' + filename);
}

/** Runs an async action; shows its error as a toast and keeps the button from being double-clicked. */
async function run(btn, fn) {
  if (btn) btn.disabled = true;
  try { return await fn(); }
  catch (e) { toast(e.message, true); }
  finally { if (btn && btn.isConnected) btn.disabled = false; }
}

const formData = form => Object.fromEntries(new FormData(form).entries());

// ------------------------------------------------------------------ navigation
const DRIVER_VIEWS = [['stations', 'Stations'], ['charge', 'Charge'], ['bookings', 'Bookings'], ['wallet', 'Wallet & payments'], ['history', 'History'], ['cars', 'My cars']];
const ADMIN_VIEWS = [['a_reports', 'Reports'], ['a_payments', 'Payments'], ['a_sessions', 'Sessions'], ['a_stations', 'Stations'], ['a_users', 'Users'], ['a_bookings', 'Bookings'], ['a_log', 'Activity log']];
const SCREENS = {};   // filled below: name -> function that draws the screen

function showAuth() {
  stopPoll(); token = null; me = null;
  try { sessionStorage.removeItem('vg_token'); } catch (e) { /* ignore */ }
  $('#app').hidden = true; $('#auth').hidden = false;
}

async function startApp() {
  await refreshMe();
  $('#auth').hidden = true; $('#app').hidden = false;
  const list = me.role === 'ADMIN' ? ADMIN_VIEWS : DRIVER_VIEWS;
  $('#nav').innerHTML = list.map(([id, label]) => `<button data-act="go" data-view="${id}">${esc(label)}</button>`).join('');
  $('#walletChip').hidden = me.role === 'ADMIN';
  go(list[0][0]);
}

async function refreshMe() {
  const r = await api('/me');
  me = r.user; vehicles = r.vehicles;
  $('#userName').textContent = me.name + (me.role === 'ADMIN' ? ' (admin)' : '');
  $('#walletChip').textContent = '💳 ' + money(me.wallet);
}

function go(name, arg) {
  stopPoll();
  currentView = name;
  document.querySelectorAll('#nav button').forEach(b => b.classList.toggle('on', b.dataset.view === name));
  view().innerHTML = '<p class="empty">Loading...</p>';
  Promise.resolve(SCREENS[name](arg)).catch(e => { view().innerHTML = `<p class="error">${esc(e.message)}</p>`; });
}
const reload = () => go(currentView);

function stopPoll() { if (pollTimer) { clearInterval(pollTimer); pollTimer = null; } }

function pager(page, size, total, act) {
  const pages = Math.max(1, Math.ceil(total / size));
  return `<div class="pager"><button class="btn small" data-act="${act}" data-page="${page - 1}" ${page <= 1 ? 'disabled' : ''}>Previous</button>
    <span class="muted">Page ${page} of ${pages} (${total} items)</span>
    <button class="btn small" data-act="${act}" data-page="${page + 1}" ${page >= pages ? 'disabled' : ''}>Next</button></div>`;
}

function bars(items, fmt = money) {
  if (!items.length) return '<p class="empty">No data yet.</p>';
  const max = Math.max(...items.map(i => i.value), 1);
  return '<div class="bars">' + items.map(i => `<div class="bar"><span class="lbl" title="${esc(i.label)}">${esc(i.label)}</span>
    <span class="track"><span class="fill" style="display:block;width:${(i.value / max * 100).toFixed(1)}%"></span></span><span class="val">${fmt(i.value)}</span></div>`).join('') + '</div>';
}

function hoursChart(hours) {
  const max = Math.max(...hours, 1);
  return '<div class="hours">' + hours.map((n, h) => `<i title="${h}:00 - ${n} session(s)" style="height:${Math.max(2, n / max * 100)}%"></i>`).join('') +
    '</div><div class="hours-axis"><span>0h</span><span>6h</span><span>12h</span><span>18h</span><span>23h</span></div>';
}

const carOptions = () => vehicles.map(v => `<option value="${v.id}">${esc(v.model)} (${esc(v.plate)}, ${v.soc}%)</option>`).join('');

// ------------------------------------------------------------------ payment form (used by top-up and pay-later)
/** methods: array like ['UPI','CARD'] (add 'WALLET' for pay-later). The form fields are read back by payParams(). */
function payFormHtml(methods, id) {
  const names = { UPI: 'UPI', CARD: 'Card', WALLET: 'Wallet' };
  return `<div class="seg" data-paymethods="${id}">${methods.map((m, i) => `<button type="button" class="${i ? '' : 'on'}" data-act="payMethod" data-method="${m}" data-form="${id}">${names[m]}</button>`).join('')}</div>
    <input type="hidden" name="method" value="${methods[0]}">
    <div data-pane="UPI" ${methods[0] === 'UPI' ? '' : 'hidden'}>
      <label>UPI id <input name="upiId" placeholder="name@bank" autocomplete="off"></label>
      <div class="hint">Demo: any id like <code>ravi@upi</code> works. An id starting with <code>fail</code> is declined.</div>
    </div>
    <div data-pane="CARD" ${methods[0] === 'CARD' ? '' : 'hidden'}>
      <label>Card number <input name="cardNumber" inputmode="numeric" placeholder="4242 4242 4242 4242" autocomplete="off" maxlength="23" data-fmt="card"></label>
      <div class="row"><label>Expiry <input name="expiry" placeholder="MM/YY" maxlength="5" autocomplete="off" data-fmt="expiry"></label>
      <label>CVV <input name="cvv" inputmode="numeric" maxlength="3" autocomplete="off" type="password"></label></div>
      <div class="hint">Demo: <code>4242 4242 4242 4242</code> works, <code>4000 0000 0000 0002</code> is declined. Card numbers are never stored.</div>
    </div>
    <div data-pane="WALLET" ${methods[0] === 'WALLET' ? '' : 'hidden'}><div class="hint">The amount is taken from your wallet balance.</div></div>`;
}

// ------------------------------------------------------------------ SCREENS: driver
SCREENS.stations = async () => {
  view().innerHTML = `<div class="page-head"><h2>Stations</h2></div>
  <div class="card"><form data-form="stationFilter" class="row tight">
    <label>Search <input name="q" placeholder="name or city"></label>
    <label>City <select name="city"><option value="">All cities</option></select></label>
    <label>Type <select name="type"><option value="">AC + DC</option><option>AC</option><option>DC</option></select></label>
    <label>Sort by <select name="sort"><option value="distance">Nearest</option><option value="furthest">Furthest</option><option value="name">Name</option><option value="price">Cheapest</option><option value="power">Fastest</option><option value="rating">Best rated</option></select></label>
    <button class="btn primary" style="margin-bottom:.7rem">Show</button>
  </form></div>
  <div class="card"><h3>Best station for my car</h3>
    ${vehicles.length ? `<form data-form="picks" class="row tight">
      <label>Car <select name="vehicleId">${carOptions()}</select></label>
      <label>Tariff <select name="plan"><option value="1">Flat price</option><option value="2">Peak / off-peak</option></select></label>
      <label>Hour <input name="hour" type="number" min="0" max="23" value="${new Date().getHours()}"></label>
      <button class="btn primary" style="margin-bottom:.7rem" name="what" value="recommend">Recommend</button>
      <button class="btn" style="margin-bottom:.7rem" name="what" value="estimate">Cost estimate</button>
    </form><div id="picks"></div>` : '<p class="muted">Add a car in "My cars" to get recommendations and cost estimates.</p>'}
  </div>
  <div id="stationList" class="grid" style="margin-top:1rem"></div>`;
  await loadStations({});
};

async function loadStations(f) {
  const r = await api('/stations', f);
  const sel = $('select[name=city]');
  if (sel && sel.options.length === 1) r.cities.forEach(c => sel.add(new Option(c, c)));
  if (sel && f.city) sel.value = f.city;
  $('#stationList').innerHTML = r.stations.length ? r.stations.map(stationCard).join('') : '<p class="empty">No station matches.</p>';
}

function stationCard(s) {
  return `<div class="card station"><h3><span>${esc(s.name)}</span><span class="badge ${s.type === 'DC' ? 'warn' : 'info'}">${esc(s.type)}</span></h3>
    <div class="muted">${esc(s.city)} &middot; ${s.distanceKm} km &middot; ${stars(s.rating)} (${s.reviews})</div>
    <dl class="kv"><dt>Plug</dt><dd>${esc(s.plug)}</dd><dt>Power</dt><dd>${s.powerKw} kW</dd><dt>Price</dt><dd>${money(s.price)} / kWh</dd>
    <dt>Free ports</dt><dd>${s.available ? `${s.free} of ${s.ports}` : '<span class="badge bad">unavailable</span>'}</dd></dl>
    <div class="actions"><button class="btn small" data-act="stationDetail" data-id="${s.id}">Details &amp; reviews</button>
    <button class="btn small" data-act="bookHere" data-id="${s.id}">Book</button>
    <button class="btn small primary" data-act="chargeHere" data-id="${s.id}" ${s.available && s.free > 0 ? '' : 'disabled'}>Charge here</button></div></div>`;
}

SCREENS.charge = async (stationId) => {
  const status = await api('/charge/status');
  if (status.running) return drawCharging(status);
  const [st, w] = await Promise.all([api('/stations', {}), api('/wallet')]);
  let note = '';
  if (status.message) { note = `<div class="hint">${esc(status.message)}</div>`; await refreshMe(); }
  view().innerHTML = `<div class="page-head"><h2>Start charging</h2></div>${note}
  <div class="card" style="max-width:560px">${vehicles.length ? `<form data-form="startCharge">
    <label>Car <select name="vehicleId">${carOptions()}</select></label>
    <label>Station <select name="stationId">${st.stations.filter(s => s.available).map(s => `<option value="${s.id}" ${String(s.id) === String(stationId) ? 'selected' : ''}>${esc(s.name)} - ${esc(s.city)} (${s.free}/${s.ports} free, ${money(s.price)}/kWh)</option>`).join('')}</select></label>
    <div class="row"><label>Charge up to (%) <input name="target" type="number" min="1" max="100" value="80" required></label>
    <label>Tariff <select name="plan"><option value="1">Flat price</option><option value="2">Peak / off-peak</option></select></label></div>
    <label>Promo code (optional) <input name="promo" list="promoList" placeholder="e.g. WELCOME10" autocomplete="off"></label>
    <datalist id="promoList">${w.promoCodes.map(c => `<option value="${esc(c)}">`).join('')}</datalist>
    <div class="hint">You are on the <b>${esc(w.tier)}</b> tier (${w.tierPercent}% off). The better of your promo code and your tier discount is applied, not both. Wallet: <b>${money(w.balance)}</b>. If the wallet is too low when charging ends, the session is saved as UNPAID and you can pay it later.</div>
    <button class="btn primary">Start charging</button></form>` : '<p class="muted">Add a car in "My cars" first.</p>'}</div>`;
};

function drawCharging(s) {
  view().innerHTML = `<div class="page-head"><h2>Charging now</h2></div>
  <div class="card" style="max-width:560px">
    <div class="muted">${esc(s.car)} at ${esc(s.station)}</div>
    <div class="big-num" id="chSoc">${s.soc.toFixed(1)}%</div>
    <div class="progress"><div id="chBar" style="width:${s.soc}%"></div></div>
    <dl class="kv"><dt>Target</dt><dd>${s.target}%</dd><dt>Energy</dt><dd id="chKwh">${s.kwh.toFixed(2)} kWh</dd><dt>Cost so far</dt><dd id="chCost">${money(s.cost)}</dd>
    <dt>Price</dt><dd>${money(s.price)} / kWh</dd></dl>
    <div class="actions"><button class="btn danger" data-act="stopCharge">Stop charging</button></div></div>`;
  pollTimer = setInterval(async () => {
    try {
      const r = await api('/charge/status');
      if (!r.running) { stopPoll(); if (r.message) toast(r.message); await refreshMe(); go('charge'); return; }
      $('#chSoc').textContent = r.soc.toFixed(1) + '%'; $('#chBar').style.width = r.soc + '%';
      $('#chKwh').textContent = r.kwh.toFixed(2) + ' kWh'; $('#chCost').textContent = money(r.cost);
    } catch (e) { stopPoll(); }
  }, 1000);
}

SCREENS.bookings = async () => {
  const [list, st] = await Promise.all([api('/bookings'), api('/stations', {})]);
  view().innerHTML = `<div class="page-head"><h2>Bookings</h2></div><div class="grid two">
  <div class="card"><h3>New reservation</h3><form data-form="book">
    <label>Station <select name="stationId">${st.stations.filter(s => s.available).map(s => `<option value="${s.id}">${esc(s.name)} (${esc(s.city)})</option>`).join('')}</select></label>
    <div class="row"><label>Start <input name="start" type="datetime-local" required></label>
    <label>Minutes <input name="minutes" type="number" min="15" max="240" value="45" required></label></div>
    <button class="btn primary">Reserve</button></form></div>
  <div class="card"><h3>My upcoming reservations</h3>${list.length ? tableOf(['Station', 'Start', 'End', 'Status', ''], list.map(b =>
    [esc(b.station), when(b.start), when(b.end), badge(b.status), b.status === 'ACTIVE' ? `<button class="btn small danger" data-act="cancelBooking" data-id="${b.id}">Cancel</button>` : '']), [4]) : '<p class="empty">No reservations.</p>'}</div></div>`;
};

function tableOf(head, rows, numCols = []) {
  return `<div class="table-wrap"><table><thead><tr>${head.map((h, i) => `<th class="${numCols.includes(i) ? 'num' : ''}">${h}</th>`).join('')}</tr></thead><tbody>` +
    rows.map(r => '<tr>' + r.map((c, i) => `<td class="${numCols.includes(i) ? 'num' : ''}">${c}</td>`).join('') + '</tr>').join('') + '</tbody></table></div>';
}

// ---- wallet and payments
SCREENS.wallet = async () => {
  const [w, pays] = await Promise.all([api('/wallet'), api('/payments', { page: 1, size: 10 })]);
  await refreshMe();
  view().innerHTML = `<div class="page-head"><h2>Wallet &amp; payments</h2></div>
  <div class="stats"><div class="stat"><b>${money(w.balance)}</b><span>Wallet balance</span></div>
    <div class="stat"><b>${esc(w.tier)}</b><span>Member tier (${w.tierPercent}% off charging)</span></div>
    <div class="stat"><b>${w.unpaid.length}</b><span>Unpaid sessions</span></div></div>
  ${w.unpaid.length ? `<div class="card"><h3>Sessions waiting for payment</h3>${tableOf(['#', 'Date', 'Station', 'Cost', ''], w.unpaid.map(r =>
    [r.id, when(r.date), esc(r.station), money(r.cost), `<button class="btn small primary" data-act="payDialog" data-id="${r.id}" data-cost="${r.cost}">Pay now</button>`]), [3])}</div>` : ''}
  <div class="grid two" style="margin-top:1rem">
    <div class="card"><h3>Add money</h3><form data-form="topup">
      <label>Amount (${money(w.minTopup)} - ${money(w.maxTopup)}) <input name="amount" type="number" min="${w.minTopup}" max="${w.maxTopup}" step="1" value="500" required></label>
      ${payFormHtml(['UPI', 'CARD'], 'topup')}
      <button class="btn primary">Pay &amp; add to wallet</button></form></div>
    <div class="card"><h3>Wallet transactions</h3>${w.transactions.length ? tableOf(['Time', 'Type', 'Amount', 'Balance', 'Note'], w.transactions.slice(0, 12).map(t =>
      [when(t.time), esc(t.type), `<span class="${t.amount < 0 ? 'neg' : 'pos'}">${money(t.amount)}</span>`, money(t.balance), esc(t.note)]), [2, 3]) : '<p class="empty">Nothing yet.</p>'}</div></div>
  <div class="card" style="margin-top:1rem"><h3>My payments</h3><p class="muted small-text">Every payment has a receipt number. Download its receipt as a CSV file at any time.</p>
    <div id="payList">${paymentRows(pays)}</div></div>`;
};

function paymentRows(r) {
  if (!r.items.length) return '<p class="empty">No payments yet.</p>';
  return tableOf(['Receipt no.', 'Date', 'Type', 'Method', 'Paid with', 'Amount', 'Discount', 'Status', ''], r.items.map(p =>
    [esc(p.reference), when(p.time), esc(p.kind), esc(p.method), esc(p.detail), money(p.amount), p.discount ? money(p.discount) + (p.promo ? ' (' + esc(p.promo) + ')' : '') : '-', badge(p.status),
      `<button class="btn small" data-act="receiptCsv" data-ref="${esc(p.reference)}">CSV</button>`]), [5, 6]) + pager(r.page, r.size, r.total, 'paymentsPage');
}

SCREENS.history = async (page = 1) => {
  const r = await api('/history', { page, size: 8 });
  const st = r.stats;
  view().innerHTML = `<div class="page-head"><h2>Charging history</h2><button class="btn" data-act="historyCsv">Export CSV</button></div>
  <div class="stats"><div class="stat"><b>${st.sessions}</b><span>Sessions</span></div><div class="stat"><b>${st.kwh.toFixed(1)}</b><span>kWh charged</span></div>
    <div class="stat"><b>${money(st.cost)}</b><span>Total spent</span></div><div class="stat"><b>${money(st.costPerKwh)}</b><span>Average per kWh</span></div>
    <div class="stat"><b style="font-size:1.05rem">${esc(st.favourite || '-')}</b><span>Favourite station</span></div></div>
  <div class="grid two"><div class="card"><h3>Sessions</h3>${r.items.length ? tableOf(['#', 'Date', 'Station', 'Car', 'kWh', 'Cost', 'Status', ''], r.items.map(s =>
    [s.id, when(s.date), esc(s.station), esc(s.car), s.kwh.toFixed(2), money(s.cost), badge(s.status),
      s.status === 'UNPAID' ? `<button class="btn small primary" data-act="go" data-view="wallet">Pay</button>` : `<button class="btn small" data-act="receiptTxt" data-id="${s.id}">Receipt</button>`]), [4, 5]) + pager(page, r.size, r.total, 'historyPage') : '<p class="empty">No sessions yet.</p>'}</div>
  <div class="card"><h3>When I charge</h3>${hoursChart(st.hours)}</div></div>`;
};

SCREENS.cars = async () => {
  await refreshMe();
  view().innerHTML = `<div class="page-head"><h2>My cars</h2></div><div class="grid two">
  <div class="card"><h3>Garage</h3>${vehicles.length ? tableOf(['Model', 'Plate', 'Battery', 'Max kW', 'Charge', ''], vehicles.map(v =>
    [esc(v.model), esc(v.plate), v.batteryKwh + ' kWh', v.maxKw, v.soc + '%', `<button class="btn small danger" data-act="removeCar" data-id="${v.id}">Remove</button>`]), [2, 3, 4]) : '<p class="empty">No cars yet.</p>'}</div>
  <div class="card"><h3>Add a car</h3><form data-form="addCar">
    <div class="row"><label>Model <input name="model" required></label><label>Plate <input name="plate" required placeholder="MH12AB1234"></label></div>
    <div class="row"><label>Battery (kWh) <input name="battery" type="number" step="0.1" min="5" required></label><label>Max charge speed (kW) <input name="maxKw" type="number" step="0.1" min="3" required></label>
    <label>Current charge (%) <input name="soc" type="number" min="0" max="100" value="50" required></label></div>
    <button class="btn primary">Add car</button></form></div></div>`;
};

// ------------------------------------------------------------------ SCREENS: admin
SCREENS.a_reports = async () => {
  const r = await api('/admin/reports');
  view().innerHTML = `<div class="page-head"><h2>Reports</h2></div>
  <div class="stats"><div class="stat"><b>${r.sessions}</b><span>Sessions</span></div><div class="stat"><b>${r.kwh.toFixed(1)}</b><span>kWh delivered</span></div>
    <div class="stat"><b>${money(r.revenue)}</b><span>Revenue</span></div></div>
  <div class="grid two"><div class="card"><h3>Revenue by station</h3>${bars(r.revenueByStation)}</div>
    <div class="card"><h3>Top spenders</h3>${bars(r.topSpenders)}</div>
    <div class="card"><h3>Sessions by status</h3>${bars(Object.entries(r.status).map(([label, value]) => ({ label, value })), v => v)}</div>
    <div class="card"><h3>Busy hours</h3>${hoursChart(r.hours)}</div></div>`;
};

SCREENS.a_payments = async (page = 1) => {
  const r = await api('/admin/payments', { page, size: 12 });
  view().innerHTML = `<div class="page-head"><h2>Payments report</h2><button class="btn" data-act="paymentsCsv">Export all to CSV</button></div>
  <div class="stats"><div class="stat"><b>${r.total}</b><span>Payments</span></div><div class="stat"><b>${r.failed}</b><span>Failed (declined)</span></div>
    <div class="stat"><b>${money(r.refunded)}</b><span>Refunded</span></div><div class="stat"><b>${money(r.discounts)}</b><span>Discounts given</span></div></div>
  <div class="card"><h3>Money collected by method</h3>${bars(r.byMethod)}</div>
  <div class="card"><h3>All payments</h3>${r.items.length ? tableOf(['Receipt no.', 'Date', 'Customer', 'Type', 'Method', 'Session', 'Amount', 'Discount', 'Status', ''], r.items.map(p =>
    [esc(p.reference), when(p.time), esc(p.user), esc(p.kind), esc(p.method), p.sessionId || '-', money(p.amount), p.discount ? money(p.discount) : '-', badge(p.status),
      `<button class="btn small" data-act="receiptCsv" data-ref="${esc(p.reference)}">CSV</button>`]), [6, 7]) + pager(page, r.size, r.total, 'adminPaymentsPage') : '<p class="empty">No payments.</p>'}</div>`;
};

SCREENS.a_sessions = async (page = 1) => {
  const r = await api('/admin/sessions', { page, size: 12 });
  view().innerHTML = `<div class="page-head"><h2>Sessions &amp; refunds</h2></div><div class="card">
  <p class="muted small-text">A refund gives the session cost back to the driver's wallet. Unpaid and already refunded sessions cannot be refunded.</p>
  ${tableOf(['#', 'Date', 'Driver', 'Station', 'kWh', 'Cost', 'Status', ''], r.items.map(s => [s.id, when(s.date), esc(s.user), esc(s.station), s.kwh.toFixed(2), money(s.cost), badge(s.status),
    (s.status === 'UNPAID' || s.status === 'REFUNDED') ? '' : `<button class="btn small danger" data-act="refund" data-id="${s.id}" data-cost="${s.cost}" data-user="${esc(s.user)}">Refund</button>`]), [4, 5]) +
  pager(page, r.size, r.total, 'adminSessionsPage')}</div>`;
};

SCREENS.a_stations = async () => {
  const r = await api('/stations', { sort: 'name' });
  view().innerHTML = `<div class="page-head"><h2>Manage stations</h2></div><div class="grid two">
  <div class="card"><h3>Add a station</h3><form data-form="addStation">
    <label>Name <input name="name" required></label><div class="row"><label>City <input name="city" required></label>
    <label>Type <select name="type"><option>AC</option><option>DC</option></select></label></div>
    <div class="row"><label>Ports <input name="ports" type="number" min="1" value="2" required></label><label>Power (kW) <input name="power" type="number" step="0.1" required></label>
    <label>Price per kWh <input name="price" type="number" step="0.01" required></label><label>Distance (km) <input name="distance" type="number" step="0.1" required></label></div>
    <button class="btn primary">Add station</button></form></div>
  <div class="card"><h3>Stations (${r.stations.length})</h3>${tableOf(['Name', 'City', 'Type', 'Price / kWh', 'Open', ''], r.stations.map(s => [esc(s.name), esc(s.city), esc(s.type),
    `<input form="none" style="width:5.5rem;margin:0;display:inline-block" type="number" step="0.01" value="${s.price}" data-price="${s.id}">`,
    `<input form="none" style="width:auto;margin:0;display:inline-block" type="checkbox" ${s.available ? 'checked' : ''} data-open="${s.id}">`,
    `<button class="btn small" data-act="saveStation" data-id="${s.id}">Save</button> <button class="btn small danger" data-act="deleteStation" data-id="${s.id}" data-name="${esc(s.name)}">Delete</button>`]), [3])}</div></div>`;
};

SCREENS.a_users = async () => {
  const u = await api('/admin/users');
  view().innerHTML = `<div class="page-head"><h2>Users</h2></div><div class="card">${tableOf(['#', 'Name', 'Email', 'City', 'Role', 'Wallet'], u.map(x =>
    [x.id, esc(x.name), esc(x.email), esc(x.city), esc(x.role), money(x.wallet)]), [5])}</div>`;
};

SCREENS.a_bookings = async () => {
  const b = await api('/admin/bookings');
  view().innerHTML = `<div class="page-head"><h2>Upcoming bookings</h2></div><div class="card">${b.length ? tableOf(['Driver', 'Station', 'Start', 'End', 'Status'], b.map(x =>
    [esc(x.userName), esc(x.station), when(x.start), when(x.end), badge(x.status)])) : '<p class="empty">No upcoming bookings.</p>'}</div>`;
};

SCREENS.a_log = async () => {
  const l = await api('/admin/log');
  view().innerHTML = `<div class="page-head"><h2>Activity log</h2></div><div class="card">${tableOf(['Time', 'User', 'Action', 'Details'], l.map(x =>
    [when(x.time), esc(x.user), esc(x.action), esc(x.details)]))}</div>`;
};

// ------------------------------------------------------------------ actions (buttons)
const ACTIONS = {
  authTab(d) {
    document.querySelectorAll('#authTabs .tab').forEach(t => t.classList.toggle('on', t.dataset.tab === d.tab));
    $('#loginForm').hidden = d.tab !== 'login'; $('#registerForm').hidden = d.tab !== 'register'; $('#authError').textContent = '';
  },
  fillDemo(d) {
    const f = $('#loginForm');
    f.email.value = d.who === 'admin' ? 'admin@voltgrid.com' : 'demo@voltgrid.com';
    f.password.value = d.who === 'admin' ? 'admin123' : 'demo123';
  },
  go(d) { go(d.view); },
  closeModal,
  async logout(d, btn) { await run(btn, async () => { try { await api('/logout'); } catch (e) { /* ignore */ } showAuth(); }); },

  payMethod(d, btn) {                                  // switch UPI / Card / Wallet panes inside a payment form
    const form = btn.closest('form');
    form.querySelectorAll('[data-paymethods] button').forEach(b => b.classList.toggle('on', b === btn));
    form.elements.method.value = d.method;
    form.querySelectorAll('[data-pane]').forEach(p => p.hidden = p.dataset.pane !== d.method);
  },

  async stationDetail(d) {
    const r = await api('/station', { id: d.id });
    const s = r.station;
    openModal(`<h2>${esc(s.name)}</h2><div class="muted">${esc(s.city)} &middot; ${esc(s.type)} &middot; ${esc(s.plug)} &middot; ${s.powerKw} kW &middot; ${money(s.price)}/kWh</div>
      <p>${stars(s.rating)} (${s.reviews} reviews)</p>
      <h3>Reviews</h3>${r.reviews.length ? r.reviews.map(v => `<p><span class="stars">${'★'.repeat(v.rating)}</span> <b>${esc(v.user)}</b> <span class="muted small-text">${when(v.time)}</span><br>${esc(v.comment)}</p>`).join('') : '<p class="muted">No reviews yet.</p>'}
      <h3>Add your review</h3><form data-form="review"><input type="hidden" name="stationId" value="${s.id}">
        <div class="row"><label>Stars <select name="rating"><option>5</option><option>4</option><option>3</option><option>2</option><option>1</option></select></label></div>
        <label>Comment <input name="comment" maxlength="200"></label><button class="btn primary">Post review</button></form>`);
  },
  chargeHere(d) { go('charge', d.id); },
  async bookHere(d) {
    const st = await api('/station', { id: d.id });
    openModal(`<h2>Book ${esc(st.station.name)}</h2><form data-form="book"><input type="hidden" name="stationId" value="${d.id}">
      <div class="row"><label>Start <input name="start" type="datetime-local" required></label><label>Minutes <input name="minutes" type="number" min="15" max="240" value="45" required></label></div>
      <button class="btn primary">Reserve</button></form>`);
  },
  async cancelBooking(d, btn) { await run(btn, async () => { await api('/cancel', { id: d.id }); toast('Reservation cancelled.'); reload(); }); },
  async stopCharge(d, btn) {
    await run(btn, async () => {
      stopPoll();
      const r = await api('/charge/stop');
      toast(r.message); await refreshMe(); go('charge');
    });
  },

  async payDialog(d) {
    openModal(`<h2>Pay for session #${esc(d.id)}</h2><p>Amount due: <b>${money(d.cost)}</b></p>
      <form data-form="payUnpaid"><input type="hidden" name="sessionId" value="${esc(d.id)}">${payFormHtml(['WALLET', 'UPI', 'CARD'], 'payUnpaid')}
      <button class="btn primary">Pay ${money(d.cost)}</button></form>`);
  },
  async receiptCsv(d, btn) { await run(btn, () => download('/payment/receipt.csv', { ref: d.ref }, 'payment_' + d.ref + '.csv')); },
  async receiptTxt(d, btn) { await run(btn, async () => { openModal('<h2>Receipt</h2><pre class="receipt">' + esc(await api('/receipt', { id: d.id }, true)) + '</pre>'); }); },
  async historyCsv(d, btn) { await run(btn, () => download('/history.csv', {}, 'my_history.csv')); },
  paymentsPage(d) { api('/payments', { page: d.page, size: 10 }).then(r => { $('#payList').innerHTML = paymentRows(r); }).catch(e => toast(e.message, true)); },
  historyPage(d) { SCREENS.history(Number(d.page)); },
  adminPaymentsPage(d) { SCREENS.a_payments(Number(d.page)); },
  adminSessionsPage(d) { SCREENS.a_sessions(Number(d.page)); },

  async removeCar(d, btn) { if (confirm('Remove this car?')) await run(btn, async () => { await api('/vehicle/remove', { id: d.id }); toast('Car removed.'); reload(); }); },

  async paymentsCsv(d, btn) { await run(btn, () => download('/admin/payments.csv', {}, 'payments.csv')); },
  async refund(d, btn) {
    if (!confirm(`Refund ${money(d.cost)} to ${d.user}'s wallet for session #${d.id}?`)) return;
    await run(btn, async () => { const r = await api('/admin/refund', { sessionId: d.id }); toast('Refunded ' + money(r.payment.amount) + '. Receipt ' + r.payment.reference); reload(); });
  },
  async saveStation(d, btn) {
    const price = $(`[data-price="${d.id}"]`).value, open = $(`[data-open="${d.id}"]`).checked;
    await run(btn, async () => { await api('/admin/station/update', { id: d.id, price, available: open }); toast('Station updated.'); });
  },
  async deleteStation(d, btn) {
    if (confirm('Delete ' + d.name + '? Its past sessions are kept.')) await run(btn, async () => { await api('/admin/station/delete', { id: d.id }); toast('Station deleted.'); reload(); });
  },
};

document.addEventListener('click', e => {
  const el = e.target.closest('[data-act]');
  if (!el) return;
  const fn = ACTIONS[el.dataset.act];
  if (fn) { e.preventDefault(); fn(el.dataset, el); }
});
$('#modal').addEventListener('mousedown', e => { if (e.target.id === 'modal') closeModal(); });
document.addEventListener('keydown', e => { if (e.key === 'Escape') closeModal(); });

// card number and expiry get spaces / slash as the user types
document.addEventListener('input', e => {
  const t = e.target;
  if (t.dataset && t.dataset.fmt === 'card') t.value = t.value.replace(/\D/g, '').slice(0, 16).replace(/(.{4})/g, '$1 ').trim();
  if (t.dataset && t.dataset.fmt === 'expiry') { const d = t.value.replace(/\D/g, '').slice(0, 4); t.value = d.length > 2 ? d.slice(0, 2) + '/' + d.slice(2) : d; }
});

// ------------------------------------------------------------------ forms
const FORMS = {
  async login(f) {
    const r = await api('/login', formData(f));
    token = r.token;
    try { sessionStorage.setItem('vg_token', token); } catch (e) { /* ignore */ }
    await startApp();
  },
  async register(f) {
    const r = await api('/register', formData(f));
    token = r.token;
    try { sessionStorage.setItem('vg_token', token); } catch (e) { /* ignore */ }
    await startApp();
  },
  async stationFilter(f) { await loadStations(formData(f)); },
  async picks(f, ev) {
    const d = formData(f);
    const what = ev.submitter ? ev.submitter.value : 'recommend';
    const box = $('#picks');
    if (what === 'estimate') {
      const r = await api('/estimate', d);
      box.innerHTML = `<p class="muted small-text">${esc(r.plan)} &middot; cost to reach 50% / 80% / 100% at hour ${esc(d.hour)}</p>` +
        tableOf(['Station', 'To 50%', 'To 80%', 'To 100%'], r.rows.map(x => [esc(x.name), money(x.to50), money(x.to80), money(x.to100)]), [1, 2, 3]);
    } else {
      const r = await api('/recommend', d);
      box.innerHTML = r.length ? '<div class="grid">' + r.map((x, i) => `<div class="card"><h3>#${i + 1} ${esc(x.station.name)}</h3><div class="muted">${esc(x.station.city)} &middot; score ${x.score.toFixed(1)}</div>
        <p class="small-text">${Object.entries(x.points).map(([k, v]) => `<span class="badge">${esc(k)} ${Number(v).toFixed(1)}</span>`).join(' ')}</p>
        <div class="actions"><button class="btn small primary" data-act="chargeHere" data-id="${x.station.id}">Charge here</button></div></div>`).join('') + '</div>' : '<p class="empty">No suitable station.</p>';
    }
  },
  async startCharge(f) { await api('/charge/start', formData(f)); toast('Charging started.'); go('charge'); },
  async book(f) { await api('/book', formData(f)); closeModal(); toast('Reservation saved.'); if (currentView === 'bookings') reload(); },
  async review(f) { await api('/review', formData(f)); closeModal(); toast('Thanks for your review!'); loadStations({}).catch(() => { }); },
  async topup(f) {
    const r = await api('/wallet/topup', formData(f));
    toast('Payment successful. Receipt ' + r.payment.reference);
    reload();
  },
  async payUnpaid(f) {
    const r = await api('/pay/unpaid', formData(f));
    closeModal(); toast('Paid ' + money(r.payment.amount) + '. Receipt ' + r.payment.reference);
    reload();
  },
  async addCar(f) { await api('/vehicle/add', formData(f)); toast('Car added.'); reload(); },
  async addStation(f) { await api('/admin/station/add', formData(f)); toast('Station added.'); reload(); },
};

document.addEventListener('submit', async e => {
  const f = e.target.closest('form[data-form]');
  if (!f) return;
  e.preventDefault();
  const fn = FORMS[f.dataset.form];
  if (!fn) return;
  const btn = e.submitter || f.querySelector('button:not([type=button])');
  const inAuth = f.id === 'loginForm' || f.id === 'registerForm';
  if (inAuth) $('#authError').textContent = '';
  if (btn) btn.disabled = true;
  try { await fn(f, e); }
  catch (err) {
    if (inAuth) $('#authError').textContent = err.message;
    else toast(err.message, true);
    // a declined payment still created a FAILED row: refresh the payments list so the driver can see it
    if (f.dataset.form === 'topup' || f.dataset.form === 'payUnpaid') { api('/payments', { page: 1, size: 10 }).then(r => { const box = $('#payList'); if (box) box.innerHTML = paymentRows(r); }).catch(() => { }); }
  } finally { if (btn && btn.isConnected) btn.disabled = false; }
});

// ------------------------------------------------------------------ start
(async function init() {
  if (!token) return showAuth();
  try { await startApp(); } catch (e) { showAuth(); }
})();
