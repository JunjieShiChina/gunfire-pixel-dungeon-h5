from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from pathlib import Path
import sys
from functools import partial
class Handler(SimpleHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self,*args): pass
    def end_headers(self):
        self.send_header("Cache-Control","no-cache")
        super().end_headers()
root = Path(__file__).resolve().parent/"build"/"dist"/"webapp"
if len(sys.argv)>1:
    root = Path(sys.argv[1]).resolve()
port = int(sys.argv[2]) if len(sys.argv)>2 else 8791
ThreadingHTTPServer(("127.0.0.1",port),partial(Handler,directory=str(root))).serve_forever()
