# Eight-digit TV linking pilot

Android TV shows a single eight-digit code beside the QR. The TV and staging Worker derive it
from the TV's temporary key. The Arc site checks it against that key, shows the device name and
waits for approval. The TV still confirms the server address and signs the direct server
challenge before Arc issues a session.

The QR keeps the longer key fingerprint. Manual entry has about 27 bits of key verification,
so the server only allows that shorter check with the explicit numeric pilot setting.
The pilot remains a separately built Android TV option. Existing two-code clients continue
to work with the same server and Worker. Existing diagnostic events cover failures and
successful linking without recording codes, keys or tokens.

The matching server change is tracked in arc-media-server's eight-digit TV linking PR.
