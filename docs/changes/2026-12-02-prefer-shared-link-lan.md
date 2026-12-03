# Prefer a verified LAN route after shared linking on Android TV

A new shared link can return the Arc server identity and a private reverse proxy address.
Android tries that address, or the matching Arc host found by its existing LAN discovery.
It uses normal HTTPS hostname and certificate verification plus the matching server ID before
making the route available to media and API requests. If no local HTTPS route verifies, the
app uses the saved public URL. Discovery sends no credentials and never downgrades playback
to HTTP. The app uses the same origin for session storage, media and API URLs.

This covers LAN reverse proxies reachable on the same HTTPS port as the public URL. A tunnel
with no reachable HTTPS listener on the LAN still uses the public route. Older servers remain
compatible and can supply the new details after linking again. Existing connection diagnostics
continue to apply. Device testing is pending.
