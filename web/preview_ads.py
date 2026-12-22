"""Local rewarded-video sandbox. Never modifies or serves a production app ID."""
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import sys
import zipfile

web = Path(__file__).resolve().parent
root = web / 'build' / 'ads-local'
with zipfile.ZipFile(web / 'build' / 'Gunfire-Web.zip') as package:
    package.extractall(root)

html = (root / 'index.html').read_text(encoding='utf-8')
marker = '<script src="rewarded-ads.js" data-ad-unit-id=""></script>'
assert html.count(marker) == 1
mock = (web / 'tests' / 'mock-rewarded.js').read_text(encoding='utf-8')
html = html.replace(marker, '<script>\n' + mock + '\n</script>\n' +
                    marker.replace('id=""', 'id="local-test"'))
(root / 'index.html').write_text(html, encoding='utf-8')

class Preview(SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(root), **kwargs)

    def log_message(self, *args):
        pass

    def end_headers(self):
        self.send_header('Cache-Control', 'no-store')
        super().end_headers()

port = int(sys.argv[1]) if len(sys.argv) > 1 else 8799
server = ThreadingHTTPServer(('127.0.0.1', port), Preview)
print(f'本地激励视频模拟 http://127.0.0.1:{port}/', flush=True)
server.serve_forever()
