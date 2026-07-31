```bash
openssl req -x509 -nodes -days 3650 -newkey rsa:2048 -keyout D:\hallo-server.key -out D:\hallo-server.cert -subj "/CN=hallo-server" -addext "subjectAltName=DNS:hallo-server" -addext "keyUsage=digitalSignature, keyEncipherment" -addext "extendedKeyUsage=serverAuth"
```
