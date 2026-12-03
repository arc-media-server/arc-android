# Direct LAN HTTPS for the Android TV linking pilot

After a successful shared link, Android TV can learn the Arc server’s public key and LAN
HTTPS port. It checks the key, HTTPS name and server ID before using a discovered direct
route. The reverse-proxy LAN route and public HTTPS URL remain available if no direct
route qualifies. Requests keep their original media paths and account scope.

The initial link still uses the approved public URL. Existing devices can learn the
key by linking again after updating the server and app. The app does not retry write
requests on a different route if a direct connection fails during a request.
Native testing with a real TV is pending.
