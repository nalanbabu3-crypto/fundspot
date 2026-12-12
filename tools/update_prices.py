#!/usr/bin/env python3
"""Daily NSE price feed for FundSpot.

Downloads NSE's official end-of-day file (sec_bhavdata_full) and writes:
  docs/prices.json        latest close and previous close for every NSE equity
  docs/hist/<SYMBOL>.json daily closes for the Nifty 50 (used for buy-date prices and the chart)

Run from anywhere:  python3 tools/update_prices.py
Exit code 0 even when NSE has not published a new file yet (nothing changes then).
"""
import csv, datetime as dt, io, json, os, re, sys, time, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOCS = os.path.join(ROOT, 'docs')
HIST = os.path.join(DOCS, 'hist')
NIFTY = ['HDFCBANK','ICICIBANK','SBIN','AXISBANK','KOTAKBANK','BAJFINANCE','BAJAJFINSV','HDFCLIFE','SBILIFE','SHRIRAMFIN','JIOFIN','BSE','BAJAJ-AUTO','EICHERMOT','M&M','MARUTI','TMPV','APOLLOHOSP','CIPLA','DRREDDY','MAXHEALTH','SUNPHARMA','HCLTECH','INFY','TCS','TECHM','HINDUNILVR','ITC','NESTLEIND','TATACONSUM','ADANIENT','HINDALCO','JSWSTEEL','TATASTEEL','COALINDIA','ONGC','RELIANCE','NTPC','POWERGRID','ASIANPAINT','TITAN','ETERNAL','TRENT','GRASIM','ULTRACEMCO','ADANIPORTS','INDIGO','BEL','LT','BHARTIARTL']
NSE_URL = 'https://nsearchives.nseindia.com/products/content/sec_bhavdata_full_%s.csv'
UA = {'User-Agent': 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/120 Safari/537.36'}

def fetch(url, tries=3, timeout=40, ua=None):
    last = None
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=ua or UA), timeout=timeout) as r:
                return r.read()
        except Exception as e:
            last = e
            time.sleep(1.5 * (i + 1))
    raise last

def safe(sym):
    return re.sub(r'[^A-Za-z0-9_-]', '_', sym)

def epoch_day(d):
    return (d - dt.date(1970, 1, 1)).days

def ist_today():
    return (dt.datetime.now(dt.timezone.utc) + dt.timedelta(hours=5, minutes=30)).date()

def latest_bhav():
    today = ist_today()
    for back in range(0, 10):
        d = today - dt.timedelta(days=back)
        if d.weekday() >= 5:
            continue
        try:
            raw = fetch(NSE_URL % d.strftime('%d%m%Y'), tries=2)
        except Exception:
            continue
        txt = raw.decode('utf-8', 'replace')
        if txt.startswith('SYMBOL'):
            return d, txt
    return None, None

def parse(txt):
    out = {}
    rd = csv.DictReader(io.StringIO(txt), skipinitialspace=True)
    for row in rd:
        row = {k.strip(): (v or '').strip() for k, v in row.items() if k}
        ser = row.get('SERIES')
        if ser not in ('EQ', 'BE'):
            continue
        try:
            c = float(row['CLOSE_PRICE']); p = float(row['PREV_CLOSE'])
        except Exception:
            continue
        if c <= 0:
            continue
        sym = row['SYMBOL']
        if sym in out and ser != 'EQ':
            continue
        out[sym] = [round(c, 2), round(p, 2)]
    return out

def yahoo_hist(sym):
    t = sym.replace('&', '%26') + '.NS'
    raw = fetch('https://query1.finance.yahoo.com/v8/finance/chart/%s?range=10y&interval=1d' % t, tries=2, timeout=30, ua={'User-Agent': 'Mozilla/5.0'})
    j = json.loads(raw)
    r = j['chart']['result'][0]
    ts = r['timestamp']; cl = r['indicators']['quote'][0]['close']
    d, c = [], []
    for a, b in zip(ts, cl):
        if b is None:
            continue
        day = (a + 19800) // 86400
        if d and d[-1] == day:
            c[-1] = round(b, 2)
        else:
            d.append(day); c.append(round(b, 2))
    return {'s': sym, 'd': d, 'c': c}

def load_hist(sym):
    p = os.path.join(HIST, safe(sym) + '.json')
    if os.path.exists(p):
        try:
            return json.load(open(p))
        except Exception:
            pass
    return None

def save_hist(h):
    os.makedirs(HIST, exist_ok=True)
    with open(os.path.join(HIST, safe(h['s']) + '.json'), 'w') as f:
        json.dump(h, f, separators=(',', ':'))

def main():
    d, txt = latest_bhav()
    if not d:
        print('NSE file not available, nothing changed')
        return 0
    prices = parse(txt)
    if len(prices) < 500:
        print('NSE file looks wrong (%d symbols), nothing changed' % len(prices))
        return 1
    asof = d.isoformat()
    out = {'asof': asof, 'src': 'NSE end-of-day file (sec_bhavdata_full)', 'p': prices}
    path = os.path.join(DOCS, 'prices.json')
    old = None
    if os.path.exists(path):
        try:
            old = json.load(open(path)).get('asof')
        except Exception:
            pass
    with open(path, 'w') as f:
        json.dump(out, f, separators=(',', ':'), sort_keys=True)
    day = epoch_day(d)
    rebuilt, appended, failed = [], 0, []
    for sym in NIFTY:
        h = load_hist(sym)
        px = prices.get(sym)
        need = h is None or not h.get('d')
        if not need and px and h['d'][-1] < day:
            # split or bonus guard: yesterday's stored close should match NSE's previous close
            if abs(h['c'][-1] - px[1]) / px[1] > 0.02 and h['d'][-1] >= day - 6:
                need = True
        if need:
            try:
                h = yahoo_hist(sym); rebuilt.append(sym); time.sleep(0.3)
            except Exception as e:
                failed.append(sym)
                if h is None:
                    continue
        if px:
            if h['d'] and h['d'][-1] == day:
                h['c'][-1] = px[0]
            elif not h['d'] or h['d'][-1] < day:
                h['d'].append(day); h['c'].append(px[0]); appended += 1
        save_hist(h)
    print('asof %s (was %s), %d symbols, rebuilt %d, appended %d, failed %s' % (asof, old, len(prices), len(rebuilt), appended, failed))
    return 0

if __name__ == '__main__':
    sys.exit(main())
