# Shared linking pilot for Android TV

Opt-in Android TV builds offer **Link with phone** on the server setup screen. The TV
creates a temporary P-256 key, displays a QR for both codes and shows them for manual entry, and supplies its
existing device name. After web approval it displays the offered HTTPS server for confirmation.
The challenge and signed claim go directly to that server with redirects disabled. The normal
Arc session store and profile routing take over after the server accepts the session.
Polling stops when the screen closes or the code expires.

The **Build** workflow's **Enable the staging shared-link screen** input is available for
test APKs on Codex branches. Local builds can use `-ParcSharedLinkPilot=true`. The pilot
uses `https://link-staging.arcmediaserver.org`. Use an Arc staging server with the matching
service URL and a reachable public HTTPS address. On the TV, choose **Link with phone** from
server setup. Scan the QR from Arc's **Link a Device** page, or enter both codes there.

Test one PIN-protected household profile and a separate friend session on a real TV. Check
the available profiles and libraries, exit and reopen the app, and check that it reconnects.
The tests verify the wire format, destination checks and signed proof with fixture requests.
Logs report success or failure type without codes or credentials.
