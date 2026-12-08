import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
DATA_DIR = BASE_DIR / "error_discovery_data"
HTML_PATH = BASE_DIR / "index.html"

API_FILES = {
    "/api/samples": DATA_DIR / "samples.json",
    "/api/annotations": DATA_DIR / "annotations.json",
    "/api/graph": DATA_DIR / "graph.json",
    "/api/patterns": DATA_DIR / "patterns.json",
    "/api/suggestions": DATA_DIR / "suggestions.json",
}


class ErrorDiscoveryHandler(BaseHTTPRequestHandler):
    def _send_json(self, payload, status=200):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _send_html(self, html_bytes, status=200):
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(html_bytes)))
        self.end_headers()
        self.wfile.write(html_bytes)

    def do_GET(self):
        path = self.path.split("?", 1)[0]
        if path in ("/", "/index.html"):
            if HTML_PATH.exists():
                self._send_html(HTML_PATH.read_bytes())
            else:
                self._send_json({"error": "index.html not found"}, status=404)
            return

        if path in API_FILES:
            fpath = API_FILES[path]
            if fpath.exists():
                try:
                    data = json.loads(fpath.read_text(encoding="utf-8"))
                except Exception as exc:
                    self._send_json({"error": str(exc)}, status=500)
                    return
                self._send_json(data)
            else:
                default = {} if path == "/api/patterns" else []
                self._send_json(default)
            return

        self._send_json({"error": f"Not found: {path}"}, status=404)

    def do_POST(self):
        path = self.path.split("?", 1)[0]
        if path not in API_FILES or path == "/api/graph":
            self._send_json({"error": f"POST not supported on {path}"}, status=405)
            return

        content_len = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(content_len) if content_len > 0 else b"{}"
        try:
            payload = json.loads(raw.decode("utf-8"))
        except Exception as exc:
            self._send_json({"error": f"Invalid JSON: {exc}"}, status=400)
            return

        DATA_DIR.mkdir(parents=True, exist_ok=True)
        fpath = API_FILES[path]
        fpath.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
        self._send_json({"ok": True, "path": path, "count": len(payload) if isinstance(payload, (list, dict)) else 1})

    def log_message(self, fmt, *args):
        # Quiet clean logging
        pass


def main():
    port = 8765
    server = ThreadingHTTPServer(("127.0.0.1", port), ErrorDiscoveryHandler)
    print(f"SANTAP Error Discovery UI serving on http://127.0.0.1:{port}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
