# Local HEAD->GET proxy for the BMCLAPI NeoForged mirror.
# BMCLAPI redirects to S3 presigned URLs that only accept GET; Gradle sends HEAD
# probes which get 403. This proxy converts HEAD to GET and relays headers.
import http.server
import socketserver
import urllib.request
import urllib.error

UPSTREAM = 'https://bmclapi2.bangbang93.com'
PORT = 18080


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'

    def do_GET(self):
        self._handle(with_body=True)

    def do_HEAD(self):
        self._handle(with_body=False)

    def _handle(self, with_body):
        url = UPSTREAM + self.path
        headers = {'User-Agent': 'gradle-mirror-proxy'}
        rng = self.headers.get('Range')
        if rng:
            headers['Range'] = rng
        req = urllib.request.Request(url, method='GET', headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=300) as resp:
                data = resp.read() if with_body else b''
                self.send_response(resp.status)
                for k in ('Content-Length', 'Content-Type', 'Last-Modified', 'ETag',
                          'Accept-Ranges', 'Content-Range'):
                    v = resp.headers.get(k)
                    if v:
                        self.send_header(k, v)
                self.send_header('Connection', 'close')
                self.end_headers()
                if data:
                    self.wfile.write(data)
        except urllib.error.HTTPError as e:
            self.send_response(e.code)
            self.send_header('Connection', 'close')
            self.end_headers()
        except Exception as e:
            self.send_response(502)
            self.send_header('Connection', 'close')
            self.end_headers()

    def log_message(self, *args):
        pass


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


if __name__ == '__main__':
    with Server(('127.0.0.1', PORT), Handler) as httpd:
        print('BMCLAPI proxy listening on', PORT, flush=True)
        httpd.serve_forever()
