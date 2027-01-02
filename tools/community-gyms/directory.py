"""Mount behind Live's membership middleware. All timestamps are Unix milliseconds."""
import json
import math
import re
import sqlite3
import time
import unicodedata
from contextlib import closing

DAY = 86_400_000
PARTY_MS = 300_000
TEAMS = ("Mystic", "Instinct", "Valor")


def number(body, field, low, high, integer=True):
    value = body[field]
    if type(value) not in ((int,) if integer else (int, float)) or not low <= value <= high:
        raise ValueError(field)
    return value


def distance(a, b, c, d):
    h = (math.sin(math.radians(c-a)/2)**2 +
         math.cos(math.radians(a))*math.cos(math.radians(c))*math.sin(math.radians(d-b)/2)**2)
    return 12742.0176 * math.asin(math.sqrt(min(1, h)))


class Directory:
    def __init__(self, path, clock=lambda: int(time.time()*1000)):
        self.path, self.clock = path, clock
        with closing(sqlite3.connect(path)) as db:
            db.executescript("""
                CREATE TABLE IF NOT EXISTS parties (
                    owner TEXT PRIMARY KEY, code TEXT, lat REAL, lon REAL, until INTEGER);
                CREATE INDEX IF NOT EXISTS party_expiry ON parties(until);
                CREATE TABLE IF NOT EXISTS gyms (
                    owner TEXT, token TEXT, until INTEGER, latitude REAL, payload TEXT,
                    PRIMARY KEY(owner, token), UNIQUE(token));
                CREATE INDEX IF NOT EXISTS expiry ON gyms(until);
                CREATE INDEX IF NOT EXISTS latitude ON gyms(latitude);
            """)

    def handle(self, db, owner, action, body, now):
        if action in ("publish", "remove"):
            key = body["key"]
            if not re.fullmatch("[A-Za-z0-9_-]{43}", key):
                raise ValueError()
            if action == "remove":
                db.execute("DELETE FROM gyms WHERE owner=? AND token=?", (owner, key))
                if db.execute("SELECT 1 FROM gyms WHERE token=?", (key,)).fetchone():
                    return {"ok": False}
                return {"ok": True}
        team = body["team"]
        if team not in TEAMS:
            raise ValueError()
        lat = number(body, "lat", -90, 90, False)
        lon = number(body, "lon", -180, 180, False)
        if action == "publish":
            name = body["name"]
            if (not isinstance(name, str) or len(name.encode("utf-16-le")) > 320 or
                    any(unicodedata.category(c) in ("Cc", "Cf", "Zl", "Zp") for c in name)
                    or "PGRazorGym/" in name or "PGRazorCancel/" in name):
                raise ValueError()
            reported = min(now, number(body, "reported", now-180_000, now+30_000))
            row = dict(name=name, team=team, lat=lat, lon=lon, key=key, reported=reported,
                       species=number(body, "species", 1, 10000), at=number(body, "at", 0, reported),
                       until=reported+DAY)
            if db.execute("SELECT COUNT(*) FROM gyms WHERE owner=?", (owner,)).fetchone()[0] >= 20:
                raise OverflowError()
            db.execute("INSERT INTO gyms VALUES (?,?,?,?,?)",
                       (owner, key, row["until"], lat, json.dumps(row, allow_nan=False)))
            return {"ok": True}
        radius = number(body, "km", 1, 20)
        age = number(body, "minutes", 0, 10080)*60000
        dex = number(body, "species", 0, 10000)
        found = []
        for (payload,) in db.execute("SELECT payload FROM gyms WHERE latitude BETWEEN ? AND ? AND owner!=?",
                                     (lat-radius/110, lat+radius/110, owner)):
            row = json.loads(payload)
            if row["team"] == team or dex and row["species"] != dex:
                continue
            if age and (not row["at"] or now-row["at"] < age):
                continue
            km = distance(lat, lon, row["lat"], row["lon"])
            if km <= radius:
                found.append((km, row))
        found.sort(key=lambda pair: pair[0])
        return {"gyms": [row for _, row in found[:50]]}

    def parties(self, db, owner, action, body, now):
        if action == "publish":
            code = body["code"]
            if not isinstance(code, str) or not re.fullmatch("[0-9]{9}", code) or code == "000000000":
                raise ValueError()
            lat = number(body, "lat", -90, 90, False)
            lon = number(body, "lon", -180, 180, False)
            if lat == lon == 0:
                raise ValueError()
            db.execute("INSERT OR REPLACE INTO parties VALUES (?,?,?,?,?)",
                       (owner, code, lat, lon, now+PARTY_MS))
        elif action == "remove":
            db.execute("DELETE FROM parties WHERE owner=?", (owner,))
        rows = db.execute("SELECT owner,code,lat,lon,until FROM parties "
                          "ORDER BY (owner=?) DESC, until DESC LIMIT 100", (owner,))
        return {"ok": True, "parties": [
            dict(code=code, lat=lat, lon=lon, remaining=until-now, mine=user == owner)
            for user, code, lat, lon, until in rows]}

    def __call__(self, env, start):
        def reply(status, result=None):
            start(status, [("Content-Type", "application/json"), ("Cache-Control", "no-store")])
            return [json.dumps(result or {}).encode()]
        owner = env.get("REMOTE_USER")
        if not owner:
            return reply("401 Unauthorized")
        if env["REQUEST_METHOD"] != "POST":
            return reply("405 Method Not Allowed")
        party = env["PATH_INFO"].startswith("/v1/parties/")
        prefix = "/v1/parties/" if party else "/v1/community-gyms/"
        action = env["PATH_INFO"].removeprefix(prefix)
        if not env["PATH_INFO"].startswith(prefix) or action not in ("publish", "remove", "list" if party else "nearby"):
            return reply("404 Not Found")
        try:
            length = int(env.get("CONTENT_LENGTH") or 0)
            if not 0 < length <= 4096:
                return reply("413 Payload Too Large")
            body = json.loads(env["wsgi.input"].read(length))
            with closing(sqlite3.connect(self.path)) as db, db:
                now = self.clock()
                db.execute("DELETE FROM gyms WHERE until<=?", (now,))
                db.execute("DELETE FROM parties WHERE until<=?", (now,))
                if not isinstance(body, dict):
                    raise ValueError()
                result = (self.parties if party else self.handle)(db, owner, action, body, now)
            return reply("200 OK", result)
        except (ValueError, KeyError, TypeError, RecursionError):
            return reply("400 Bad Request")
        except OverflowError:
            return reply("429 Too Many Requests")
        except sqlite3.IntegrityError:
            return reply("409 Conflict")
        except sqlite3.Error:
            return reply("503 Service Unavailable")
