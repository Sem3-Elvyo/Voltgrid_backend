// MOCK of the VoltGrid API, only for testing the browser page without MySQL.
// It copies the JSON shapes written by voltgrid.web.JsonView / WebApp and the payment rules of PaymentService.
// It is NOT the real server: it proves the page works against the documented JSON, not that the Java works.
const http = require('http'), fs = require('fs'), path = require('path');
const WEB = process.argv[2], PORT = Number(process.argv[3] || 8099);
const now = () => new Date().toISOString().slice(0, 16);
let refN = 0;
const ref = () => 'VG2612121530' + String(++refN).padStart(4, '0');

const users = { 1: { id: 1, name: 'Demo Driver', email: 'demo@voltgrid.com', city: 'Pune', role: 'DRIVER', wallet: 1200 }, 2: { id: 2, name: 'Admin', email: 'admin@voltgrid.com', city: 'Pune', role: 'ADMIN', wallet: 0 } };
const pw = { 'demo@voltgrid.com': 'demo123', 'admin@voltgrid.com': 'admin123' };
const vehicles = [{ id: 1, model: 'Tata Nexon EV', plate: 'MH12AB1234', batteryKwh: 40, maxKw: 50, soc: 30 }];
const stations = [
  { id: 1, name: 'Volt Hub <b>Central</b>', city: 'Pune', type: 'DC', plug: 'CCS2', ports: 4, free: 3, charging: 1, booked: 0, powerKw: 60, price: 18, distanceKm: 2.5, available: true, rating: 4.4, reviews: 5 },
  { id: 2, name: 'GreenPlug Baner', city: 'Pune', type: 'AC', plug: 'Type 2', ports: 2, free: 2, charging: 0, booked: 0, powerKw: 7.4, price: 12, distanceKm: 5, available: true, rating: 0, reviews: 0 }];
let sessions = [
  { id: 10, date: '2026-12-01T10:00', user: 'Demo Driver', car: 'Tata Nexon EV', station: 'GreenPlug Baner', startSoc: 20, endSoc: 80, kwh: 24, cost: 288, status: 'COMPLETED' },
  { id: 11, date: '2026-12-05T18:00', user: 'Demo Driver', car: 'Tata Nexon EV', station: 'Volt Hub Central', startSoc: 10, endSoc: 90, kwh: 32, cost: 576, status: 'UNPAID' }];
let payments = [{ id: 1, reference: 'VG26120115300001', time: '2026-12-01T10:05', user: 'Demo Driver', sessionId: 10, kind: 'CHARGE', method: 'WALLET', detail: 'wallet', amount: 288, discount: 0, promo: '', status: 'SUCCESS' }];
let txns = [{ id: 1, time: '2026-12-01T10:05', type: 'CHARGE', amount: -288, balance: 1200, note: 'Charge at GreenPlug Baner' }];
const tokens = {};
let charging = null;

const luhn = d => { let s = 0, dbl = false; for (let i = d.length - 1; i >= 0; i--) { let x = +d[i]; if (dbl) { x *= 2; if (x > 9) x -= 9; } s += x; dbl = !dbl; } return s % 10 === 0; };
class Bad extends Error { constructor(m, s = 400) { super(m); this.status = s; } }

function checkPay(p, walletOk) {
  switch (p.method) {
    case 'WALLET': if (!walletOk) throw new Bad('You cannot top up the wallet from the wallet.'); return 'wallet';
    case 'UPI': if (!/^[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}$/.test((p.upiId || '').trim())) throw new Bad('UPI id must look like name@bank.'); return p.upiId.trim().toLowerCase();
    case 'CARD': { const d = (p.cardNumber || '').replace(/[ -]/g, ''); if (!/^\d{16}$/.test(d) || !luhn(d)) throw new Bad('Card number is not valid (16 digits).');
      if (!/^(0[1-9]|1[0-2])\/\d{2}$/.test(p.expiry || '')) throw new Bad('Card expiry must look like MM/YY and not be in the past.'); if (!/^\d{3}$/.test(p.cvv || '')) throw new Bad('CVV must have 3 digits.'); return 'Card ****' + d.slice(12); }
    default: throw new Bad('Choose a payment method: UPI, CARD or WALLET.');
  }
}
function gateway(p, kind, detail, amount) {
  const declined = (p.method === 'CARD' && p.cardNumber.replace(/ /g, '').endsWith('0002')) || (p.method === 'UPI' && p.upiId.toLowerCase().startsWith('fail'));
  if (declined) { payments.unshift({ id: payments.length + 1, reference: ref(), time: now(), user: 'Demo Driver', sessionId: 0, kind, method: p.method, detail, amount, discount: 0, promo: '', status: 'FAILED' }); throw new Bad('Payment declined by the bank (demo). Please try another method.'); }
}
const pay = (o) => { const x = Object.assign({ id: payments.length + 1, reference: ref(), time: now(), user: 'Demo Driver', sessionId: 0, discount: 0, promo: '', status: 'SUCCESS' }, o); payments.unshift(x); return x; };

function csvReceipt(p) { return `Field,Value\nReceipt number,${p.reference}\nPayment type,${p.kind}\nMethod,${p.method}\nAmount (Rs),${p.amount.toFixed(2)}\nStatus,${p.status}\n`; }

function route(p, pth, u) {
  const admin = () => { if (u.role !== 'ADMIN') throw new Bad('Admins only.', 403); };
  const page = (list) => { const pg = Math.max(1, +p.page || 1), sz = Math.min(50, +p.size || 10); return { total: list.length, page: pg, size: sz, items: list.slice((pg - 1) * sz, pg * sz) }; };
  switch (pth) {
    case '/me': return { user: u, vehicles };
    case '/stations': return { cities: ['Pune'], stations: stations.filter(s => !p.q || s.name.toLowerCase().includes(p.q.toLowerCase())) };
    case '/station': return { station: stations.find(s => s.id == p.id), reviews: [{ user: 'Neha', rating: 5, comment: 'Fast <script>alert(1)</script> charger', time: '2026-11-30T09:00' }] };
    case '/recommend': return stations.map((s, i) => ({ station: s, score: 80 - i * 10, points: { price: 20, speed: 30, distance: 15 } }));
    case '/estimate': return { plan: 'Flat price', rows: stations.map(s => ({ id: s.id, name: s.name, to50: 100, to80: 250.5, to100: 400 })) };
    case '/review': case '/book': return { ok: true };
    case '/bookings': return [{ id: 1, userName: 'Demo Driver', stationId: 1, station: 'Volt Hub Central', start: '2026-12-20T10:00', end: '2026-12-20T10:45', status: 'ACTIVE' }];
    case '/cancel': return { ok: true };
    case '/charge/status': return charging ? { running: true, soc: charging.soc, target: 80, kwh: 3.2, cost: 57.6, price: 18, station: 'Volt Hub Central', stationId: 1, car: 'Tata Nexon EV', state: 'TIMED_WAITING' } : { running: false, message: null };
    case '/charge/start': if (p.promo === 'BADCODE') throw new Bad("Unknown promo code. Valid codes: [WELCOME10, FLAT50, GREEN5]"); charging = { soc: 31 }; return { ok: true };
    case '/charge/stop': charging = null; return { ok: true, message: 'Session saved as UNPAID (Rs.100.00): your wallet was too low. Pay it in Wallet & payments.' };
    case '/wallet': return { balance: u.wallet, tier: 'Bronze', tierPercent: 0, minTopup: 10, maxTopup: 10000, promoCodes: ['WELCOME10', 'FLAT50', 'GREEN5'],
      unpaid: sessions.filter(s => s.status === 'UNPAID'), transactions: txns };
    case '/wallet/topup': { const amount = parseFloat(p.amount); if (!(amount >= 10 && amount <= 10000)) throw new Bad('Top-up must be from Rs.10 to Rs.10000.');
      const detail = checkPay(p, false); gateway(p, 'TOPUP', detail, amount); u.wallet += amount;
      txns.unshift({ id: txns.length + 1, time: now(), type: 'TOPUP', amount, balance: u.wallet, note: 'Top-up by ' + p.method });
      return { balance: u.wallet, payment: pay({ kind: 'TOPUP', method: p.method, detail, amount }) }; }
    case '/pay/unpaid': { const s = sessions.find(x => x.id == p.sessionId); if (!s || s.status !== 'UNPAID') throw new Bad('This session is not waiting for payment.');
      const detail = checkPay(p, true); gateway(p, 'CHARGE', detail, s.cost);
      if (p.method === 'WALLET') { if (u.wallet < s.cost) throw new Bad('Not enough wallet balance.'); u.wallet -= s.cost; txns.unshift({ id: txns.length + 1, time: now(), type: 'CHARGE', amount: -s.cost, balance: u.wallet, note: 'Paid session #' + s.id }); }
      s.status = 'COMPLETED'; return { balance: u.wallet, payment: pay({ kind: 'CHARGE', method: p.method, detail, amount: s.cost, sessionId: s.id }) }; }
    case '/payments': return page(payments.filter(x => x.user === u.name));
    case '/payment/receipt.csv': { const x = payments.find(y => y.reference === p.ref); if (!x) throw new Bad('That is not one of your payments.'); return csvReceipt(x); }
    case '/history': { const r = page(sessions); return { total: r.total, page: r.page, size: r.size, items: r.items, stats: { sessions: 2, kwh: 56, cost: 864, costPerKwh: 15.43, favourite: 'GreenPlug Baner', hours: Array.from({ length: 24 }, (_, h) => h === 10 || h === 18 ? 1 : 0) } }; }
    case '/history.csv': return 'id,date\n10,2026-12-01\n';
    case '/receipt': return '--------\n VOLTGRID RECEIPT #' + p.id + '\n--------\n';
    case '/vehicle/add': case '/vehicle/remove': return { ok: true };
    case '/admin/reports': admin(); return { sessions: 2, kwh: 56, revenue: 864, status: { COMPLETED: 1, UNPAID: 1 }, revenueByStation: [{ label: 'GreenPlug Baner', value: 288 }], topSpenders: [{ label: 'Demo Driver', value: 288 }], hours: Array(24).fill(0).map((_, i) => i % 5), topRated: [] };
    case '/admin/payments': { admin(); const r = page(payments); return { total: r.total, failed: payments.filter(x => x.status === 'FAILED').length, refunded: payments.filter(x => x.kind === 'REFUND').reduce((a, b) => a + b.amount, 0), discounts: 0,
      byMethod: [{ label: 'WALLET', value: 288 }], page: r.page, size: r.size, items: r.items }; }
    case '/admin/payments.csv': admin(); return 'reference,date\n' + payments.map(x => x.reference + ',' + x.time).join('\n') + '\n';
    case '/admin/sessions': admin(); return page(sessions);
    case '/admin/refund': { admin(); const s = sessions.find(x => x.id == p.sessionId); if (!s) throw new Bad('Session does not exist.'); if (s.status === 'REFUNDED') throw new Bad('This session was already refunded.'); if (s.status === 'UNPAID') throw new Bad('This session was never paid, so there is nothing to refund.');
      s.status = 'REFUNDED'; users[1].wallet += s.cost; return { payment: pay({ kind: 'REFUND', method: 'WALLET', detail: 'refund to wallet', amount: s.cost, sessionId: s.id }) }; }
    case '/admin/users': admin(); return Object.values(users); case '/admin/bookings': admin(); return []; case '/admin/log': admin(); return [{ time: now(), user: 'Admin', action: 'REFUND', details: 'x' }];
    default: throw new Bad('Unknown address: ' + pth, 404);
  }
}

http.createServer((req, res) => {
  const url = new URL(req.url, 'http://x');
  if (url.pathname.startsWith('/api/')) {
    let body = ''; req.on('data', c => body += c); req.on('end', () => {
      const p = Object.fromEntries(new URLSearchParams(url.search + '&' + body)); const pth = url.pathname.slice(4);
      const send = (st, out, type) => { res.writeHead(st, { 'Content-Type': type || 'application/json; charset=utf-8' }); res.end(typeof out === 'string' && type ? out : JSON.stringify(out)); };
      try {
        if (pth === '/login') { const u = Object.values(users).find(x => x.email === p.email); if (!u || pw[p.email] !== p.password) throw new Bad('Wrong email or password.'); const t = 'tok' + u.id; tokens[t] = u; return send(200, { token: t, user: u }); }
        if (pth === '/logout') return send(200, { ok: true });
        const u = tokens[req.headers['x-token']]; if (!u) throw new Bad('Please log in.', 401);
        const out = route(p, pth, u);
        if (typeof out === 'string') return send(200, out, 'text/plain; charset=utf-8');
        send(200, out);
      } catch (e) { send(e.status || 500, { error: e.message }); }
    });
    return;
  }
  const f = path.join(WEB, url.pathname === '/' ? 'index.html' : url.pathname);
  if (!f.startsWith(WEB) || !fs.existsSync(f)) { res.writeHead(404); return res.end('nf'); }
  const types = { '.html': 'text/html; charset=utf-8', '.css': 'text/css', '.js': 'application/javascript' };
  res.writeHead(200, { 'Content-Type': types[path.extname(f)] || 'application/octet-stream' }); res.end(fs.readFileSync(f));
}).listen(PORT, () => console.log('mock on ' + PORT));
