"""Shared helpers for the benchmark scripts (stdlib only)."""
import http.client
import json
import urllib.parse

ADMIN = {"email": "admin@athena.dev", "password": "Admin@123"}   # dev seed user


class Api:
    def __init__(self, base="http://localhost:8080/api", timeout=7200):
        u = urllib.parse.urlparse(base)
        self.host, self.port, self.prefix = u.hostname, u.port or 80, u.path.rstrip("/")
        self.timeout = timeout
        self.token = None
        self.conn = None

    def _connect(self):
        self.conn = http.client.HTTPConnection(self.host, self.port, timeout=self.timeout)

    def request(self, method, path, body=None, headers=None):
        """Returns (status, parsed_json_or_None). One keep-alive connection per Api object."""
        if self.conn is None:
            self._connect()
        h = {"Content-Type": "application/json"}
        if self.token:
            h["Authorization"] = "Bearer " + self.token
        if headers:
            h.update(headers)
        data = json.dumps(body).encode() if body is not None else None
        try:
            self.conn.request(method, self.prefix + path, body=data, headers=h)
            r = self.conn.getresponse()
            raw = r.read()
        except (http.client.HTTPException, OSError):
            self._connect()
            self.conn.request(method, self.prefix + path, body=data, headers=h)
            r = self.conn.getresponse()
            raw = r.read()
        try:
            return r.status, json.loads(raw) if raw else None
        except ValueError:
            return r.status, None

    def login(self):
        s, d = self.request("POST", "/auth/login", ADMIN)
        assert s == 200, "login failed: %s %s" % (s, d)
        self.token = d["data"]["accessToken"]
        return self.token


def percentile(sorted_vals, p):
    """Nearest-rank percentile of an ascending list."""
    if not sorted_vals:
        return None
    import math
    k = max(1, math.ceil(p / 100.0 * len(sorted_vals)))
    return sorted_vals[k - 1]
