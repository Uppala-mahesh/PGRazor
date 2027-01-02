import io
import json
import tempfile
import unittest
from directory import Directory, DAY


class TestDirectory(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.now = 1800000000000
        self.app = Directory(temp.name+"/test.db", lambda: self.now)
        self.row = dict(key="x"*43, lat=0, lon=179.999, name="Gym", species=25, team="Valor",
                        at=self.now-500*60000, reported=self.now)
        self.query = dict(lat=0, lon=-179.999, team="Mystic", km=1, minutes=500, species=25)

    def send(self, owner, action, body, code=200, prefix="/v1/community-gyms/"):
        raw = json.dumps(body).encode()
        env = {"REMOTE_USER": owner, "REQUEST_METHOD": "POST", "PATH_INFO": prefix+action,
               "wsgi.input": io.BytesIO(raw), "CONTENT_LENGTH": str(len(raw)), "HTTP_X_USER": "alice"}
        response = self.app(env, lambda status, headers: self.assertEqual(int(status[:3]), code))
        return json.loads(response[0])

    def party(self, owner, action, body=None, code=200):
        return self.send(owner, action, body or {}, code, "/v1/parties/").get("parties", [])

    def test_party_share(self):
        invite = dict(code="012345678", lat=-33.123, lon=145.001)
        self.party("", "publish", invite, 401)
        self.assertTrue(self.party("alice", "publish", invite)[0]["mine"])
        self.assertEqual(self.party("bob", "list"), [dict(invite, remaining=300000, mine=False)])
        self.assertEqual(len(self.party("bob", "remove")), 1)
        self.assertEqual(len(self.party("alice", "publish", dict(invite, code="987654321"))), 1)
        self.assertEqual(self.party("bob", "list")[0]["code"], "987654321")
        self.assertFalse(self.party("alice", "remove"))
        self.party("alice", "publish", invite)
        self.now += 300000
        self.assertFalse(self.party("bob", "list"))

    def test_party_validation(self):
        for changes in (dict(code="123"), dict(code="000000000"), dict(code=123456789),
                        dict(lat=True), dict(lon=185), dict(lat=0, lon=0)):
            self.party("alice", "publish", dict(dict(code="123456789", lat=1, lon=2), **changes), 400)
        self.assertFalse(self.party("bob", "list"))

    def nearby(self, owner="bob", **args):
        return self.send(owner, "nearby", dict(self.query, **args))["gyms"]

    def test_members(self):
        self.send("", "publish", self.row, 401)
        self.send("alice", "publish", dict(self.row, trainer="private"))
        self.send("alice", "publish", self.row, 409)
        self.assertFalse(self.nearby("alice"))
        self.assertFalse(self.nearby(team="Valor"))
        self.assertFalse(self.nearby(minutes=501))
        self.assertFalse(self.nearby(species=1))
        self.assertFalse(self.nearby(lon=0))
        self.assertFalse(self.send("bob", "remove", self.row)["ok"])
        self.assertEqual(self.nearby(), [dict(self.row, until=self.now+DAY)])
        self.send("alice", "remove", self.row)
        self.assertFalse(self.nearby())

    def test_expiry(self):
        self.send("alice", "publish", dict(self.row, at=0))
        self.assertFalse(self.nearby())
        self.assertTrue(self.nearby(minutes=0))
        self.now += DAY
        self.assertFalse(self.nearby(minutes=0))

    def test_invalid(self):
        for args in [dict(lat=float("nan")), dict(team=""), dict(name="bad\n"), dict(species=True),
                     dict(at=self.now+1), dict(reported=self.now-200000)]:
            self.send("alice", "publish", dict(self.row, **args), 400)
        self.assertFalse(self.nearby())


    def test_limits_and_order(self):
        for i in range(20):
            self.send("alice", "publish", dict(self.row, key=str(i).zfill(43), lat=(19-i)/10000))
        self.send("alice", "publish", self.row, 429)
        self.assertEqual([g["lat"] for g in self.nearby()], [i/10000 for i in range(20)])
        self.assertTrue(self.send("alice", "remove", dict(key="0"*43))["ok"])
        self.send("alice", "publish", self.row)
